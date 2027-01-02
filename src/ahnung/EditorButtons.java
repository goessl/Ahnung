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
import javax.swing.KeyStroke;
import javax.swing.RootPaneContainer;



/**
 * The content of a window with an editor, with OK and Cancel below. OK closes it if the input is valid;
 * Cancel, Escape and closing the window ask first if something was changed. If
 * nothing can be changed there is only Close.
 */
final class EditorButtons {
    private EditorButtons() { }

    /** Takes what was entered. */
    @FunctionalInterface
    interface Confirmation {
        void confirm() throws InvalidInputException;
    }



    /**
     * Adds the editor and the buttons to the window. It must do nothing on
     * close by itself.
     *
     * @param title of the window
     * @param onOk called before it's closed with OK, unless it throws
     */
    static <W extends Window & RootPaneContainer, P extends JComponent & EditorComponent<?>> void fill(
            final W window, final String title, final P component, final boolean editable, final Confirmation onOk) {
        component.setEditable(editable);
        window.getContentPane().add(component, BorderLayout.CENTER);
        if(editable) {
            addOkCancel(window, title, component, onOk);
        } else {
            add(window, window::dispose, new JButton("Close"));
        }
    }

    private static <W extends Window & RootPaneContainer> void addOkCancel(
            final W window, final String title, final EditorComponent<?> component, final Confirmation onOk) {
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
        add(window, cancel, btOk, new JButton("Cancel"));
    }

    /** @param buttons Enter presses the first one; the last one closes the window, like Escape and its own button */
    private static <W extends Window & RootPaneContainer> void add(
            final W window, final Runnable close, final JButton... buttons) {
        final JPanel pButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        for(final JButton button : buttons) {
            pButtons.add(button);
        }
        window.getContentPane().add(pButtons, BorderLayout.SOUTH);
        window.getRootPane().setDefaultButton(buttons[0]);
        buttons[buttons.length - 1].addActionListener(e -> close.run());
        window.getRootPane().registerKeyboardAction(e -> close.run(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        window.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(final WindowEvent e) {
                close.run();
            }
        });
    }
}
