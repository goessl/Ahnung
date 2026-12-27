package ahnung.graph;

import ahnung.EditorDialog;
import ahnung.Project;
import ahnung.Search;
import ahnung.SidePanel;
import ahnung.SqlExceptions;
import ahnung.evidence.Describer;
import ahnung.evidence.Evidence;
import ahnung.evidence.Instance;
import ahnung.evidence.NoteArea;
import ahnung.evidence.NoteIcon;
import ahnung.evidence.Snippet;
import ahnung.schema.Type;
import ahnung.schema.TypeColors;
import betterswing.editor.Confirmed;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.beans.PropertyChangeListener;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.StringJoiner;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JEditorPane;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JToolBar;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import javax.swing.event.HyperlinkEvent;
import javax.swing.event.ListDataEvent;
import javax.swing.event.ListDataListener;
import static ahnung.evidence.Describer.escape;
import static ahnung.evidence.Describer.noteHtml;



/**
 * The knowledge of a {@link Project} as a graph, recomputed whenever the
 * project changes, with the evidence of the selected entity, buttons to merge
 * and separate by hand and, on request, a panel at each side to review: entities
 * whose evidence conflicts, and those that may be the same.
 */
public class GraphPanel extends JPanel {

    /** of what conflicts */
    public static final Color CONFLICT_COLOR = new Color(0xbe, 0, 0);
    private static final Logger LOGGER = Logger.getLogger(GraphPanel.class.getName());
    /** looks for possible matches, one graph after the other */
    private static final ExecutorService MATCHER = Executors.newSingleThreadExecutor(task -> {
        final Thread thread = new Thread(task, "Possible matches");
        thread.setDaemon(true);
        return thread;
    });
    /** longer menus wouldn't fit the screen */
    private static final int MAX_MENU_ITEMS = 25;

    private final GraphCanvas canvas;
    private final JEditorPane epDetails = new JEditorPane("text/html", "");
    private final JLabel lStatus = new JLabel();
    private final JLabel lStatusConflicts = new JLabel();
    private final JButton btShow = new JButton("Show…");
    private final JButton btMerge = new JButton("Merge selected…");
    private final JButton btSeparate = new JButton("Separate…");
    private final DefaultListModel<Entity> conflicts = new DefaultListModel<>();
    private final JList<Entity> lConflicts = new JList<>(conflicts);
    private final JLabel lConflictsHeader = new JLabel();
    /** at the left of the graph */
    private final SidePanel pConflicts = new SidePanel(lConflictsHeader, new JScrollPane(lConflicts), 280);
    private boolean showingConflicts = false;
    private final DefaultListModel<PossibleMatch> matches = new DefaultListModel<>();
    private final JList<PossibleMatch> lMatches = new JList<>(matches);
    private final JLabel lMatchesHeader = new JLabel();
    private final JButton btSame = new JButton("Same");
    private final JButton btDifferent = new JButton("Different");
    private final JPanel pMatchList = new JPanel(new BorderLayout(0, 4));
    /** at the right of the graph */
    private final SidePanel pMatches = new SidePanel(lMatchesHeader, pMatchList, 280);
    private final NoteArea matchNoteArea = new NoteArea(2, 10);
    /** the match the note area is about, null if none */
    private PossibleMatch notedMatch = null;
    /** the notes written on matches not decided yet, by the objects of both */
    private final Map<List<InstanceKey>, String> matchNotes = new HashMap<>();
    private boolean showingMatches = false;
    /** whether the matches are those of the graph shown, else they are being looked for */
    private boolean matchesFound = false;
    /** of the match just decided, to go on with the next one; -1 if none */
    private int decidedMatch = -1;
    private final List<ChangeListener> selectionListeners = new ArrayList<>();

    private Project project = null;
    /** volatile: read when looking for matches */
    private volatile KnowledgeGraph graph = KnowledgeGraph.EMPTY;
    private boolean refreshPending = false;
    /** types whose entities aren't shown in the graph, maybe some it hasn't got */
    private final Set<String> hiddenTypes = new HashSet<>();
    /** while the schema changes only in a colour */
    private boolean recoloring = false;
    private Consumer<InstanceKey> evidenceOpener = key -> { };
    private Search search = Search.NONE;
    /** the entities shown that match the search, in graph order; empty without search */
    private List<Entity> found = Collections.emptyList();
    /** of the match revealed last, -1 if none */
    private int matchIndex = -1;
    private Runnable changeListener = () -> { };

    private final ListDataListener listListener = new ListDataListener() {
        @Override
        public void intervalAdded(final ListDataEvent e) {
            scheduleRefresh();
        }
        @Override
        public void intervalRemoved(final ListDataEvent e) {
            scheduleRefresh();
        }
        @Override
        public void contentsChanged(final ListDataEvent e) {
            scheduleRefresh();
        }
    };
    private final PropertyChangeListener projectListener = e -> {
        if(Project.DATABASE_PROPERTY.equals(e.getPropertyName())) {
            forget();
        } else if(Project.SCHEMA_PROPERTY.equals(e.getPropertyName()) && !recoloring) {
            scheduleRefresh();
        }
    };



    public GraphPanel() {
        super(new BorderLayout());
        canvas = new GraphCanvas(new GraphCanvas.Callback() {
            @Override
            public void selectionChanged() {
                onSelectionChanged();
            }
            @Override
            public void popup(final Entity entity, final int x, final int y) {
                if(entity != null) {
                    showMenu(entity, x, y);
                }
            }
            @Override
            public void activated(final Entity entity, final int x, final int y) {
                openEvidence(entity, canvas, x, y);
            }
        });

        final JToolBar tbTools = new JToolBar();
        tbTools.setFloatable(false);
        final JButton btFit = new JButton("Fit");
        btFit.setToolTipText("Show the whole graph");
        btFit.addActionListener(e -> canvas.fitAndKeep());
        final JButton btLayout = new JButton("Re-layout");
        btLayout.setToolTipText("Unpin all boxes and lay them out again");
        btLayout.addActionListener(e -> canvas.relayout());
        btMerge.setToolTipText("<html>The selected entities are the same, even if their evidence conflicts."
                + "<br>Ctrl+click to select several.</html>");
        btMerge.addActionListener(e -> mergeSelected());
        btSeparate.setToolTipText("Some objects merged into the selected entity are something else");
        btSeparate.addActionListener(e -> separateSelected());
        btShow.setToolTipText("Choose which types are shown");
        btShow.addActionListener(e -> showTypesMenu());
        tbTools.add(btFit);
        tbTools.add(btLayout);
        tbTools.add(btShow);
        tbTools.addSeparator();
        tbTools.add(btMerge);
        tbTools.add(btSeparate);
        tbTools.add(Box.createHorizontalGlue());
        tbTools.add(lStatus);
        tbTools.add(lStatusConflicts);
        tbTools.add(Box.createHorizontalStrut(6));
        lStatusConflicts.setForeground(CONFLICT_COLOR);

        epDetails.setEditable(false);
        epDetails.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
        epDetails.setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
        epDetails.addHyperlinkListener(e -> {
            if(e.getEventType() == HyperlinkEvent.EventType.ACTIVATED) {
                onLink(e.getDescription());
            }
        });

        //review list of conflicts
        lConflicts.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        lConflicts.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(final JList<?> list, final Object value,
                    final int index, final boolean selected, final boolean focused) {
                super.getListCellRendererComponent(list, conflictHtml((Entity)value, selected),
                        index, selected, focused);
                setBorder(BorderFactory.createEmptyBorder(3, 4, 3, 4));
                return this;
            }
        });
        lConflicts.addListSelectionListener(e -> {
            final Entity entity = lConflicts.getSelectedValue();
            if(!e.getValueIsAdjusting() && !showingConflicts && entity!=null) {
                reveal(entity);
            }
        });
        lConflicts.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(final MouseEvent e) {
                final Entity entity = lConflicts.getSelectedValue();
                if(e.getClickCount()==2 && SwingUtilities.isLeftMouseButton(e) && entity!=null) {
                    openEvidence(entity, lConflicts, e.getX(), e.getY());
                }
            }
        });

        //review list of possible matches
        lMatches.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        lMatches.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(final JList<?> list, final Object value,
                    final int index, final boolean selected, final boolean focused) {
                super.getListCellRendererComponent(list, matchHtml((PossibleMatch)value, selected),
                        index, selected, focused);
                setBorder(BorderFactory.createEmptyBorder(3, 4, 3, 4));
                return this;
            }
        });
        lMatches.addListSelectionListener(e -> {
            if(!e.getValueIsAdjusting() && !showingMatches) {
                revealMatchOfList();
            }
            updateMatchButtons();
        });
        btSame.setToolTipText("They are the same: merges them");
        btSame.addActionListener(e -> decideMatch(true));
        btDifferent.setToolTipText("They aren't the same: keeps them apart, and isn't listed again");
        btDifferent.addActionListener(e -> decideMatch(false));
        final JPanel pDecide = new JPanel(new GridLayout(1, 0, 4, 0));
        pDecide.add(btSame);
        pDecide.add(btDifferent);
        pMatchList.add(new JScrollPane(lMatches), BorderLayout.CENTER);
        final JPanel pMatchNote = new JPanel(new BorderLayout(4, 4));
        final JLabel lbNote = new JLabel("Note, stored with your decision");
        lbNote.setBorder(BorderFactory.createEmptyBorder(0, 4, 0, 0));
        pMatchNote.add(lbNote, BorderLayout.NORTH);
        pMatchNote.add(matchNoteArea, BorderLayout.CENTER);
        pMatchNote.add(pDecide, BorderLayout.SOUTH);
        pMatchList.add(pMatchNote, BorderLayout.SOUTH);
        updateMatchButtons();

        final JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT,
                canvas, new JScrollPane(epDetails));
        split.setResizeWeight(0.75);
        split.setBorder(BorderFactory.createEmptyBorder()); //with null a new look and feel would set its own
        add(tbTools, BorderLayout.NORTH);
        add(pConflicts.leftOf(pMatches.rightOf(split)), BorderLayout.CENTER);
        for(final SidePanel panel : new SidePanel[]{pConflicts, pMatches}) {
            panel.setShown(false);
            panel.setListener(() -> changeListener.run());
        }

        onSelectionChanged();
    }



    public void setProject(final Project project) {
        if(this.project != null) {
            this.project.getEvidence().removeListDataListener(listListener);
            this.project.getDecisions().removeListDataListener(listListener);
            this.project.removePropertyChangeListener(projectListener);
        }
        this.project = project;
        if(project != null) {
            project.getEvidence().addListDataListener(listListener);
            project.getDecisions().addListDataListener(listListener);
            project.addPropertyChangeListener(projectListener);
        }
        refresh();
    }

    /**
     * @param opener called with an instance to show in its evidence, e.g. on
     *        double click
     */
    public void setEvidenceOpener(final Consumer<InstanceKey> opener) {
        this.evidenceOpener = opener!=null ? opener : key -> { };
    }

    public void setHighlightedEvidence(final Set<String> evidenceIds) {
        canvas.setHighlightedEvidence(evidenceIds);
    }

    public List<Entity> getSelectedEntities() {
        return canvas.getSelectedEntities();
    }

    public void addSelectionListener(final ChangeListener listener) {
        selectionListeners.add(listener);
    }



    /** Fades the entities not matching the search, {@link Search#NONE} fades none. */
    public void setSearch(final Search search) throws NullPointerException {
        if(!search.equals(this.search)) {
            this.search = Objects.requireNonNull(search);
            matchIndex = -1;
            updateMatches();
        }
    }

    /**
     * @param listener called when the graph or the entities matching the
     *        search changed, e.g. after edits, or a list to review was shown
     *        or hidden: for {@link #getMatchCount}, {@link #getConflictCount},
     *        {@link #getPossibleMatchCount}, {@link #isConflictsShown} and
     *        {@link #isPossibleMatchesShown}
     */
    public void setChangeListener(final Runnable listener) {
        changeListener = listener!=null ? listener : () -> { };
    }

    /** @return how many entities match the search, 0 without search */
    public int getMatchCount() {
        return found.size();
    }

    /** @return the position of the match revealed last, 1 for the first; 0 if none */
    public int getRevealedMatch() {
        return matchIndex + 1;
    }

    /**
     * Selects the next or previous entity matching the search and moves it
     * into view.
     *
     * @param step 1 for the next, -1 for the previous
     * @return its position among the matches, 1 for the first; 0 if none
     *         matches
     */
    public int revealMatch(final int step) {
        if(found.isEmpty()) {
            return 0;
        }
        matchIndex = matchIndex<0 ? (step>0 ? 0 : found.size()-1)
                     : Math.floorMod(matchIndex + step, found.size());
        canvas.reveal(found.get(matchIndex));
        return matchIndex + 1;
    }

    private void updateMatches() {
        if(search.isEmpty()) {
            found = Collections.emptyList();
            canvas.setMatches(null);
        } else {
            final List<Entity> matching = new ArrayList<>();
            for(final Entity entity : graph.getEntities()) {
                if(isShown(entity) && search.matches(entity)) {
                    matching.add(entity);
                }
            }
            found = matching;
            canvas.setMatches(new HashSet<>(matching));
        }
        if(matchIndex >= found.size()) {
            matchIndex = -1;
        }
        changeListener.run();
    }



    /** Another database is shown now: its evidence may have the same ids, but is something else. */
    private void forget() {
        lConflicts.clearSelection();
        lMatches.clearSelection();
        showMatchNote(null);
        matchNotes.clear();
        decidedMatch = -1;
        matchIndex = -1;
        hiddenTypes.clear();
        canvas.clear();
        refresh();
    }

    /** Coalesces the many events of one user action into one merge. */
    private void scheduleRefresh() {
        if(!refreshPending) {
            refreshPending = true;
            SwingUtilities.invokeLater(() -> {
                refreshPending = false;
                refresh();
            });
        }
    }

    private void refresh() {
        graph = project!=null ? project.merge() : KnowledgeGraph.EMPTY;
        showConflicts();
        findMatches();
        showGraph();
    }

    /** Shows the entities of the types that aren't hidden. */
    private void showGraph() {
        canvas.setGraph(graph, project!=null
                ? TypeColors.of(project.getSchema())
                : Collections.emptyMap(), hiddenTypes);
        final int all = graph.getEntities().size();
        final int shown = (int)graph.getEntities().stream().filter(this::isShown).count();
        lStatus.setText((shown<all ? shown + " of " : "") + count(all, "entity", "entities") + " from "
                + count(graph.getInstanceCount(), "object", "objects") + " in "
                + graph.getEvidenceCount() + " evidence");
        final Set<String> types = countByType().keySet();
        final long shownTypes = types.stream().filter(type -> !hiddenTypes.contains(type)).count();
        btShow.setText(shownTypes<types.size() ? "Show: " + shownTypes + " of " + types.size() + " types" : "Show…");
        lStatusConflicts.setText(conflicts.isEmpty() ? "" : " · " + conflicts.size() + " with conflicts");
        updateMatches(); //tells the change listener
        onSelectionChanged();
    }

    /** @return e.g. "1 object" or "2 objects" */
    static String count(final int count, final String singular, final String plural) {
        return count + " " + (count==1 ? singular : plural);
    }

    /** Shows or hides the list of entities whose evidence conflicts, at the left of the graph. */
    public void setConflictsShown(final boolean shown) {
        pConflicts.setShown(shown);
    }

    /** @return whether the conflicts are listed; the user can hide the list too */
    public boolean isConflictsShown() {
        return pConflicts.isShown();
    }

    /** @return how many entities have conflicting evidence */
    public int getConflictCount() {
        return conflicts.size();
    }

    /** Lists the entities with conflicts anew, keeping the selected one. */
    private void showConflicts() {
        final Entity selected = lConflicts.getSelectedValue();
        final Entity reselected = selected!=null ? graph.getEntity(selected.getKey()) : null;
        showingConflicts = true;
        try {
            conflicts.clear();
            for(final Entity entity : graph.getEntities()) {
                if(entity.hasConflict()) {
                    conflicts.addElement(entity);
                }
            }
            if(reselected != null) {
                lConflicts.setSelectedValue(reselected, true);
            }
        } finally {
            showingConflicts = false;
        }
        final int count = conflicts.size();
        lConflictsHeader.setText(count==0 ? "<html><b>No evidence conflicts</b></html>"
                : "<html><b>" + count(count, "entity", "entities") + "</b> with conflicting evidence</html>");
    }

    /** @return e.g. "Person: Paul Huber" and below "birth: 1820 ≠ 1821" */
    private static String conflictHtml(final Entity entity, final boolean selected) {
        final StringBuilder html = new StringBuilder("<html><b>").append(escape(entity.toString())).append("</b>");
        final List<String> attributes = entity.getAttributes();
        for(int f=0; f<attributes.size(); ++f) {
            if(!entity.hasConflict(f)) {
                continue;
            }
            final StringJoiner values = new StringJoiner(" ≠ ");
            for(final StatedValue value : entity.getValues(f)) {
                values.add(escape(value.toString()));
            }
            for(final Entity target : entity.getReferences(f)) {
                values.add("→ " + escape(target.getLabel()));
            }
            html.append("<br>").append(selected ? "" : "<font color=\"#be0000\">")
                .append(escape(attributes.get(f))).append(": ").append(values)
                .append(selected ? "" : "</font>");
        }
        return html.append("</html>").toString();
    }

    /** Shows or hides the list of entities that may be the same, at the right of the graph. */
    public void setPossibleMatchesShown(final boolean shown) {
        pMatches.setShown(shown);
    }

    /** @return whether the possible matches are listed; the user can hide the list too */
    public boolean isPossibleMatchesShown() {
        return pMatches.isShown();
    }

    /** @return how many pairs of entities may be the same, -1 while they are being looked for */
    public int getPossibleMatchCount() {
        return matchesFound ? matches.size() : -1;
    }

    /** Looks for the possible matches of the graph in the background: of thousands it takes seconds. */
    private void findMatches() {
        final KnowledgeGraph wanted = graph;
        matchesFound = false;
        updateMatchButtons();
        MATCHER.execute(() -> {
            if(graph != wanted) {
                return; //changed again meanwhile
            }
            List<PossibleMatch> result;
            try {
                result = wanted.getPossibleMatches();
            } catch(final RuntimeException ex) {
                LOGGER.log(Level.WARNING, "Looking for possible matches failed", ex);
                result = Collections.emptyList();
            }
            final List<PossibleMatch> possible = result;
            SwingUtilities.invokeLater(() -> {
                if(graph == wanted) {
                    showMatches(possible);
                }
            });
        });
    }

    /** Lists the possible matches, keeping the selected one or going on after a decided one. */
    private void showMatches(final List<PossibleMatch> possible) {
        final PossibleMatch selected = lMatches.getSelectedValue();
        PossibleMatch reselected = null;
        showingMatches = true;
        try {
            matches.clear();
            for(final PossibleMatch match : possible) {
                matches.addElement(match);
                if(selected!=null && match.getFirst().getKey().equals(selected.getFirst().getKey())
                        && match.getSecond().getKey().equals(selected.getSecond().getKey())) {
                    reselected = match;
                }
            }
            if(reselected != null) {
                lMatches.setSelectedValue(reselected, true);
            }
        } finally {
            showingMatches = false;
        }
        matchesFound = true;
        final int count = matches.size();
        lMatchesHeader.setText(count==0 ? "<html><b>Nothing else seems to be the same</b></html>"
                : "<html><b>" + count(count, "pair", "pairs") + "</b> that may be the same</html>");
        if(decidedMatch>=0 && count>0) {
            lMatches.setSelectedIndex(Math.min(decidedMatch, count - 1));
            lMatches.ensureIndexIsVisible(lMatches.getSelectedIndex());
        }
        decidedMatch = -1;
        updateMatchButtons();
        changeListener.run();
    }

    private void updateMatchButtons() {
        final boolean selected = matchesFound && lMatches.getSelectedValue()!=null;
        btSame.setEnabled(selected);
        btDifferent.setEnabled(selected);
        showMatchNote(selected ? lMatches.getSelectedValue() : null);
        if(!matchesFound) {
            lMatchesHeader.setText("<html>Looking for what may be the same…</html>");
        }
    }

    private static List<InstanceKey> pair(final PossibleMatch match) {
        return Arrays.asList(match.getFirst().getKey(), match.getSecond().getKey());
    }

    /** Shows the note written on the match so far, keeping that on the one before. */
    private void showMatchNote(final PossibleMatch match) {
        if(notedMatch==null ? match==null : match!=null && pair(notedMatch).equals(pair(match))) {
            matchNoteArea.setEditable(match != null);
            return;
        }
        if(notedMatch != null) {
            matchNotes.put(pair(notedMatch), matchNoteArea.get());
        }
        notedMatch = match;
        matchNoteArea.set(match!=null ? matchNotes.get(pair(match)) : null);
        matchNoteArea.setEditable(match != null);
    }

    /** Selects both entities of the selected match in the graph. */
    private void revealMatchOfList() {
        final PossibleMatch match = lMatches.getSelectedValue();
        if(match!=null && matchesFound) {
            setTypeShown(match.getFirst().getType(), true);
            canvas.reveal(Arrays.asList(match.getFirst(), match.getSecond()));
        }
    }

    private void decideMatch(final boolean same) {
        final PossibleMatch match = lMatches.getSelectedValue();
        if(match==null || !matchesFound) {
            return;
        }
        final String note = matchNoteArea.get();
        decidedMatch = lMatches.getSelectedIndex();
        final List<Entity> both = Arrays.asList(match.getFirst(), match.getSecond());
        final boolean stored = same ? merge(both, note)
                : decide(Collections.<Decision>emptyList(), different(match.getFirst(), match.getSecond(), note));
        if(stored) { //taken back later, the note isn't proposed again
            matchNotes.remove(pair(match));
            if(notedMatch!=null && pair(notedMatch).equals(pair(match))) {
                notedMatch = null;
                matchNoteArea.set(null);
            }
        }
    }

    /** @return e.g. "Person: Paul Huber", "Paul Hueber" and below what differs */
    private static String matchHtml(final PossibleMatch match, final boolean selected) {
        final StringBuilder html = new StringBuilder("<html><b>").append(escape(match.getFirst().toString()))
                .append("</b><br><b>").append(escape(match.getSecond().toString())).append("</b>");
        for(final String differing : match.getDiffering()) {
            html.append("<br>").append(selected ? "" : "<font color=\"#9a5b00\">").append("≈ ")
                .append(escape(differing)).append(selected ? "" : "</font>");
        }
        if(!match.getAgreeing().isEmpty()) {
            html.append("<br>").append(selected ? "" : "<font color=\"#666666\">").append("= ")
                .append(escape(String.join(", ", match.getAgreeing()))).append(selected ? "" : "</font>");
        }
        return html.append("</html>").toString();
    }

    private boolean isSelected(final PossibleMatch match, final List<Entity> selection) {
        return selection.size()==2 && selection.contains(match.getFirst()) && selection.contains(match.getSecond());
    }

    /** @return whether several entities are selected, to {@link #mergeSelected merge} them */
    public boolean canMerge() {
        return canvas.getSelectedEntities().size() >= 2;
    }

    /** @return whether an entity of several objects is selected, to {@link #separateSelected separate} them */
    public boolean canSeparate() {
        final List<Entity> selection = canvas.getSelectedEntities();
        return selection.size()==1 && selection.get(0).getMembers().size()>1;
    }

    private void onSelectionChanged() {
        final List<Entity> selection = canvas.getSelectedEntities();
        btMerge.setEnabled(canMerge());
        btSeparate.setEnabled(canSeparate());
        if(selection.size()!=1 || selection.get(0)!=lConflicts.getSelectedValue()) {
            lConflicts.clearSelection(); //so clicking the conflict again shows it again
        }
        final PossibleMatch match = lMatches.getSelectedValue();
        if(match!=null && matchesFound && !isSelected(match, selection)) {
            lMatches.clearSelection();
        }
        epDetails.setText(details(selection));
        epDetails.setCaretPosition(0);
        final ChangeEvent event = new ChangeEvent(this);
        for(final ChangeListener listener : selectionListeners) {
            listener.stateChanged(event);
        }
    }

    /**
     * Opens the evidence of the entity; if several state it, lists them at
     * x, y to choose one.
     */
    private void openEvidence(final Entity entity, final Component invoker, final int x, final int y) {
        if(entity.getMembers().size() == 1) {
            evidenceOpener.accept(entity.getMembers().get(0).getKey());
            return;
        }
        final JPopupMenu menu = new JPopupMenu();
        for(final Member member : entity.getMembers()) {
            if(menu.getComponentCount() == MAX_MENU_ITEMS) {
                menu.add("… all " + entity.getMembers().size() + " are listed below the graph").setEnabled(false);
                break;
            }
            final JMenuItem item = new JMenuItem(member.getEvidence() + ":  "
                    + Describer.summary(project.getSchema(), member.getInstance()));
            item.addActionListener(e -> evidenceOpener.accept(member.getKey()));
            menu.add(item);
        }
        menu.show(invoker, x, y);
    }



    private boolean isShown(final Entity entity) {
        return !hiddenTypes.contains(entity.getType());
    }

    /** @return the types of the graph with their number of entities, those of the schema first and in its order */
    private Map<String, Integer> countByType() {
        final Map<String, Integer> counts = new TreeMap<>();
        for(final Entity entity : graph.getEntities()) {
            counts.merge(entity.getType(), 1, Integer::sum);
        }
        final Map<String, Integer> ordered = new LinkedHashMap<>();
        if(project != null) {
            for(final Type type : project.getSchema().getObjectTypes()) {
                if(counts.containsKey(type.getName())) {
                    ordered.put(type.getName(), counts.remove(type.getName()));
                }
            }
        }
        ordered.putAll(counts);
        return ordered;
    }

    /** Hides these types, shows the others and arranges them anew. */
    void hideTypes(final Set<String> types) {
        if(!types.equals(hiddenTypes)) {
            hiddenTypes.clear();
            hiddenTypes.addAll(types);
            showGraph();
            canvas.arrange();
        }
    }

    private void setTypeShown(final String typeName, final boolean shown) {
        final Set<String> types = new HashSet<>(hiddenTypes);
        if(shown) {
            types.remove(typeName);
        } else {
            types.add(typeName);
        }
        hideTypes(types);
    }

    private void showOnly(final String typeName) {
        final Set<String> types = new HashSet<>(countByType().keySet());
        project.getSchema().getObjectTypes().forEach(type -> types.add(type.getName()));
        types.remove(typeName);
        hideTypes(types);
    }

    /** Selects the entity and moves it into view, showing its type again if it's hidden. */
    void reveal(final Entity entity) {
        setTypeShown(entity.getType(), true);
        canvas.reveal(entity);
    }

    /** A checkbox for each type below the button; it stays open to choose several. */
    private void showTypesMenu() {
        final JPopupMenu menu = new JPopupMenu();
        final JMenuItem all = new JMenuItem("Show all types");
        all.addActionListener(e -> hideTypes(Collections.<String>emptySet()));
        menu.add(all);
        menu.addSeparator();
        countByType().forEach((typeName, count) -> {
            final JCheckBox box = new JCheckBox(typeName + " (" + count + ")", !hiddenTypes.contains(typeName));
            box.addActionListener(e -> setTypeShown(typeName, box.isSelected()));
            menu.add(box);
        });
        menu.show(btShow, 0, btShow.getHeight());
    }

    /** The menu of a box: notes of its objects, whether its type is shown, and its colour. */
    private void showMenu(final Entity entity, final int x, final int y) {
        final String typeName = entity.getType();
        final JMenuItem only = new JMenuItem("Only " + typeName);
        only.addActionListener(e -> showOnly(typeName));
        final JMenuItem hide = new JMenuItem("Hide " + typeName);
        hide.addActionListener(e -> setTypeShown(typeName, false));
        final JMenuItem all = new JMenuItem("Show all types");
        all.setEnabled(!hiddenTypes.isEmpty());
        all.addActionListener(e -> hideTypes(Collections.<String>emptySet()));
        final boolean inSchema = project.getSchema().getObjectType(typeName) != null;
        final JMenuItem item = new JMenuItem("Colour of " + typeName + (inSchema ? "…" : ": it's not in the schema"));
        item.setEnabled(inSchema);
        item.addActionListener(e -> TypeColors.choose(this, typeName,
                TypeColors.of(project.getSchema()).get(typeName), color -> setColor(typeName, color)));
        final JPopupMenu menu = new JPopupMenu();
        menu.add(noteMenu(entity));
        menu.addSeparator();
        menu.add(only);
        menu.add(hide);
        menu.add(all);
        menu.addSeparator();
        menu.add(item);
        menu.show(canvas, x, y);
    }

    /** Edits the note of an object of the entity: of the only one, or of one to choose by its evidence. */
    private JMenuItem noteMenu(final Entity entity) {
        final List<Member> members = entity.getMembers();
        if(members.size() == 1) {
            final JMenuItem item = new JMenuItem("Note…");
            item.addActionListener(e -> editNote(members.get(0).getKey()));
            return item;
        }
        final JMenu menu = new JMenu("Note");
        for(final Member member : members) {
            if(menu.getItemCount() == MAX_MENU_ITEMS) {
                menu.add("… all " + members.size() + " are listed below the graph").setEnabled(false);
                break;
            }
            final boolean noted = member.getInstance().getNote() != null;
            final JMenuItem item = new JMenuItem(member.getEvidence() + ":  "
                    + Describer.summary(project.getSchema(), member.getInstance()) + "…",
                    noted ? new NoteIcon(11) : null);
            item.addActionListener(e -> editNote(member.getKey()));
            menu.add(item);
        }
        return menu;
    }

    private void editNote(final InstanceKey key) {
        for(int i=0; i<project.getEvidence().size(); ++i) {
            final Evidence evidence = project.getEvidence().get(i);
            if(!evidence.getId().equals(key.getEvidenceId())) {
                continue;
            }
            for(final Instance instance : evidence.getSnippet().getInstances()) {
                if(instance.getId() == key.getInstanceId()) {
                    final NoteArea area = new NoteArea(8, 40);
                    final Confirmed<String> note = EditorDialog.showEditDialog(this, "Note on "
                            + Describer.summary(project.getSchema(), instance) + " in " + evidence,
                            area, instance.getNote());
                    if(note.isPresent()) {
                        storeNote(i, instance.getId(), note.get());
                    }
                    return;
                }
            }
        }
    }

    /**
     * @param index of the evidence
     * @param instanceId object of the evidence the note is about
     */
    void storeNote(final int index, final int instanceId, final String note) {
        final Evidence evidence = project.getEvidence().get(index);
        final List<Instance> instances = new ArrayList<>();
        for(final Instance instance : evidence.getSnippet().getInstances()) {
            instances.add(instance.getId()==instanceId ? instance.withNote(note) : instance);
        }
        try {
            project.setEvidence(index, evidence.withSnippet(new Snippet(instances)), null);
        } catch(final SQLException ex) {
            JOptionPane.showMessageDialog(this, SqlExceptions.describe(ex),
                    "Storing the note failed", JOptionPane.ERROR_MESSAGE);
        }
    }

    /** @param color null for the automatic one */
    private void setColor(final String typeName, final Color color) {
        recoloring = true;
        try {
            project.setSchema(project.getSchema().withColor(typeName, color));
            canvas.setTypeColors(TypeColors.of(project.getSchema()));
        } catch(final SQLException ex) {
            JOptionPane.showMessageDialog(this, SqlExceptions.describe(ex),
                    "Storing the colour failed", JOptionPane.ERROR_MESSAGE);
        } finally {
            recoloring = false;
        }
    }



    public void mergeSelected() {
        final List<Entity> selection = canvas.getSelectedEntities();
        if(project==null || selection.size()<2) {
            return;
        }
        final String type = selection.get(0).getType();
        for(final Entity entity : selection) {
            if(!entity.getType().equals(type)) {
                JOptionPane.showMessageDialog(this,
                        "Only entities of the same type can be merged.",
                        "Merge", JOptionPane.WARNING_MESSAGE);
                return;
            }
        }
        final Confirmed<String> note = MergePanel.showDialog(this, selection, overruled(keys(selection)));
        if(note.isPresent()) {
            merge(selection, note.get());
        }
    }

    private static Set<InstanceKey> keys(final List<Entity> entities) {
        final Set<InstanceKey> keys = new LinkedHashSet<>();
        for(final Entity entity : entities) {
            for(final Member member : entity.getMembers()) {
                keys.add(member.getKey());
            }
        }
        return keys;
    }

    /** @return the decisions that some of the objects differ: declaring all the same takes them back */
    private List<Decision> overruled(final Set<InstanceKey> keys) {
        final List<Decision> overruled = new ArrayList<>();
        for(final Decision decision : project.getDecisions()) {
            if(decision.getKind()==Decision.Kind.DISTINCT
                    && keys.contains(decision.getFirst())
                    && keys.contains(decision.getSecond())) {
                overruled.add(decision);
            }
        }
        return overruled;
    }

    /**
     * @param note nullable
     * @return whether it was stored
     */
    private boolean merge(final List<Entity> entities, final String note) {
        final Set<InstanceKey> keys = keys(entities);
        return decide(overruled(keys), same(keys, note, project.getDecisions()));
    }

    /** @return the decision, or the earlier one saying the same: it has its own note */
    private static Decision orEarlier(final Decision decision, final Collection<Decision> earlier) {
        for(final Decision other : earlier) {
            if(other.getKind()==decision.getKind() && other.isAboutSamePair(decision)) {
                return other;
            }
        }
        return decision;
    }

    /**
     * @param note on the decisions, nullable
     * @param earlier the decisions so far: those saying the same stay as they are
     * @return decisions that all the objects are the same: not only one of
     *         each entity merged, the others may fit nothing any more once
     *         the entities conflict
     */
    static List<Decision> same(final Collection<InstanceKey> keys, final String note,
                               final Collection<Decision> earlier) {
        final List<Decision> same = new ArrayList<>();
        InstanceKey first = null;
        for(final InstanceKey key : keys) {
            if(first == null) {
                first = key;
            } else {
                same.add(orEarlier(new Decision(Decision.Kind.SAME, first, key, note), earlier));
            }
        }
        return same;
    }

    /**
     * @param note on the decisions, nullable
     * @return decisions that no object of one is the same as one of the other
     */
    static List<Decision> different(final Entity a, final Entity b, final String note) {
        final List<Decision> result = new ArrayList<>();
        for(final Member first : a.getMembers()) {
            for(final Member second : b.getMembers()) {
                result.add(new Decision(Decision.Kind.DISTINCT, first.getKey(), second.getKey(), note));
            }
        }
        return result;
    }

    /**
     * @param apart objects of the entity that aren't the same as its others,
     *        but still as each other
     * @param note on the decisions, nullable
     * @param earlier the decisions so far
     * @return the decisions to add
     */
    static List<Decision> separate(final Entity entity, final Set<InstanceKey> apart, final String note,
                                   final Collection<Decision> earlier) {
        final Set<InstanceKey> others = new LinkedHashSet<>();
        for(final Member member : entity.getMembers()) {
            if(!apart.contains(member.getKey())) {
                others.add(member.getKey());
            }
        }
        final List<Decision> result = new ArrayList<>();
        for(final InstanceKey key : apart) {
            for(final InstanceKey other : others) {
                result.add(new Decision(Decision.Kind.DISTINCT, key, other, note));
            }
        }
        //both sides may have been declared the same only by way of the other one
        for(final Decision decision : earlier) {
            if(decision.getKind()==Decision.Kind.SAME
                    && (apart.contains(decision.getFirst()) && others.contains(decision.getSecond())
                        || others.contains(decision.getFirst()) && apart.contains(decision.getSecond()))) {
                result.addAll(same(others, decision.getNote(), earlier));
                result.addAll(same(apart, decision.getNote(), earlier));
                break;
            }
        }
        return result;
    }

    /** @return whether it was stored, else the user was told why */
    private boolean decide(final List<Decision> withdrawn, final List<Decision> added) {
        try {
            project.decide(withdrawn, added);
            return true;
        } catch(final SQLException ex) {
            JOptionPane.showMessageDialog(this, SqlExceptions.describe(ex),
                    "Storing the decision failed", JOptionPane.ERROR_MESSAGE);
            return false;
        }
    }

    public void separateSelected() {
        final List<Entity> selection = canvas.getSelectedEntities();
        if(project==null || selection.size()!=1) {
            return;
        }
        final Entity entity = selection.get(0);
        final Confirmed<SeparatePanel.Separation> separation =
                SeparatePanel.showDialog(this, project.getSchema(), entity);
        if(separation.isPresent()) {
            decide(Collections.<Decision>emptyList(), separate(entity, separation.get().getApart(),
                    separation.get().getNote(), project.getDecisions()));
        }
    }



    private static String link(final String href, final String text) {
        return "<a href=\"" + escape(href) + "\">" + escape(text) + "</a>";
    }

    private static String keyLink(final String kind, final InstanceKey key, final String text) {
        return link(kind + ":" + key.getEvidenceId() + "|" + key.getInstanceId(), text);
    }

    private void onLink(final String href) {
        final int colon = href.indexOf(':'), bar = href.lastIndexOf('|');
        if(colon<0 || bar<colon) {
            return;
        }
        final InstanceKey key;
        try {
            key = new InstanceKey(href.substring(colon+1, bar),
                    Integer.parseInt(href.substring(bar+1)));
        } catch(final NumberFormatException ex) {
            return;
        }
        if(href.startsWith("entity:")) {
            final Entity entity = graph.getEntity(key);
            if(entity != null) {
                reveal(entity);
            }
        } else if(href.startsWith("evidence:")) {
            evidenceOpener.accept(key);
        } else if(href.startsWith("note:")) {
            editNote(key);
        }
    }

    private static String evidenceLink(final Member member) {
        return keyLink("evidence", member.getKey(), member.getEvidence().toString());
    }

    /** @return the notes of the entity's objects with their evidence, empty if there are none */
    private static String notes(final Entity entity) {
        final StringBuilder html = new StringBuilder();
        for(final Member member : entity.getMembers()) {
            final String note = member.getInstance().getNote();
            if(note != null) {
                html.append("<li>").append(noteHtml(note)).append(" <font color=\"#777777\">(")
                    .append(evidenceLink(member)).append(", ")
                    .append(keyLink("note", member.getKey(), "edit")).append(")</font>");
            }
        }
        return html.length()==0 ? "" : "<b>Notes</b><ul>" + html + "</ul>";
    }

    /** @return what was decided to be something else, each with the notes on it; empty if nothing was */
    private String keptApart(final Entity entity) {
        final Map<Entity, Set<String>> others = new LinkedHashMap<>();
        for(final Decision decision : project.getDecisions()) {
            final Entity first = graph.getEntity(decision.getFirst()), second = graph.getEntity(decision.getSecond());
            if(decision.getKind()==Decision.Kind.DISTINCT && first!=null && second!=null && first!=second
                    && (first==entity || second==entity)) {
                final Set<String> notes = others.computeIfAbsent(first==entity ? second : first,
                        k -> new LinkedHashSet<>());
                if(decision.getNote() != null) {
                    notes.add(decision.getNote());
                }
            }
        }
        final StringBuilder html = new StringBuilder();
        others.forEach((other, notes) -> {
            html.append("<li>").append(keyLink("entity", other.getKey(), other.toString()));
            notes.forEach(note -> html.append(": <i>").append(noteHtml(note)).append("</i>"));
        });
        return html.length()==0 ? "" : "<b>You decided it isn't</b><ul>" + html + "</ul>";
    }

    /** @return e.g. "a.jpg and b.jpg agree on forename Paul, surname Huber" or "… on groom Person: Paul Huber" */
    private String why(final Link link) {
        final StringBuilder html = new StringBuilder(evidenceLink(link.getFirst())).append(" and ")
                .append(evidenceLink(link.getSecond()));
        switch(link.getReason()) {
            case VALUES: {
                final StringJoiner values = new StringJoiner(", ");
                for(final String attribute : link.getAttributes()) {
                    final InstanceKey target = link.getFirst().getTarget(attribute);
                    values.add(escape(attribute) + " " + (target!=null
                            ? keyLink("entity", target, graph.getEntity(target).toString())
                            : "<b>" + escape(Describer.formatValue(
                                    link.getFirst().getInstance().get(attribute))) + "</b>"));
                }
                return html.append(" agree on ").append(values).toString();
            }
            case REFERENCE: {
                final Entity referring = graph.getEntity(link.getReferring().getKey());
                return html.append(": both are ").append(escape(link.getAttributes().get(0))).append(" of ")
                        .append(keyLink("entity", link.getReferring().getKey(), referring.toString())).toString();
            }
            case DECISION:
            default:
                return html.append(": you decided they are the same")
                        .append(link.getNote()==null ? "" : ": <i>" + noteHtml(link.getNote()) + "</i>").toString();
        }
    }

    /** @return the member of the entity stated in the evidence */
    private static InstanceKey memberIn(final Entity entity, final Evidence evidence) {
        for(final Member member : entity.getMembers()) {
            if(member.getEvidence() == evidence) {
                return member.getKey();
            }
        }
        return entity.getKey();
    }

    private static String stating(final Entity entity, final List<Evidence> evidence) {
        final StringBuilder html = new StringBuilder(" <font color=\"#777777\">(");
        for(int i=0; i<evidence.size(); ++i) {
            if(i > 0) {
                html.append(", ");
            }
            html.append(keyLink("evidence", memberIn(entity, evidence.get(i)),
                    evidence.get(i).toString()));
        }
        return html.append(")</font>").toString();
    }

    private String details(final List<Entity> selection) {
        final StringBuilder html = new StringBuilder("<html><body>");
        if(selection.size() > 1) {
            html.append("<b>").append(selection.size()).append(" entities selected</b><ul>");
            for(final Entity entity : selection) {
                html.append("<li>").append(keyLink("entity", entity.getKey(), entity.toString()))
                    .append(stating(entity, entity.getEvidence()));
            }
            html.append("</ul>");
        } else if(selection.size() == 1) {
            final Entity entity = selection.get(0);
            final List<String> attributes = entity.getAttributes();
            html.append("<b>").append(escape(entity.getType())).append("</b>")
                .append(" &ndash; merged from ")
                .append(count(entity.getMembers().size(), "object", "objects"))
                .append(" in ").append(entity.getEvidence().size()).append(" evidence");
            if(entity.hasConflict()) {
                html.append(" &ndash; <font color=\"#be0000\">the evidence conflicts</font>");
            }
            html.append("<table cellspacing=\"0\" cellpadding=\"2\">");
            for(int f=0; f<attributes.size(); ++f) {
                final boolean conflict = entity.hasConflict(f);
                html.append("<tr><td valign=\"top\"><b>").append(escape(attributes.get(f)))
                    .append("</b></td><td>");
                final List<StatedValue> values = entity.getValues(f);
                final List<Entity> targets = entity.getReferences(f);
                if(values.isEmpty() && targets.isEmpty()) {
                    html.append("<font color=\"#999999\">unknown</font>");
                }
                for(int i=0; i<values.size(); ++i) {
                    if(i > 0) {
                        html.append("<br>");
                    }
                    final StatedValue value = values.get(i);
                    html.append(conflict ? "<font color=\"#be0000\">" : "")
                        .append(escape(value.toString()))
                        .append(conflict ? "</font>" : "")
                        .append(stating(entity, value.getEvidence()));
                }
                for(int i=0; i<targets.size(); ++i) {
                    if(i>0 || !values.isEmpty()) {
                        html.append("<br>");
                    }
                    html.append("&rarr; ").append(keyLink("entity", targets.get(i).getKey(),
                            targets.get(i).toString()))
                        .append(stating(entity, entity.getReferenceEvidence(f, targets.get(i))));
                }
                html.append("</td></tr>");
            }
            html.append("</table>").append(notes(entity));

            final StringBuilder incoming = new StringBuilder();
            for(final Entity other : graph.getEntities()) {
                final List<String> otherAttributes = other.getAttributes();
                for(int f=0; f<otherAttributes.size(); ++f) {
                    if(other.getReferences(f).contains(entity)) {
                        incoming.append("<li>").append(keyLink("entity", other.getKey(), other.toString()))
                                .append(" <font color=\"#777777\">(").append(escape(otherAttributes.get(f)))
                                .append(")</font>");
                    }
                }
            }
            if(incoming.length() > 0) {
                html.append("<b>Referenced by</b><ul>").append(incoming).append("</ul>");
            }

            html.append("<b>Objects</b><ul>");
            for(final Member member : entity.getMembers()) {
                html.append("<li>").append(evidenceLink(member))
                    .append(": ").append(escape(Describer.summary(
                            project.getSchema(), member.getInstance())));
                if(member.getInstance().getNote() == null) {
                    html.append(" <font color=\"#777777\">(").append(keyLink("note", member.getKey(), "add note"))
                        .append(")</font>");
                }
            }
            html.append("</ul>");
            if(!entity.getLinks().isEmpty()) {
                html.append("<b>Why merged</b><ul>");
                entity.getLinks().forEach(link -> html.append("<li>").append(why(link)));
                html.append("</ul>");
            }
            html.append(keptApart(entity));
        }
        return html.append("</body></html>").toString();
    }
}
