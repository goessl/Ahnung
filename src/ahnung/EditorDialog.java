package ahnung;

import betterswing.editor.Confirmed;
import betterswing.editor.EditorComponent;
import betterswing.editor.InvalidInputException;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Window;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.SwingUtilities;



/**
 * A dialog with an editor, OK and Cancel. Like BetterSwing's, but it asks with
 * a {@link Question} before changes are lost.
 *
 * @param <T> what is edited
 */
public final class EditorDialog<T> extends JDialog {

    private final EditorComponent<T> component;
    private Confirmed<T> value = new Confirmed<>();



    private <P extends JComponent & EditorComponent<T>> EditorDialog(
            final Component parent, final String title, final P component) {
        super(parent==null || parent instanceof Window ? (Window)parent
                : SwingUtilities.getWindowAncestor(parent), title, ModalityType.APPLICATION_MODAL);
        this.component = component;
        component.setEditable(true);
        add(component, BorderLayout.CENTER);
        EditorButtons.add(this, title, component, this::onOk);
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        pack();
        setMinimumSize(getSize());
        setLocationRelativeTo(parent);
    }

    private void onOk() throws InvalidInputException {
        value = new Confirmed<>(component.get());
    }



    /** @return what was entered in the component, empty if cancelled */
    public static <T, P extends JComponent & EditorComponent<T>> Confirmed<T>
        showEditDialog(final Component parent, final String title, final P component) {
        final EditorDialog<T> dialog = new EditorDialog<>(parent, title, component);
        dialog.setVisible(true);
        return dialog.value;
    }

    /**
     * @param value what to edit
     * @return what was entered in the component, empty if cancelled
     */
    public static <T, P extends JComponent & EditorComponent<T>> Confirmed<T>
        showEditDialog(final Component parent, final String title, final P component, final T value) {
        component.set(value);
        return showEditDialog(parent, title, component);
    }
}
