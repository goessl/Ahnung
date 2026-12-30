package ahnung;

import betterswing.editor.Confirmed;
import betterswing.editor.EditorComponent;
import betterswing.editor.InvalidInputException;
import java.awt.Component;
import java.awt.Dimension;
import javax.swing.JComponent;



/**
 * An {@link EditorDialog} that can be maximised, for big editors.
 *
 * @param <T> what is edited
 */
public final class EditorFrame<T> extends ModalFrame {

    private final EditorComponent<T> component;
    private Confirmed<T> value = new Confirmed<>();



    private <P extends JComponent & EditorComponent<T>> EditorFrame(
            final Component parent, final String title, final P component, final boolean editable) {
        super(parent, title);
        this.component = component;
        EditorButtons.fill(this, title, component, editable, this::onOk);
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        pack();
        setMinimumSize(new Dimension(Math.min(640, getWidth()), Math.min(480, getHeight())));
        setLocationRelativeTo(parent);
    }

    /** @return each editor has its own kind */
    @Override
    protected Object getKind() {
        return component.getClass();
    }

    private void onOk() throws InvalidInputException {
        value = new Confirmed<>(component.get());
    }



    /** @return what was entered in the component, empty if cancelled */
    public static <T, P extends JComponent & EditorComponent<T>> Confirmed<T>
        showEditFrame(final Component parent, final String title, final P component) {
        final EditorFrame<T> frame = new EditorFrame<>(parent, title, component, true);
        frame.showModal();
        return frame.value;
    }

    /** Shows what is in the component, it can't be changed. */
    public static <T, P extends JComponent & EditorComponent<T>> void
        showViewFrame(final Component parent, final String title, final P component) {
        new EditorFrame<>(parent, title, component, false).showModal();
    }
}
