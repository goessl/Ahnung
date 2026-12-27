package ahnung;

import betterswing.editor.EditorComponent;
import betterswing.editor.InvalidInputException;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRootPane;
import javax.swing.KeyStroke;
import javax.swing.RootPaneContainer;



/**
 * OK and Cancel of a window with an editor. OK closes it if the input is valid;
 * Cancel, Escape and closing the window ask first if something was changed.
 */
final class EditorButtons {
    private EditorButtons() { }

    /** Takes what was entered. */
    @FunctionalInterface
    interface Confirmation {
        void confirm() throws InvalidInputException;
    }



    /**
     * Adds them below the content of the window. It must do nothing on close
     * by itself.
     *
     * @param title of the window
     * @param onOk called before it's closed with OK, unless it throws
     */
    static <W extends Window & RootPaneContainer> void add(
            final W window, final String title, final EditorComponent<?> component, final Confirmation onOk) {
        final JRootPane root = window.getRootPane();
        final JButton btOk = new JButton("OK");
        btOk.addActionListener(e -> {
            try {
                onOk.confirm();
                window.dispose();
            } catch(final InvalidInputException ex) {
                JOptionPane.showMessageDialog(window, ex.getMessage(), "Invalid input", JOptionPane.ERROR_MESSAGE);
                ex.getComponent().requestFocusInWindow();
            }
        });
        final Runnable cancel = () -> {
            if(!component.isDirty() || Question.confirmDiscard(window, title)) {
                window.dispose();
            }
        };
        final JButton btCancel = new JButton("Cancel");
        btCancel.addActionListener(e -> cancel.run());
        final JPanel pButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        pButtons.add(btOk);
        pButtons.add(btCancel);
        window.getContentPane().add(pButtons, BorderLayout.SOUTH);
        root.setDefaultButton(btOk);

        root.registerKeyboardAction(e -> cancel.run(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        window.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(final WindowEvent e) {
                cancel.run();
            }
        });
    }
}
