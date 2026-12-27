package ahnung;

import java.awt.Component;
import javax.swing.JOptionPane;



/**
 * Questions before something that can't be taken back. The buttons say what
 * they do; Enter, Escape and closing the window choose the harmless one.
 */
public final class Question {
    private Question() { }



    /**
     * @param message what would happen
     * @param action the button to do it, e.g. "Remove"
     * @return whether to do it
     */
    public static boolean confirm(final Component parent, final String title, final Object message,
                                  final String action) {
        return ask(parent, title, message, action, "Cancel");
    }

    /** @return whether to lose what was changed in the window */
    public static boolean confirmDiscard(final Component parent, final String title) {
        return ask(parent, title, "Discard the changes?", "Discard", "Keep editing");
    }

    /** @return whether to replace the file of this name */
    public static boolean confirmReplace(final Component parent, final String title, final String fileName) {
        return confirm(parent, title, "“" + fileName + "” already exists.", "Replace");
    }

    private static boolean ask(final Component parent, final String title, final Object message,
                               final String action, final String harmless) {
        return JOptionPane.showOptionDialog(parent, message, title, JOptionPane.DEFAULT_OPTION,
                JOptionPane.WARNING_MESSAGE, null, new Object[]{action, harmless}, harmless) == 0;
    }
}
