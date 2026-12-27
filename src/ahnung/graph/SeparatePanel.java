package ahnung.graph;

import ahnung.EditorDialog;
import ahnung.Help;
import ahnung.evidence.Describer;
import ahnung.evidence.NoteArea;
import ahnung.schema.Schema;
import betterswing.editor.Confirmed;
import betterswing.editor.EditorComponent;
import betterswing.editor.InvalidInputException;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;



/**
 * Chooses the objects of an entity that are something else, with a note on it.
 */
public class SeparatePanel extends JPanel implements EditorComponent<SeparatePanel.Separation> {

    /** What was chosen. */
    public static final class Separation {
        private final Set<InstanceKey> apart;
        private final String note;

        Separation(final Set<InstanceKey> apart, final String note) {
            this.apart = apart;
            this.note = note;
        }

        /** @return the objects that aren't the same as the others: some, but not all */
        public Set<InstanceKey> getApart() {
            return apart;
        }

        /** @return any text of the user, null if none */
        public String getNote() {
            return note;
        }
    }



    private final List<Member> members;
    private final List<JCheckBox> boxes = new ArrayList<>();
    private final NoteArea noteArea = new NoteArea(3, 40);



    public SeparatePanel(final Schema schema, final Entity entity) {
        super(new BorderLayout(0, 8));
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        members = entity.getMembers();
        final JPanel pHeader = new JPanel(new BorderLayout(8, 0));
        pHeader.add(new JLabel("Not the same as the others:"), BorderLayout.CENTER);
        pHeader.add(Help.button(Help.Topic.DECISIONS), BorderLayout.EAST);
        Help.install(this, Help.Topic.DECISIONS);
        add(pHeader, BorderLayout.NORTH);
        final JPanel pBoxes = new JPanel(new GridLayout(0, 1));
        for(final Member member : members) {
            final JCheckBox box = new JCheckBox(member.getEvidence() + ":  "
                    + Describer.summary(schema, member.getInstance()));
            boxes.add(box);
            pBoxes.add(box);
        }
        final JScrollPane scroll = new JScrollPane(pBoxes);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        final Dimension size = scroll.getPreferredSize(); //a village may be stated by hundreds
        scroll.setPreferredSize(new Dimension(Math.min(size.width + 20, 900), Math.min(size.height, 400)));
        add(scroll, BorderLayout.CENTER);
        final JPanel pNote = new JPanel(new BorderLayout(8, 8));
        final Set<String> notes = new LinkedHashSet<>();
        for(final Link link : entity.getLinks()) {
            if(link.getReason() == Link.Reason.DECISION) {
                notes.add(link.getNote());
            }
        }
        if(!notes.isEmpty()) {
            pNote.add(new JLabel(MergePanel.takenBackHtml("You decided before that some of them are the same, "
                    + "this is taken back for those you separate", notes)), BorderLayout.NORTH);
        }
        pNote.add(new JLabel("Note"), BorderLayout.WEST);
        pNote.add(noteArea, BorderLayout.CENTER);
        add(pNote, BorderLayout.SOUTH);
    }



    @Override
    public void setEditable(final boolean editable) {
        for(final JCheckBox box : boxes) {
            box.setEnabled(editable);
        }
        noteArea.setEditable(editable);
    }

    @Override
    public boolean isDirty() {
        for(final JCheckBox box : boxes) {
            if(box.isSelected()) {
                return true;
            }
        }
        return noteArea.isDirty();
    }

    @Override
    public Separation get() throws InvalidInputException {
        final Set<InstanceKey> keys = new LinkedHashSet<>();
        for(int i=0; i<members.size(); ++i) {
            if(boxes.get(i).isSelected()) {
                keys.add(members.get(i).getKey());
            }
        }
        if(keys.isEmpty() || keys.size()==members.size()) {
            throw new InvalidInputException(
                    "Tick some objects, but not all of them.", boxes.get(0), null);
        }
        return new Separation(keys, noteArea.get());
    }

    @Override
    public void set(final Separation separation) {
        final Set<InstanceKey> selected = separation!=null ? separation.getApart()
                : Collections.<InstanceKey>emptySet();
        noteArea.set(separation!=null ? separation.getNote() : null);
        for(int i=0; i<members.size(); ++i) {
            boxes.get(i).setSelected(selected.contains(members.get(i).getKey()));
        }
    }



    public static Confirmed<Separation>
        showDialog(final Component parent, final Schema schema, final Entity entity) {
        return EditorDialog.showEditDialog(parent, "Separate " + entity,
                new SeparatePanel(schema, entity));
    }
}
