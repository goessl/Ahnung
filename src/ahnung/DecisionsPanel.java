package ahnung;

import ahnung.evidence.Describer;
import ahnung.evidence.Evidence;
import ahnung.evidence.Instance;
import ahnung.evidence.NoteArea;
import ahnung.graph.Decision;
import ahnung.graph.InstanceKey;
import betterswing.collections.ListModifications;
import betterswing.collections.lists.ArrayListModel;
import betterswing.editor.Confirmed;
import betterswing.editor.EditorComponent;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;

import static ahnung.evidence.Describer.escape;
import static ahnung.evidence.Describer.noteHtml;



/**
 * Lists the manual merge decisions, to take some back or write notes on them.
 */
public class DecisionsPanel extends JPanel implements EditorComponent<List<Decision>> {

    private final Project project;
    private final ArrayListModel<Decision> decisions = new ArrayListModel<>();
    private final JList<Decision> lDecisions = new JList<>(decisions);
    private final JButton btNote = Buttons.small("✎", "Write a note on the selected decisions, e.g. why");
    private final JButton btRemove = Buttons.small("－", "Take the selected decisions back");
    private List<Decision> initial = new ArrayList<>();



    public DecisionsPanel(final Project project) {
        super(new BorderLayout(4, 8));
        this.project = project;
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        lDecisions.setVisibleRowCount(14);
        lDecisions.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(final JList<?> list,
                    final Object value, final int index,
                    final boolean isSelected, final boolean cellHasFocus) {
                return super.getListCellRendererComponent(list,
                        describe((Decision)value, isSelected), index, isSelected, cellHasFocus);
            }
        });
        final JScrollPane scroll = new JScrollPane(lDecisions);
        scroll.setPreferredSize(new java.awt.Dimension(640, 300));
        add(scroll, BorderLayout.CENTER);
        btRemove.addActionListener(e ->
                ListModifications.remove(decisions, lDecisions.getSelectedIndices()));
        btNote.addActionListener(e -> editNote());
        lDecisions.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(final MouseEvent e) {
                if(e.getClickCount()==2 && SwingUtilities.isLeftMouseButton(e) && btNote.isVisible()) {
                    editNote();
                }
            }
        });
        add(Buttons.row(Arrays.asList(btNote, btRemove), Collections.<JButton>emptyList()), BorderLayout.SOUTH);

        final JPanel pHeader = new JPanel(new BorderLayout(8, 0));
        pHeader.add(new JLabel("What you decided is the same (≡) or not (≠):"), BorderLayout.CENTER);
        pHeader.add(Help.button(Help.Topic.DECISIONS), BorderLayout.EAST);
        Help.install(this, Help.Topic.DECISIONS);
        add(pHeader, BorderLayout.NORTH);
    }



    private String describe(final InstanceKey key) {
        final Evidence evidence = project.getEvidence(key.getEvidenceId());
        final Instance instance = project.getInstance(key);
        if(evidence==null || instance==null) {
            return "(missing)";
        }
        return Describer.summary(project.getSchema(), instance) + " in " + evidence;
    }

    /** @return with the note below */
    private String describe(final Decision decision, final boolean selected) {
        final StringBuilder html = new StringBuilder("<html>").append(escape(describe(decision.getFirst())))
                .append(decision.getKind()==Decision.Kind.SAME ? " &nbsp; ≡ &nbsp; " : " &nbsp; ≠ &nbsp; ")
                .append(escape(describe(decision.getSecond())));
        if(decision.getNote() != null) {
            html.append("<br>").append(selected ? "" : "<font color=\"#666666\">")
                .append(noteHtml(decision.getNote())).append(selected ? "" : "</font>");
        }
        return html.append("</html>").toString();
    }

    /** One note for all selected: merging or separating several objects makes several decisions. */
    private void editNote() {
        final int[] indices = lDecisions.getSelectedIndices();
        if(indices.length == 0) {
            return;
        }
        final Set<String> notes = new HashSet<>();
        for(final int index : indices) {
            notes.add(decisions.get(index).getNote());
        }
        final String common = notes.size()==1 ? notes.iterator().next() : null;
        final Confirmed<String> note = EditorDialog.showEditDialog(this, indices.length==1 ? "Note on the decision"
                : "Note on " + indices.length + " decisions", new NoteArea(8, 40), common);
        if(note.isPresent() && !Objects.equals(note.get(), common)) {
            setNote(indices, note.get());
        }
    }

    /** @param note nullable */
    void setNote(final int[] indices, final String note) {
        for(final int index : indices) {
            decisions.set(index, decisions.get(index).withNote(note));
        }
    }



    @Override
    public void setEditable(final boolean editable) {
        btNote.setVisible(editable);
        btRemove.setVisible(editable);
    }

    @Override
    public boolean isDirty() {
        return !decisions.equals(initial);
    }

    @Override
    public List<Decision> get() {
        return new ArrayList<>(decisions);
    }

    @Override
    public void set(final List<Decision> value) {
        initial = value!=null ? new ArrayList<>(value) : new ArrayList<Decision>();
        decisions.clear();
        decisions.addAll(initial);
    }



    public static Confirmed<List<Decision>>
        showEditDialog(final Component parent, final Project project) {
        return EditorDialog.showEditDialog(parent, "Manual decisions",
                new DecisionsPanel(project), project.getDecisions());
    }
}
