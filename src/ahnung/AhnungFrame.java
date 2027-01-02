package ahnung;

import ahnung.db.AhnungDatabase;
import ahnung.db.DatabaseDialog;
import ahnung.db.DatabaseFiles;
import ahnung.evidence.Document;
import ahnung.evidence.DocumentPanel;
import ahnung.evidence.DropPlace;
import ahnung.evidence.Evidence;
import ahnung.evidence.EvidenceCellRenderer;
import ahnung.evidence.EvidenceDragging;
import ahnung.evidence.EvidenceFilter;
import ahnung.evidence.EvidenceRows;
import ahnung.evidence.ImageFiles;
import ahnung.evidence.Page;
import ahnung.evidence.PagePanel;
import ahnung.graph.Entity;
import ahnung.graph.GraphPanel;
import ahnung.graph.InstanceKey;
import ahnung.graph.Member;
import ahnung.matricula.MatriculaBook;
import ahnung.matricula.MatriculaImport;
import ahnung.report.ReportDialog;
import ahnung.transcription.ApiSettings;
import betterswing.editor.EditorComponent;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import javax.swing.AbstractAction;
import javax.swing.AbstractButton;
import javax.swing.Box;
import javax.swing.ButtonGroup;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPopupMenu;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.event.ListDataEvent;
import javax.swing.event.ListDataListener;
import static ahnung.evidence.Describer.count;



/**
 * The main window: the evidence list at the left, the knowledge graph merged
 * from it at the right, the menus and the search above. Opens a database
 * first, chosen in the start dialog or given as argument. While it's only
 * looked at, all that changes something is gone.
 */
public class AhnungFrame extends JFrame {

    private final Project project = new Project();
    private final EvidenceCellRenderer evidenceRenderer = new EvidenceCellRenderer();
    /** The evidence passing the chosen filter and matching the search. */
    private final FilteredListModel<Evidence> shownEvidence = new FilteredListModel<>(project.getEvidence());
    /** What the list shows: this evidence, and the pages of the expanded documents. */
    private final EvidenceRows evidenceRows = new EvidenceRows(shownEvidence);
    private final DefaultComboBoxModel<EvidenceFilter> evidenceFilters = new DefaultComboBoxModel<>();
    /** what the evidence list shows, to tell whether it changed */
    private EvidenceFilter shownFilter = null;
    private Search shownSearch = null;

    private final JTextField tfSearch = new HintField("Search (Ctrl+F)", 16);
    private final JLabel lSearch = new JLabel();
    /** searches when typing pauses */
    private final Timer searchTimer = new Timer(150, e -> applySearch());
    private Search search = Search.NONE;
    private final MatriculaImport matricula = new MatriculaImport(project);



    public AhnungFrame() {
        initComponents();
        setIconImages(AppIcon.images());
        initSearch();
        initLook();
        final JMenuItem settings = new JMenuItem("Settings…");
        setKeys(settings, 'S', null);
        settings.addActionListener(e -> ApiSettings.show(this));
        mFile.insert(settings, mFile.getPopupMenu().getComponentIndex(sExit));

        cbEvidenceFilter.setRenderer(new TextRenderer<EvidenceFilter>(filter -> filter==null ? ""
                : filter + " (" + project.getEvidence().stream().filter(filter::test).count() + ")"));
        cbEvidenceFilter.addActionListener(e -> showEvidence());
        updateEvidenceFilters();
        project.getEvidence().addListDataListener(new ListDataListener() { //counts
            @Override
            public void intervalAdded(final ListDataEvent e) {
                cbEvidenceFilter.repaint();
            }
            @Override
            public void intervalRemoved(final ListDataEvent e) {
                cbEvidenceFilter.repaint();
            }
            @Override
            public void contentsChanged(final ListDataEvent e) {
                cbEvidenceFilter.repaint();
            }
        });

        lEvidenceList.setCellRenderer(evidenceRenderer);
        updateEvidenceHeight();
        spEvidenceList.getViewport().addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(final ComponentEvent e) {
                lEvidenceList.setFixedCellWidth(spEvidenceList.getViewport().getWidth());
            }
        });
        lEvidenceList.addListSelectionListener(e -> {
            if(!e.getValueIsAdjusting()) {
                onEvidenceSelection();
            }
        });
        lEvidenceList.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(final MouseEvent e) {
                final int row = Lists.rowAt(lEvidenceList, e);
                if(row<0 || !SwingUtilities.isLeftMouseButton(e)) {
                    return;
                }
                if(evidenceRows.getElementAt(row) instanceof Document && EvidenceCellRenderer.isOnSign(e.getX())) {
                    expandEvidence(row, !evidenceRows.isExpanded(row));
                } else if(e.getClickCount() == 2) {
                    editEvidence(evidenceRows.getElementAt(row));
                }
            }
            @Override
            public void mousePressed(final MouseEvent e) {
                showEvidenceMenu(e);
            }
            @Override
            public void mouseReleased(final MouseEvent e) { //when depends on the system
                showEvidenceMenu(e);
            }
        });
        EvidenceDragging.install(lEvidenceList, evidenceRenderer, (dragged, row, x, y) -> evidenceRows.getDropPlace(
                dragged, row, y, EvidenceCellRenderer.isOutdented(x), showsAll()), this::moveEvidence);
        bind(lEvidenceList, KeyStroke.getKeyStroke(KeyEvent.VK_RIGHT, 0), "expand", () -> onEvidenceExpand(true));
        bind(lEvidenceList, KeyStroke.getKeyStroke(KeyEvent.VK_LEFT, 0), "collapse", () -> onEvidenceExpand(false));
        bind(lEvidenceList, KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0), "remove", () -> {
            if(btEvidenceListRemove.isEnabled()) {
                onEvidenceListRemove(null);
            }
        });
        bind(lEvidenceList, KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "edit", () -> onEvidenceListEdit(null));

        initKeys();
        miConflicts.setToolTipText("Lists the entities whose evidence conflicts, at the left of the graph");

        pGraph.setChangeListener(() -> {
            updateSearchStatus();
            updateConflicts();
            updateMatches();
        });
        pGraph.setProject(project);
        pGraph.setEvidenceOpener(this::openEvidence);
        pGraph.setSelectionListener(this::onGraphSelection);
        project.addPropertyChangeListener(e -> {
            if(Project.DATABASE_PROPERTY.equals(e.getPropertyName())) {
                evidenceRows.collapseAll(); //of the one before
                clearSearch();
                cbEvidenceFilter.setSelectedItem(EvidenceFilter.all());
                updateTitle();
            } else if(Project.VIEWING_PROPERTY.equals(e.getPropertyName())) {
                updateViewing();
            } else if(Project.SCHEMA_PROPERTY.equals(e.getPropertyName())) {
                updateEvidenceFilters();
                shownEvidence.refilter(); //types may be renamed
                evidenceRows.refresh();
                lEvidenceList.repaint();
            }
        });

        final Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setSize(new Dimension(Math.min(1400, screen.width * 9 / 10),
                              Math.min(880, screen.height * 9 / 10)));
        setLocationRelativeTo(null);
        pMain.setResizeWeight(0.2);
        pMain.setDividerLocation(330);
        updateViewing();
    }



    /** The keys of the menus: Alt and the underlined letter, or directly the one beside an item. */
    private void initKeys() {
        setKeys(mFile, 'F', null);
        setKeys(miNew, 'N', KeyStroke.getKeyStroke(KeyEvent.VK_N, InputEvent.CTRL_DOWN_MASK));
        setKeys(miOpen, 'O', KeyStroke.getKeyStroke(KeyEvent.VK_O, InputEvent.CTRL_DOWN_MASK));
        setKeys(miView, 'K', null);
        setKeys(miMode, 'D', null);
        setKeys(miAdd, 'I', KeyStroke.getKeyStroke(KeyEvent.VK_I, InputEvent.CTRL_DOWN_MASK));
        setKeys(miMatricula, 'M', null);
        setKeys(miReport, 'E', KeyStroke.getKeyStroke(KeyEvent.VK_E, InputEvent.CTRL_DOWN_MASK));
        setKeys(mLook, 'L', null);
        setKeys(miExit, 'X', KeyStroke.getKeyStroke(KeyEvent.VK_Q, InputEvent.CTRL_DOWN_MASK));
        setKeys(mEdit, 'E', null);
        setKeys(miSchema, 'S', null);
        setKeys(miMerge, 'M', KeyStroke.getKeyStroke(KeyEvent.VK_M, InputEvent.CTRL_DOWN_MASK));
        setKeys(miCombine, 'C', KeyStroke.getKeyStroke(KeyEvent.VK_G, InputEvent.CTRL_DOWN_MASK));
        setKeys(miTakeOut, 'T', KeyStroke.getKeyStroke(KeyEvent.VK_G,
                InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK));
        setKeys(miSeparate, 'P', KeyStroke.getKeyStroke(KeyEvent.VK_M,
                InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK));
        setKeys(miFind, 'F', KeyStroke.getKeyStroke(KeyEvent.VK_F, InputEvent.CTRL_DOWN_MASK));
        setKeys(mReview, 'R', null);
        setKeys(miConflicts, 'C', null);
        setKeys(miMatches, 'P', null);
        setKeys(miDecisions, 'M', null);
        setKeys(mHelp, 'H', null);
        setKeys(miHelp, 'H', Help.KEY);
        setKeys(miAbout, 'A', null);
    }

    /** @param direct null if there is none */
    private static void setKeys(final JMenuItem item, final char letter, final KeyStroke direct) {
        item.setMnemonic(letter);
        if(direct != null) {
            item.setAccelerator(direct);
        }
    }

    /** The menu to choose the look and feel. */
    private void initLook() {
        final ButtonGroup looks = new ButtonGroup();
        for(final String name : LookAndFeels.getNames()) {
            final JMenuItem item = new JRadioButtonMenuItem(name, name.equals(LookAndFeels.getCurrent()));
            item.addActionListener(e -> SwingUtilities.invokeLater(() -> { //the menu has closed then
                LookAndFeels.change(name);
                updateEvidenceHeight(); //its font may be another
                Settings.setLookAndFeel(name);
            }));
            looks.add(item);
            mLook.add(item);
        }
    }

    /**
     * Cells of one size, as wide as the list: else the list renders all cells
     * to measure them, and makes thumbnails of all evidence.
     */
    private void updateEvidenceHeight() {
        lEvidenceList.setFixedCellHeight(evidenceRenderer.getListCellRendererComponent(lEvidenceList,
                EvidenceCellRenderer.PROTOTYPE, 0, false, false).getPreferredSize().height);
    }

    /** The search field at the right of the menu bar. */
    private void initSearch() {
        searchTimer.setRepeats(false);
        tfSearch.setToolTipText("<html>Shows only the evidence and entities with all these words,"
                + "<br>ignoring case and accents. Types count too, e.g. <i>Person Huber</i>."
                + "<br>Enter: next entity, Shift+Enter: previous, Esc: clear</html>");
        tfSearch.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(final DocumentEvent e) {
                searchTimer.restart();
            }
            @Override
            public void removeUpdate(final DocumentEvent e) {
                searchTimer.restart();
            }
            @Override
            public void changedUpdate(final DocumentEvent e) { }
        });
        bind(tfSearch, KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "nextMatch", () -> revealMatch(1));
        bind(tfSearch, KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, InputEvent.SHIFT_DOWN_MASK),
                "previousMatch", () -> revealMatch(-1));
        bind(tfSearch, KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "clearSearch", this::clearSearch);
        lSearch.setForeground(Color.DARK_GRAY);
        mbMenuBar.add(Box.createHorizontalGlue());
        mbMenuBar.add(lSearch);
        mbMenuBar.add(Box.createHorizontalStrut(8));
        mbMenuBar.add(tfSearch);
        mbMenuBar.add(Box.createHorizontalStrut(4));
    }

    private static void bind(final JComponent component, final KeyStroke key, final String name,
                             final Runnable action) {
        component.getInputMap().put(key, name);
        component.getActionMap().put(name, new AbstractAction() {
            @Override
            public void actionPerformed(final ActionEvent e) {
                action.run();
            }
        });
    }

    /** Searches what's entered now. */
    private void applySearch() {
        searchTimer.stop();
        final Search entered = Search.of(tfSearch.getText());
        if(!entered.equals(search)) {
            search = entered;
            showEvidence();
            pGraph.setSearch(search); //tells to update the status
        }
    }

    private void clearSearch() {
        tfSearch.setText("");
        applySearch();
    }

    /** Shows the next (1) or previous (-1) entity found. */
    private void revealMatch(final int step) {
        applySearch(); //typing may not have paused yet
        pGraph.revealMatch(step);
        updateSearchStatus();
    }

    /** e.g. "12 entities · 3 evidence", "entity 2 of 12 · 3 evidence" */
    private void updateSearchStatus() {
        if(search.isEmpty()) {
            lSearch.setText("");
            return;
        }
        final long evidence = project.getEvidence().stream().filter(search::matches).count();
        final int entities = pGraph.getMatchCount();
        final int revealed = pGraph.getRevealedMatch();
        lSearch.setText((revealed>0 ? "entity " + revealed + " of " + entities
                         : count(entities, "entity", "entities"))
                + " · " + evidence + " evidence");
        lSearch.setForeground(entities+evidence == 0 ? new Color(176, 0, 0) : Color.DARK_GRAY);
    }



    /** Says in Review › Conflicts how many entities have conflicting evidence. */
    private void updateConflicts() {
        final int count = pGraph.getConflictCount();
        miConflicts.setText(count==0 ? "Conflicts" : "Conflicts (" + count + ")");
        miConflicts.setForeground(count==0 ? null : GraphPanel.CONFLICT_COLOR);
        miConflicts.setSelected(pGraph.isConflictsShown());
    }

    /** Says in Review › Possible matches how many pairs of entities may be the same. */
    private void updateMatches() {
        final int count = pGraph.getPossibleMatchCount();
        miMatches.setText(count<0 ? "Possible matches (…)"
                : count==0 ? "Possible matches" : "Possible matches (" + count + ")");
        miMatches.setSelected(pGraph.isPossibleMatchesShown());
    }

    private void updateTitle() {
        final AhnungDatabase database = project.getDatabase();
        setTitle((database!=null ? database.getName() + (project.isViewing() ? " (view only)" : "") + " – " : "")
                + "Ahnung");
    }

    /** What would change something is shown only while that's possible. */
    private void updateViewing() {
        final boolean editing = !project.isViewing();
        for(final JComponent component : new JComponent[]{sAdd, miAdd, miMatricula, miSchema, sMerge, miMerge,
                miSeparate, sCombine, miCombine, miTakeOut, sFind, pEvidenceListBelow}) {
            component.setVisible(editing);
        }
        for(final JMenuItem item : new JMenuItem[]{miAdd, miMatricula, miSchema}) {
            item.setEnabled(editing); //else their keys would still work
        }
        lEvidenceList.setDragEnabled(editing);
        updateEvidenceButtons();
        updateGraphItems();

        miMode.setText(editing ? "Only look at this database" : "Edit this database");
        miMode.setToolTipText(editing ? "Goes on without the possibility to change anything, e.g. by mistake"
                                      : "Goes on with the possibility to change something");
        miMatches.setToolTipText("Lists entities that may be the same, at the right of the graph"
                + (editing ? ", to decide on them" : ""));
        miDecisions.setToolTipText("What was merged and separated by hand" + (editing ? ", to take it back" : ""));
        updateTitle();
    }

    private static void showWarnings(final Component parent, final List<String> warnings) {
        if(!warnings.isEmpty()) {
            JOptionPane.showMessageDialog(parent,
                    Question.list("The schema hasn't got the type of this evidence, it's shown without type:",
                            warnings),
                    "Unknown evidence types", JOptionPane.WARNING_MESSAGE);
        }
    }



    /** Offers the filters of the current schema, keeping the chosen one if it's still there. */
    private void updateEvidenceFilters() {
        final Object chosen = evidenceFilters.getSelectedItem();
        evidenceFilters.removeAllElements();
        evidenceFilters.addElement(EvidenceFilter.all());
        for(final ahnung.schema.Type type : project.getSchema().getEvidenceTypes()) {
            evidenceFilters.addElement(EvidenceFilter.ofType(type.getName()));
        }
        evidenceFilters.addElement(EvidenceFilter.withoutType());
        evidenceFilters.setSelectedItem(evidenceFilters.getIndexOf(chosen)>=0 ? chosen : EvidenceFilter.all());
    }

    private EvidenceFilter getEvidenceFilter() {
        final Object chosen = evidenceFilters.getSelectedItem();
        return chosen instanceof EvidenceFilter ? (EvidenceFilter)chosen : EvidenceFilter.all();
    }

    /**
     * Shows the evidence passing the chosen filter and matching the search,
     * keeping the selection where possible.
     */
    private void showEvidence() {
        final EvidenceFilter filter = getEvidenceFilter();
        final Search matching = search;
        if(filter.equals(shownFilter) && matching.equals(shownSearch)) {
            return;
        }
        shownFilter = filter;
        shownSearch = matching;
        final Set<String> selected = getSelectedEvidence();
        shownEvidence.setFilter(evidence -> filter.test(evidence) && matching.matches(evidence));
        evidenceRows.setFinder(document -> findPages(document, filter, matching));
        setSelectedEvidence(selected);
        updateEvidenceButtons();
    }

    /** @return the pages a shown document is there for, null if it's for all */
    private static List<Page> findPages(final Document document, final EvidenceFilter filter, final Search search) {
        final List<Page> passing = filter.getPages(document), matching = search.getPages(document);
        if(passing==null || matching==null) {
            return passing!=null ? passing : matching;
        }
        final List<Page> both = new ArrayList<>(passing);
        both.retainAll(matching);
        return both.isEmpty() ? null : both; //one page passes, another matches
    }

    /** The buttons act on the selected evidence: without any they are off. */
    private void updateEvidenceButtons() {
        final boolean selected = !lEvidenceList.isSelectionEmpty();
        final boolean all = showsAll(), editing = !project.isViewing();
        btEvidenceListEdit.setEnabled(selected);
        btEvidenceListRemove.setEnabled(selected && editing);
        btEvidenceListUp.setEnabled(selected && all && editing);
        btEvidenceListDown.setEnabled(selected && all && editing);
        final String hidden = "Show all evidence, without search, to reorder it";
        btEvidenceListUp.setToolTipText(all ? "Up" : hidden);
        btEvidenceListDown.setToolTipText(all ? "Down" : hidden);

        final Document document = getOnlySelectedDocument();
        final List<Evidence> documents = getSelectedDocuments();
        final List<Page> pages = getSelectedPages();
        miCombine.setEnabled(editing && !pages.isEmpty() && (documents.isEmpty() || document!=null));
        miCombine.setText(document!=null && !pages.isEmpty() ? "Combine with " + quoted(document)
                                                             : "Combine into document…");
        miTakeOut.setEnabled(editing && (documents.stream().anyMatch(d -> !d.getPages().isEmpty())
                || Arrays.stream(lEvidenceList.getSelectedIndices())
                        .anyMatch(row -> evidenceRows.getDocument(row) != null)));
        miTakeOut.setText(documents.isEmpty() ? "Take out of document" : "Split into single pages…");
    }

    /** @return its label in quotes, cut if it's long, else e.g. "the page": for menus and buttons */
    private static String quoted(final Evidence evidence) {
        final String label = evidence.getLabel();
        return label==null ? evidence.getMention()
                : "“" + (label.length()>40 ? label.substring(0, 39) + "…" : label) + "”";
    }

    /** @param label of the evidence it's about, null if it has none */
    private static String titled(final String title, final String label) {
        return title + (label!=null ? ": " + label : "");
    }

    private List<Evidence> getSelectedDocuments() {
        return lEvidenceList.getSelectedValuesList().stream()
                .filter(evidence -> evidence instanceof Document).collect(Collectors.toList());
    }

    /** @return the selected document if it's the only one, else null */
    private Document getOnlySelectedDocument() {
        final List<Evidence> documents = getSelectedDocuments();
        return documents.size()==1 ? (Document)documents.get(0) : null;
    }

    /** @return the selected pages in list order, without those of selected documents */
    private List<Page> getSelectedPages() {
        final Set<String> selected = getSelectedEvidence();
        final List<Page> pages = new ArrayList<>();
        for(final int row : lEvidenceList.getSelectedIndices()) {
            final Evidence evidence = evidenceRows.getElementAt(row);
            final Document document = evidenceRows.getDocument(row);
            if(evidence instanceof Page && (document==null || !selected.contains(document.getId()))) {
                pages.add((Page)evidence);
            }
        }
        return pages;
    }

    /** @return whether the list shows all evidence: only then it can be reordered */
    private boolean showsAll() {
        return getEvidenceFilter().isAll() && search.isEmpty();
    }

    /** Selects evidence, shown if filtered out and pages with their document expanded. */
    private void selectEvidence(final Collection<String> ids) {
        if(!expandTo(ids)) {
            clearSearch();
        }
        if(!expandTo(ids)) {
            cbEvidenceFilter.setSelectedItem(EvidenceFilter.all());
            expandTo(ids);
        }
        setSelectedEvidence(ids);
        final int[] rows = lEvidenceList.getSelectedIndices();
        if(rows.length > 0) {
            lEvidenceList.ensureIndexIsVisible(rows[rows.length - 1]);
            lEvidenceList.ensureIndexIsVisible(rows[0]);
        }
    }

    /**
     * Expands the documents of pages, as far as the search and the filter show them.
     *
     * @param ids ids of documents and pages
     * @return whether all of them are shown now
     */
    private boolean expandTo(final Collection<String> ids) {
        boolean all = true;
        for(final String id : ids) {
            final Document document = project.getDocumentOf(id);
            if(document!=null && evidenceRows.indexOf(id)<0) {
                evidenceRows.setExpanded(document.getId(), true);
            }
            all &= evidenceRows.indexOf(id) >= 0;
        }
        return all;
    }

    /** @return the ids of the selected documents and pages in list order */
    private Set<String> getSelectedEvidence() {
        return lEvidenceList.getSelectedValuesList().stream().map(Evidence::getId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /** @param ids ids of the evidence to select, if shown */
    private void setSelectedEvidence(final Collection<String> ids) {
        lEvidenceList.setSelectedIndices(evidenceRows.indicesOf(ids));
    }

    /** Shows or hides the pages of the document in the row, the selection stays. */
    private void expandEvidence(final int row, final boolean expand) {
        final Set<String> selected = getSelectedEvidence(); //rows added before a selected one would be selected too
        evidenceRows.setExpanded(evidenceRows.getElementAt(row).getId(), expand);
        setSelectedEvidence(selected);
    }

    /** → and ← in the evidence list: like in a tree, ← goes from a page to its document. */
    private void onEvidenceExpand(final boolean expand) {
        final int row = lEvidenceList.getLeadSelectionIndex();
        if(row<0 || row>=evidenceRows.getSize()) {
            return;
        }
        final Document document = evidenceRows.getDocument(row);
        if(document == null) {
            expandEvidence(row, expand);
        } else if(!expand) {
            final int shown = evidenceRows.indexOf(document.getId());
            lEvidenceList.setSelectedIndex(shown);
            lEvidenceList.ensureIndexIsVisible(shown);
        }
    }

    /** The menu of the evidence list on a right click: what the buttons below and the Edit menu do. */
    private void showEvidenceMenu(final MouseEvent e) {
        final int row = Lists.rowAt(lEvidenceList, e);
        if(!e.isPopupTrigger() || row<0) {
            return;
        }
        if(!lEvidenceList.isSelectedIndex(row)) {
            lEvidenceList.setSelectedIndex(row);
        }
        final JPopupMenu menu = new JPopupMenu();
        menu.add(menuItem(project.isViewing() ? "Look at…" : "Edit…", btEvidenceListEdit));
        if(!project.isViewing()) {
            menu.addSeparator();
            menu.add(menuItem(miCombine.getText(), miCombine));
            menu.add(menuItem(miTakeOut.getText(), miTakeOut));
            menu.addSeparator();
            menu.add(menuItem("Remove…", btEvidenceListRemove));
        }
        menu.show(lEvidenceList, e.getX(), e.getY());
    }

    /** @return an item doing the same as the button */
    private static JMenuItem menuItem(final String text, final AbstractButton button) {
        final JMenuItem item = new JMenuItem(text);
        item.setEnabled(button.isEnabled());
        item.addActionListener(e -> button.doClick(0));
        return item;
    }

    /** Moves the selected evidence one up or down, pages in their document, if the list shows all. */
    private void moveEvidence(final boolean up) {
        if(!showsAll()) { //hidden evidence is in between
            return;
        }
        final Set<String> selected = getSelectedEvidence();
        store("Storing the order failed", () -> project.moveEvidence(selected, up));
        selectEvidence(selected);
    }

    /**
     * Moves evidence to where it was dropped. The list isn't scrolled and no
     * document expanded, to go on with the next: if the page isn't shown any
     * more its document is selected.
     */
    private void moveEvidence(final Evidence dragged, final DropPlace place) {
        final String id = dragged.getId();
        final Document document = project.getDocumentOf(id);
        if(document!=null && !document.getId().equals(place.getDocumentId()) && !confirmInkLoss(Collections.singleton(id), "Move page", "Move")) {
            return;
        }
        if(store("Storing failed", () -> project.moveEvidenceTo(id, place.getDocumentId(), place.getIndex()))) {
            setSelectedEvidence(Collections.singleton(evidenceRows.indexOf(id)>=0 ? id : place.getDocumentId()));
        }
    }

    private void onEvidenceSelection() {
        updateEvidenceButtons();
        final Set<String> ids = new HashSet<>();
        for(final Evidence evidence : lEvidenceList.getSelectedValuesList()) {
            for(final Page page : evidence.getPages()) {
                ids.add(page.getId());
            }
        }
        pGraph.setHighlightedPages(ids);
    }

    /** The items of the Edit menu act on the selected entities, like the buttons above the graph. */
    private void updateGraphItems() {
        miMerge.setEnabled(pGraph.canMerge());
        miSeparate.setEnabled(pGraph.canSeparate());
    }

    private void onGraphSelection() {
        updateGraphItems();
        final Set<String> ids = new HashSet<>();
        for(final Entity entity : pGraph.getSelectedEntities()) {
            for(final Member member : entity.getMembers()) {
                ids.add(member.getEvidence().getId()); //its document too
                ids.add(member.getPage().getId());
            }
        }
        evidenceRenderer.setHighlighted(ids);
        lEvidenceList.repaint();
    }

    /** @return whether it was stored, else cancelled or only looked at */
    private boolean editEvidence(final Evidence evidence) {
        return evidence instanceof Document ? editDocument((Document)evidence) : editPage((Page)evidence, -1);
    }

    /**
     * Edits until it's stored or cancelled.
     *
     * @return whether it was stored, else cancelled
     */
    private <T, P extends JComponent & EditorComponent<T>> boolean edit(final String title, final P panel,
                                                                        final Storing.Storer<T> storer) {
        return Storing.storeEntered(this, "Storing failed", () -> EditorFrame.showEditFrame(this, title, panel), storer);
    }

    /**
     * Edits stored evidence like above, or only shows it if it can't be changed.
     *
     * @param noun what it is
     * @param label what it's called, null if it has none
     * @return whether it was stored, else cancelled or only looked at
     */
    private <T, P extends JComponent & EditorComponent<T>> boolean editStored(final String noun, final String label,
                                                                              final P panel,
                                                                              final Storing.Storer<T> storer) {
        if(project.isViewing()) {
            EditorFrame.showViewFrame(this,
                    titled(Character.toUpperCase(noun.charAt(0)) + noun.substring(1), label), panel);
            return false;
        }
        return edit(titled("Edit " + noun, label), panel, storer);
    }

    /** @return whether it succeeded, else the user was told why, see {@link Storing#store} */
    private boolean store(final String failed, final Storing.Change change) {
        return Storing.store(this, failed, change);
    }

    /**
     * What a page of a document is can still be entered if it wasn't yet: they
     * are added all at once.
     *
     * @param stored page of the project
     * @param instanceId object to show first, -1 for any
     * @return whether it was stored, else cancelled or only looked at
     */
    private boolean editPage(final Page stored, final int instanceId) {
        final PagePanel panel;
        final boolean inDocument = project.getDocumentOf(stored.getId()) != null;
        if(inDocument && stored.isAsLoaded() && !project.isViewing()) {
            panel = PagePanel.ofNew(project.getSchema(), stored);
        } else {
            panel = new PagePanel(project.getSchema());
            panel.set(stored);
        }
        panel.selectInstance(instanceId);
        return editStored("evidence", stored.getLabel()!=null || inDocument ? project.getPageName(stored.getId()) : null,
                panel, page -> project.setPage(page, panel.getIdMapping()));
    }

    /** @return whether it was stored, else cancelled or only looked at */
    private boolean editDocument(final Document stored) {
        final DocumentPanel panel = new DocumentPanel(project.getSchema());
        panel.set(stored);
        return editStored("document", stored.getLabel(), panel, project::setDocument);
    }

    private void openEvidence(final InstanceKey key) {
        final Page page = project.getPage(key.getPageId());
        if(page == null) {
            return;
        }
        final Set<String> id = Collections.singleton(page.getId());
        if(expandTo(id)) { //a filtered out one isn't selected, the filter stays
            selectEvidence(id);
        }
        editPage(page, key.getInstanceId());
    }

    /**
     * Adds new pages on their own, one dialog each: type and attributes are entered
     * completely first, they're hard to change later; then its objects, or
     * later. Cancelling stops adding.
     */
    private void addEvidence(final List<Page> added) {
        for(int i=0; i<added.size(); ++i) {
            final String title = titled("New evidence" + (added.size()>1 ? " " + (i+1) + " of " + added.size() : ""),
                    added.get(i).getLabel());
            if(!edit(title, PagePanel.ofNew(project.getSchema(), added.get(i)), page -> selectEvidence(
                    Collections.singleton(project.addEvidence(page).getId())))) {
                return;
            }
        }
    }

    /**
     * Adds a document: what it is is entered first, its pages are described
     * later.
     *
     * @param pages its pages, new ones or of the project
     * @param storer stores it and selects it
     */
    private void addDocument(final List<Page> pages, final Storing.Storer<Document> storer) {
        edit("New document of " + count(pages.size(), "page", "pages"), DocumentPanel.ofNew(project.getSchema(),
                new Document(pages)), storer);
    }

    /** Shows a document just stored with its pages. */
    private void showNew(final Document document) {
        selectEvidence(Collections.singleton(document.getId()));
        expandEvidence(evidenceRows.indexOf(document.getId()), true);
    }

    /**
     * Asks how to add the images, unless there is only one way: to the
     * selected document, as a new one, or each on its own.
     */
    private void addPages(final List<Page> added) {
        final Document document = getDocumentToAddTo();
        if(added.size()==1 && document==null) {
            addEvidence(added);
            return;
        }
        final String to = "Add to " + (document!=null ? quoted(document) : "");
        final String combined = "New document", single = "Single pages";
        final List<Object> options = new ArrayList<>();
        final StringBuilder text = new StringBuilder("Add ")
                .append(added.size()==1 ? quoted(added.get(0)) : added.size() + " images").append('?').append('\n');
        if(document != null) {
            options.add(to);
            text.append("\n• ").append(to).append(": after its last page, to be described later");
        }
        if(added.size() > 1) {
            options.add(combined);
            text.append("\n• ").append(combined).append(": pages belonging together, e.g. of a book, to be described later");
        }
        options.add(single);
        text.append("\n• ").append(single).append(": evidence on its own, e.g. photographs")
            .append(added.size()==1 ? "" : ", described one after another");
        options.add("Cancel");
        final int answer = JOptionPane.showOptionDialog(this, text, "Add images", JOptionPane.DEFAULT_OPTION,
                JOptionPane.QUESTION_MESSAGE, null, options.toArray(), options.get(0));
        final Object chosen = answer>=0 ? options.get(answer) : null;
        if(to.equals(chosen)) {
            store("Storing failed", () -> selectEvidence(project.addPages(
                    document.getId(), document.getPages().size(), added).stream()
                    .map(Page::getId).collect(Collectors.toList())));
        } else if(combined.equals(chosen)) {
            addDocument(added, entered -> showNew(project.addEvidence(entered)));
        } else if(single.equals(chosen)) {
            addEvidence(added);
        }
    }

    /** @return the document if only it or pages of it are selected, else null */
    private Document getDocumentToAddTo() {
        Evidence only = null;
        for(final int row : lEvidenceList.getSelectedIndices()) {
            final Document document = evidenceRows.getDocument(row);
            final Evidence evidence = document!=null ? document : evidenceRows.getElementAt(row);
            if(only!=null && only!=evidence) {
                return null;
            }
            only = evidence;
        }
        return only instanceof Document ? (Document)only : null;
    }

    /**
     * Pages leaving their document take the ink stating its values with them.
     *
     * @return whether there is none, or the user accepts that it's lost
     */
    private boolean confirmInkLoss(final Collection<String> pageIds, final String title, final String action) {
        final List<String> lost = project.getInkOnlyIn(pageIds);
        return lost.isEmpty() || Question.confirm(this, title, Question.list(
                "The values stay, but the ink marked for them on these pages gets lost:", lost), action);
    }



    /**
     * Notes on possible matches are only stored with a decision.
     *
     * @return whether there are none without, or the user accepts that they're lost
     */
    private boolean confirmNotesLoss(final Component parent) {
        final List<String> notes = pGraph.getUndecidedNotes();
        return notes.isEmpty() || Question.confirm(parent, "Notes on possible matches", Question.list(
                "You haven't decided yet whether they are the same, these notes get lost:", notes), "Discard");
    }

    /**
     * Opens or creates the database and shows its content. The one open
     * before is closed then, it stays if this fails.
     *
     * @param parent for messages
     * @return whether it's open now, else the user was told why or stays with the one before
     */
    boolean open(final Component parent, final DatabaseFiles files, final DatabaseDialog.Mode mode) {
        final AhnungDatabase before = project.getDatabase();
        if(before!=null && files.equals(before.getFiles()) && mode!=DatabaseDialog.Mode.CREATE) {
            return reopen(parent, mode == DatabaseDialog.Mode.VIEW);
        }
        if(!confirmNotesLoss(parent)) {
            return false;
        }
        AhnungDatabase database = null;
        try {
            database = mode==DatabaseDialog.Mode.CREATE ? AhnungDatabase.create(files)
                    : mode==DatabaseDialog.Mode.VIEW ? AhnungDatabase.view(files) : AhnungDatabase.open(files);
            showWarnings(parent, project.open(database));
            return true;
        } catch(final IOException | SQLException | RuntimeException ex) {
            final boolean opened = database!=null && project.getDatabase()==database;
            Storing.showError(parent, opened ? "Closing the database open before failed" : "“" + files.getName()
                    + "” can't be " + (mode==DatabaseDialog.Mode.CREATE ? "created" : "opened"), ex);
            return opened;
        }
    }

    /**
     * Opens the same database again, to edit it or only to look at it. If this
     * fails it stays as it was.
     *
     * @return whether it's open for that now, else the user was told why
     */
    private boolean reopen(final Component parent, final boolean viewing) {
        final Set<String> selected = getSelectedEvidence();
        final String name = project.getDatabase().getName();
        final List<String> warnings;
        try {
            warnings = project.reopen(viewing);
        } catch(final IOException | SQLException | RuntimeException ex) {
            Storing.showError(parent, "“" + name + "” can't be " + (viewing ? "looked at" : "edited"), ex);
            if(project.getDatabase() == null) { //not even as it was, e.g. its drive is gone
                openFirst();
            } else {
                setSelectedEvidence(selected);
            }
            return false;
        }
        setSelectedEvidence(selected);
        showWarnings(parent, warnings);
        return true;
    }

    /** Asks for a database to work on, without one there is nothing to do. */
    private void openFirst() {
        if(!DatabaseDialog.show(this::open)) {
            dispose();
            System.exit(0);
        }
    }

    /**
     * Opens a database without asking for it.
     *
     * @param path of its folder or one of its files
     */
    private boolean open(final String path) {
        final DatabaseFiles files = DatabaseFiles.find(new File(path));
        if(files == null) {
            JOptionPane.showMessageDialog(this, "“" + path + "” isn't a database.",
                    "Ahnung", JOptionPane.ERROR_MESSAGE);
            return false;
        }
        return open(this, files, DatabaseDialog.Mode.EDIT);
    }



    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        pMain = new javax.swing.JSplitPane();
        pEvidenceList = new javax.swing.JPanel();
        cbEvidenceFilter = new javax.swing.JComboBox<>();
        spEvidenceList = new javax.swing.JScrollPane();
        lEvidenceList = new javax.swing.JList<>();
        pEvidenceListBelow = new javax.swing.JPanel();
        pEvidenceListControls = new javax.swing.JPanel();
        btEvidenceListAdd = new javax.swing.JButton();
        btEvidenceListEdit = new javax.swing.JButton();
        btEvidenceListRemove = new javax.swing.JButton();
        lEvidenceListGap = new javax.swing.JLabel();
        btEvidenceListUp = new javax.swing.JButton();
        btEvidenceListDown = new javax.swing.JButton();
        pGraph = new ahnung.graph.GraphPanel();
        mbMenuBar = new javax.swing.JMenuBar();
        mFile = new javax.swing.JMenu();
        miNew = new javax.swing.JMenuItem();
        miOpen = new javax.swing.JMenuItem();
        miView = new javax.swing.JMenuItem();
        miMode = new javax.swing.JMenuItem();
        sAdd = new javax.swing.JPopupMenu.Separator();
        miAdd = new javax.swing.JMenuItem();
        miMatricula = new javax.swing.JMenuItem();
        sReport = new javax.swing.JPopupMenu.Separator();
        miReport = new javax.swing.JMenuItem();
        sLook = new javax.swing.JPopupMenu.Separator();
        mLook = new javax.swing.JMenu();
        sExit = new javax.swing.JPopupMenu.Separator();
        miExit = new javax.swing.JMenuItem();
        mEdit = new javax.swing.JMenu();
        miSchema = new javax.swing.JMenuItem();
        sMerge = new javax.swing.JPopupMenu.Separator();
        miMerge = new javax.swing.JMenuItem();
        miSeparate = new javax.swing.JMenuItem();
        sCombine = new javax.swing.JPopupMenu.Separator();
        miCombine = new javax.swing.JMenuItem();
        miTakeOut = new javax.swing.JMenuItem();
        sFind = new javax.swing.JPopupMenu.Separator();
        miFind = new javax.swing.JMenuItem();
        mReview = new javax.swing.JMenu();
        miConflicts = new javax.swing.JCheckBoxMenuItem();
        miMatches = new javax.swing.JCheckBoxMenuItem();
        sDecisions = new javax.swing.JPopupMenu.Separator();
        miDecisions = new javax.swing.JMenuItem();
        mHelp = new javax.swing.JMenu();
        miHelp = new javax.swing.JMenuItem();
        miAbout = new javax.swing.JMenuItem();

        setDefaultCloseOperation(javax.swing.WindowConstants.DO_NOTHING_ON_CLOSE);
        addWindowListener(new java.awt.event.WindowAdapter() {
            public void windowClosing(java.awt.event.WindowEvent evt) {
                onWindowClosing(evt);
            }
        });

        pEvidenceList.setLayout(new java.awt.BorderLayout(0, 4));

        cbEvidenceFilter.setModel(evidenceFilters);
        cbEvidenceFilter.setToolTipText("Which evidence to show");
        pEvidenceList.add(cbEvidenceFilter, java.awt.BorderLayout.NORTH);

        lEvidenceList.setModel(evidenceRows);
        spEvidenceList.setViewportView(lEvidenceList);

        pEvidenceList.add(spEvidenceList, java.awt.BorderLayout.CENTER);

        pEvidenceListBelow.setLayout(new java.awt.BorderLayout());

        pEvidenceListControls.setLayout(new java.awt.GridLayout(1, 0, 2, 0));

        btEvidenceListAdd.setText("＋");
        btEvidenceListAdd.setToolTipText("Add images");
        btEvidenceListAdd.setMargin(new java.awt.Insets(1, 6, 1, 6));
        btEvidenceListAdd.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onEvidenceListAdd(evt);
            }
        });
        pEvidenceListControls.add(btEvidenceListAdd);

        btEvidenceListEdit.setText("✎");
        btEvidenceListEdit.setToolTipText("Edit (Enter)");
        btEvidenceListEdit.setMargin(new java.awt.Insets(1, 6, 1, 6));
        btEvidenceListEdit.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onEvidenceListEdit(evt);
            }
        });
        pEvidenceListControls.add(btEvidenceListEdit);

        btEvidenceListRemove.setText("－");
        btEvidenceListRemove.setToolTipText("Remove (Delete)");
        btEvidenceListRemove.setMargin(new java.awt.Insets(1, 6, 1, 6));
        btEvidenceListRemove.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onEvidenceListRemove(evt);
            }
        });
        pEvidenceListControls.add(btEvidenceListRemove);
        pEvidenceListControls.add(lEvidenceListGap);

        btEvidenceListUp.setText("˄");
        btEvidenceListUp.setToolTipText("Up");
        btEvidenceListUp.setMargin(new java.awt.Insets(1, 6, 1, 6));
        btEvidenceListUp.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onEvidenceListUp(evt);
            }
        });
        pEvidenceListControls.add(btEvidenceListUp);

        btEvidenceListDown.setText("˅");
        btEvidenceListDown.setToolTipText("Down");
        btEvidenceListDown.setMargin(new java.awt.Insets(1, 6, 1, 6));
        btEvidenceListDown.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onEvidenceListDown(evt);
            }
        });
        pEvidenceListControls.add(btEvidenceListDown);

        pEvidenceListBelow.add(pEvidenceListControls, java.awt.BorderLayout.WEST);

        pEvidenceList.add(pEvidenceListBelow, java.awt.BorderLayout.SOUTH);

        pMain.setLeftComponent(pEvidenceList);
        pMain.setRightComponent(pGraph);

        getContentPane().add(pMain, java.awt.BorderLayout.CENTER);

        mFile.setText("File");

        miNew.setText("New database…");
        miNew.setToolTipText("Creates a database and goes on with it");
        miNew.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onNew(evt);
            }
        });
        mFile.add(miNew);

        miOpen.setText("Open database…");
        miOpen.setToolTipText("Closes this database and goes on with another one");
        miOpen.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onOpen(evt);
            }
        });
        mFile.add(miOpen);

        miView.setText("Look at database…");
        miView.setToolTipText("Closes this database and goes on with another one, without changing it");
        miView.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onView(evt);
            }
        });
        mFile.add(miView);

        miMode.setText("Only look at this database");
        miMode.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onMode(evt);
            }
        });
        mFile.add(miMode);
        mFile.add(sAdd);

        miAdd.setText("Add images…");
        miAdd.setToolTipText("Adds images from this computer as new evidence");
        miAdd.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onEvidenceListAdd(evt);
            }
        });
        mFile.add(miAdd);

        miMatricula.setText("Add from Matricula Online…");
        miMatricula.setToolTipText("Downloads the scan shown on a Matricula Online page as new evidence");
        miMatricula.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onMatricula(evt);
            }
        });
        mFile.add(miMatricula);
        mFile.add(sReport);

        miReport.setText("Export report…");
        miReport.setToolTipText("Writes everything in this database to a folder, to read in any browser");
        miReport.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onReport(evt);
            }
        });
        mFile.add(miReport);
        mFile.add(sLook);

        mLook.setText("Look and feel");
        mFile.add(mLook);
        mFile.add(sExit);

        miExit.setText("Exit");
        miExit.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onExit(evt);
            }
        });
        mFile.add(miExit);

        mbMenuBar.add(mFile);

        mEdit.setText("Edit");

        miSchema.setText("Edit schema…");
        miSchema.setToolTipText("Types of evidence and objects, and their attributes");
        miSchema.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onSchema(evt);
            }
        });
        mEdit.add(miSchema);
        mEdit.add(sMerge);

        miMerge.setText("Merge selected…");
        miMerge.setToolTipText("The selected entities are the same, even if their evidence conflicts");
        miMerge.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onMerge(evt);
            }
        });
        mEdit.add(miMerge);

        miSeparate.setText("Separate…");
        miSeparate.setToolTipText("Some objects merged into the selected entity are something else");
        miSeparate.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onSeparate(evt);
            }
        });
        mEdit.add(miSeparate);
        mEdit.add(sCombine);

        miCombine.setText("Combine into document…");
        miCombine.setToolTipText("The selected pages belong together, e.g. those of a book");
        miCombine.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onCombine(evt);
            }
        });
        mEdit.add(miCombine);

        miTakeOut.setText("Take out of document");
        miTakeOut.setToolTipText("The selected pages are evidence on their own");
        miTakeOut.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onTakeOut(evt);
            }
        });
        mEdit.add(miTakeOut);
        mEdit.add(sFind);

        miFind.setText("Find");
        miFind.setToolTipText("Goes to the search field");
        miFind.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onFind(evt);
            }
        });
        mEdit.add(miFind);

        mbMenuBar.add(mEdit);

        mReview.setText("Review");

        miConflicts.setText("Conflicts");
        miConflicts.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onConflicts(evt);
            }
        });
        mReview.add(miConflicts);

        miMatches.setText("Possible matches");
        miMatches.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onMatches(evt);
            }
        });
        mReview.add(miMatches);
        mReview.add(sDecisions);

        miDecisions.setText("Manual decisions…");
        miDecisions.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onDecisions(evt);
            }
        });
        mReview.add(miDecisions);

        mbMenuBar.add(mReview);

        mHelp.setText("Help");

        miHelp.setText("Help");
        miHelp.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onHelp(evt);
            }
        });
        mHelp.add(miHelp);

        miAbout.setText("About");
        miAbout.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                onAbout(evt);
            }
        });
        mHelp.add(miAbout);

        mbMenuBar.add(mHelp);

        setJMenuBar(mbMenuBar);

        pack();
    }// </editor-fold>//GEN-END:initComponents



    private void onEvidenceListAdd(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onEvidenceListAdd
        final List<Page> added = ImageFiles.choosePages(this);
        if(!added.isEmpty()) {
            addPages(added);
        }
    }//GEN-LAST:event_onEvidenceListAdd

    private void onNew(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onNew
        DatabaseDialog.create(this, this::open);
    }//GEN-LAST:event_onNew

    private void onOpen(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onOpen
        DatabaseDialog.open(this, this::open);
    }//GEN-LAST:event_onOpen

    private void onView(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onView
        DatabaseDialog.view(this, this::open);
    }//GEN-LAST:event_onView

    private void onMode(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onMode
        setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        try {
            reopen(this, !project.isViewing());
        } finally {
            setCursor(null);
        }
    }//GEN-LAST:event_onMode

    private void onHelp(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onHelp
        Help.show(this, Help.Topic.CONTENTS);
    }//GEN-LAST:event_onHelp

    private void onAbout(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onAbout
        About.show(this);
    }//GEN-LAST:event_onAbout

    private void onEvidenceListUp(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onEvidenceListUp
        moveEvidence(true);
    }//GEN-LAST:event_onEvidenceListUp

    private void onEvidenceListEdit(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onEvidenceListEdit
        for(final Evidence evidence : lEvidenceList.getSelectedValuesList()) {
            if(!editEvidence(evidence)) {
                break; //cancelling stops editing them; looking at one is enough
            }
        }
    }//GEN-LAST:event_onEvidenceListEdit

    private void onEvidenceListDown(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onEvidenceListDown
        moveEvidence(false);
    }//GEN-LAST:event_onEvidenceListDown

    private void onEvidenceListRemove(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onEvidenceListRemove
        final List<Evidence> removed = getSelectedDocuments();
        final int documents = removed.size();
        removed.addAll(getSelectedPages());
        if(removed.isEmpty()) {
            return;
        }
        final Evidence first = removed.get(0);
        final int pages = removed.subList(0, documents).stream().mapToInt(d -> d.getPages().size()).sum();
        final boolean described = removed.stream().flatMap(evidence -> evidence.getPages().stream())
                .anyMatch(page -> !page.getSnippet().isEmpty());
        final Set<String> ids = removed.stream().map(Evidence::getId).collect(Collectors.toSet());
        final List<String> lostInk = project.getInkOnlyIn(ids);
        if(!Question.confirm(this, "Remove evidence",
                "Remove " + (removed.size()>1 ? removed.size() + " evidence"
                             : project.getDocumentOf(first.getId())!=null ? project.getPageName(first.getId())
                             : first.getMention())
                + (documents==0 ? "" : pages==1 ? " with its page" : " with all " + count(pages, "page", "pages"))
                + (!described ? "" : (documents==0 ? " with" : " and") + " the knowledge deduced from it")
                + " from the database? This can't be undone."
                + (lostInk.isEmpty() ? "" : "\nThis ink gets lost too: " + String.join(", ", lostInk) + "."), "Remove")) {
            return;
        }
        store("Removing failed", () -> project.removeEvidence(ids));
    }//GEN-LAST:event_onEvidenceListRemove



    private void onMatricula(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onMatricula
        final MatriculaImport.Added added = matricula.ask(this, getDocumentToAddTo());
        if(added != null) {
            addMatricula(added);
        }
    }//GEN-LAST:event_onMatricula

    /** Adds a scan on its own or to the document of its book, at its place there. */
    private void addMatricula(final MatriculaImport.Added added) {
        edit(titled(added.getDocument()==null ? "New evidence" : "New page of " + added.getDocument(),
                added.getPage().getLabel()), PagePanel.ofNew(added.getSchema(), added.getPage()),
                entered -> selectEvidence(Collections.singleton(added.store(entered).getId())));
    }

    /**
     * Adds a scan as if it was downloaded.
     *
     * @param address of its page
     * @param book what the page says about it
     */
    void addMatricula(final Page scan, final URI address, final MatriculaBook book) {
        final MatriculaImport.Added added = matricula.place(this, scan, address, book, getDocumentToAddTo());
        if(added != null) {
            addMatricula(added);
        }
    }

    private void onReport(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onReport
        ReportDialog.showDialog(this, project);
    }//GEN-LAST:event_onReport

    private void onWindowClosing(java.awt.event.WindowEvent evt) {//GEN-FIRST:event_onWindowClosing
        exit();
    }//GEN-LAST:event_onWindowClosing

    private void onExit(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onExit
        exit();
    }//GEN-LAST:event_onExit

    private void exit() {
        if(ModalFrame.isBlocked(this)) {
            return; //by the task bar while evidence is edited
        }
        if(!confirmNotesLoss(this)) {
            return;
        }
        close();
        dispose();
        System.exit(0);
    }

    /** Closes the database, which shuts it down. */
    void close() {
        try {
            project.close();
        } catch(final SQLException ex) {
            Storing.showError(this, "Closing the database failed", ex);
        }
    }



    private void onSchema(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onSchema
        SchemaEditing.edit(this, project);
    }//GEN-LAST:event_onSchema

    private void onMerge(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onMerge
        pGraph.mergeSelected();
    }//GEN-LAST:event_onMerge

    private void onCombine(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onCombine
        final Document document = getOnlySelectedDocument();
        final List<Page> pages = getSelectedPages();
        final List<String> ids = pages.stream().map(Page::getId).collect(Collectors.toList());
        if(ids.isEmpty() || !confirmInkLoss(ids, "Combine pages", "Combine")) {
            return;
        }
        if(document != null) {
            store("Storing failed", () -> {
                project.moveToDocument(document.getId(), ids);
                selectEvidence(ids);
            });
        } else {
            addDocument(pages, entered -> showNew(project.combine(entered)));
        }
    }//GEN-LAST:event_onCombine

    private void onTakeOut(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onTakeOut
        final List<Evidence> documents = getSelectedDocuments();
        final List<Page> pages = getSelectedPages();
        final List<String> ids = new ArrayList<>(), pageIds = new ArrayList<>();
        pages.forEach(page -> ids.add(page.getId()));
        if(!documents.isEmpty()) {
            final int count = documents.stream().mapToInt(document -> document.getPages().size()).sum();
            if(!Question.confirm(this, "Split document",
                    "Split " + (documents.size()==1 ? quoted(documents.get(0)) : documents.size() + " documents")
                    + " into " + count(count, "page", "pages") + "? The pages stay with everything deduced from them,\n"
                    + "but what the document itself is gets lost: its type, attributes and note."
                    + " This can't be undone.", "Split")) {
                return;
            }
        } else if(!confirmInkLoss(ids, "Take out of document", "Take out")) {
            return;
        }
        pageIds.addAll(ids);
        for(final Evidence document : documents) {
            ids.add(document.getId());
            document.getPages().forEach(page -> pageIds.add(page.getId()));
        }
        store("Storing failed", () -> {
            project.takeOut(ids);
            selectEvidence(pageIds);
        });
    }//GEN-LAST:event_onTakeOut

    private void onSeparate(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onSeparate
        pGraph.separateSelected();
    }//GEN-LAST:event_onSeparate

    private void onFind(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onFind
        tfSearch.requestFocusInWindow();
        tfSearch.selectAll();
    }//GEN-LAST:event_onFind

    private void onDecisions(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onDecisions
        DecisionsPanel.showDialog(this, project);
    }//GEN-LAST:event_onDecisions

    private void onConflicts(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onConflicts
        pGraph.setConflictsShown(miConflicts.isSelected());
    }//GEN-LAST:event_onConflicts

    private void onMatches(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_onMatches
        pGraph.setPossibleMatchesShown(miMatches.isSelected());
    }//GEN-LAST:event_onMatches



    /**
     * @param args optionally the database to open, its folder or a file in
     *        it; else the start dialog asks
     */
    public static void main(final String[] args) {
        LookAndFeels.install(Settings.getLookAndFeel());

        SwingUtilities.invokeLater(() -> {
            final AhnungFrame frame = new AhnungFrame();
            if(args.length==0 || !frame.open(args[0])) {
                frame.openFirst();
            }
            frame.setVisible(true);
        });
    }

    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JButton btEvidenceListAdd;
    private javax.swing.JButton btEvidenceListDown;
    private javax.swing.JButton btEvidenceListEdit;
    private javax.swing.JButton btEvidenceListRemove;
    private javax.swing.JButton btEvidenceListUp;
    private javax.swing.JComboBox<EvidenceFilter> cbEvidenceFilter;
    private javax.swing.JList<Evidence> lEvidenceList;
    private javax.swing.JLabel lEvidenceListGap;
    private javax.swing.JMenu mEdit;
    private javax.swing.JMenu mFile;
    private javax.swing.JMenu mHelp;
    private javax.swing.JMenu mLook;
    private javax.swing.JMenu mReview;
    private javax.swing.JMenuBar mbMenuBar;
    private javax.swing.JMenuItem miAbout;
    private javax.swing.JMenuItem miAdd;
    private javax.swing.JMenuItem miCombine;
    private javax.swing.JCheckBoxMenuItem miConflicts;
    private javax.swing.JMenuItem miDecisions;
    private javax.swing.JMenuItem miExit;
    private javax.swing.JMenuItem miFind;
    private javax.swing.JMenuItem miHelp;
    private javax.swing.JCheckBoxMenuItem miMatches;
    private javax.swing.JMenuItem miMatricula;
    private javax.swing.JMenuItem miMerge;
    private javax.swing.JMenuItem miMode;
    private javax.swing.JMenuItem miNew;
    private javax.swing.JMenuItem miOpen;
    private javax.swing.JMenuItem miReport;
    private javax.swing.JMenuItem miSchema;
    private javax.swing.JMenuItem miSeparate;
    private javax.swing.JMenuItem miTakeOut;
    private javax.swing.JMenuItem miView;
    private javax.swing.JPanel pEvidenceList;
    private javax.swing.JPanel pEvidenceListBelow;
    private javax.swing.JPanel pEvidenceListControls;
    private ahnung.graph.GraphPanel pGraph;
    private javax.swing.JSplitPane pMain;
    private javax.swing.JPopupMenu.Separator sAdd;
    private javax.swing.JPopupMenu.Separator sCombine;
    private javax.swing.JPopupMenu.Separator sDecisions;
    private javax.swing.JPopupMenu.Separator sExit;
    private javax.swing.JPopupMenu.Separator sFind;
    private javax.swing.JPopupMenu.Separator sLook;
    private javax.swing.JPopupMenu.Separator sMerge;
    private javax.swing.JPopupMenu.Separator sReport;
    private javax.swing.JScrollPane spEvidenceList;
    // End of variables declaration//GEN-END:variables
}
