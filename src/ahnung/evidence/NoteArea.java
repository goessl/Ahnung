package ahnung.evidence;

import betterswing.editor.EditorComponent;
import betterswing.text.NullableTextArea;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.KeyboardFocusManager;
import java.util.Objects;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.event.DocumentListener;



/** Edits a note: any text on several lines, null if there is none. */
public class NoteArea extends JPanel implements EditorComponent<String> {

    private final NullableTextArea area;
    private String initial = null;



    public NoteArea(final int rows, final int columns) {
        super(new BorderLayout());
        area = new NullableTextArea(rows, columns);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setToolTipText("Any text. It's never compared, so it neither merges nor contradicts anything");
        //tab goes to the next field, as in the other ones
        area.setFocusTraversalKeys(KeyboardFocusManager.FORWARD_TRAVERSAL_KEYS, null);
        area.setFocusTraversalKeys(KeyboardFocusManager.BACKWARD_TRAVERSAL_KEYS, null);
        add(new JScrollPane(area), BorderLayout.CENTER);
    }



    /** It can get narrow, but not lower. */
    @Override
    public Dimension getMinimumSize() {
        return new Dimension(super.getMinimumSize().width, getPreferredSize().height);
    }

    void addDocumentListener(final DocumentListener listener) {
        area.getDocument().addDocumentListener(listener);
    }

    @Override
    public void setEditable(final boolean editable) {
        area.setEditable(editable);
    }

    @Override
    public boolean isDirty() {
        return !Objects.equals(get(), initial);
    }

    /** @return the note, null if nothing is written */
    @Override
    public String get() {
        final String note = area.get();
        return note==null || note.isEmpty() ? null : note;
    }

    /** @param note nullable */
    @Override
    public void set(final String note) {
        initial = note;
        area.set(note);
        area.setCaretPosition(0);
    }

    @Override
    public boolean requestFocusInWindow() {
        return area.requestFocusInWindow();
    }
}
