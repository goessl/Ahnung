package ahnung.graph;

import ahnung.EditorDialog;
import ahnung.Help;
import ahnung.evidence.NoteArea;
import betterswing.editor.Confirmed;
import betterswing.editor.EditorComponent;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;

import static ahnung.evidence.Describer.noteHtml;



/**
 * Shows the entities to merge, to write a note on it.
 */
public class MergePanel extends JPanel implements EditorComponent<String> {

    private final NoteArea noteArea = new NoteArea(3, 40);



    /** @param overruled decisions that some of them differ, taken back by merging */
    public MergePanel(final List<Entity> entities, final Collection<Decision> overruled) {
        super(new BorderLayout(0, 8));
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        final JPanel pHeader = new JPanel(new BorderLayout(8, 0));
        pHeader.add(new JLabel("They are the same and become one:"), BorderLayout.CENTER);
        final JButton btHelp = Help.button(Help.Topic.DECISIONS);
        btHelp.setFocusable(false); //so the note can be written at once
        pHeader.add(btHelp, BorderLayout.EAST);
        Help.install(this, Help.Topic.DECISIONS);
        add(pHeader, BorderLayout.NORTH);

        final JList<Entity> lEntities = new JList<>(entities.toArray(new Entity[0]));
        lEntities.setVisibleRowCount(Math.min(Math.max(entities.size(), 2), 12));
        lEntities.setFocusable(false);
        final JScrollPane scroll = new JScrollPane(lEntities);
        final Dimension size = scroll.getPreferredSize();
        scroll.setPreferredSize(new Dimension(Math.min(size.width + 20, 700), size.height));
        add(scroll, BorderLayout.CENTER);

        final JPanel pSouth = new JPanel(new BorderLayout(0, 8));
        if(!overruled.isEmpty()) {
            final Set<String> notes = new LinkedHashSet<>();
            overruled.forEach(decision -> notes.add(decision.getNote()));
            pSouth.add(new JLabel(takenBackHtml("You decided before that some of them differ, "
                    + "this is taken back", notes)), BorderLayout.NORTH);
        }
        pSouth.add(new JLabel("Note"), BorderLayout.WEST);
        pSouth.add(noteArea, BorderLayout.CENTER);
        ((BorderLayout)pSouth.getLayout()).setHgap(8);
        add(pSouth, BorderLayout.SOUTH);
    }

    /** @param notes on the decisions taken back, null if one has none: they are lost */
    static String takenBackHtml(final String sentence, final Set<String> notes) {
        notes.remove(null);
        final StringBuilder html = new StringBuilder("<html>").append(sentence).append(notes.isEmpty() ? "." : ":");
        for(final String note : notes) {
            html.append("<br>• ").append(noteHtml(note));
        }
        return html.append("</html>").toString();
    }



    @Override
    public void setEditable(final boolean editable) {
        noteArea.setEditable(editable);
    }

    @Override
    public boolean isDirty() {
        return noteArea.isDirty();
    }

    /** @return the note, null if nothing is written */
    @Override
    public String get() {
        return noteArea.get();
    }

    @Override
    public void set(final String note) {
        noteArea.set(note);
    }



    /** @return the note, nullable, if they are to be merged */
    public static Confirmed<String> showDialog(final Component parent, final List<Entity> entities,
                                               final Collection<Decision> overruled) {
        return EditorDialog.showEditDialog(parent, "Merge", new MergePanel(entities, overruled));
    }
}
