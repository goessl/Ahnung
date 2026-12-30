package ahnung;

import java.awt.Component;
import java.util.List;
import java.util.function.Function;
import javax.swing.JComponent;
import javax.swing.JOptionPane;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;



/**
 * Questions to the user, most of them before something that can't be taken
 * back. Their buttons say what they do; Enter, Escape and closing the window
 * choose the harmless one.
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



    /**
     * Asks for a name until there is no problem with it.
     *
     * @param message what to enter, e.g. "Name:"
     * @param problem tells the user what's wrong with a name, gives null if nothing is
     * @return the name without spaces around it, null if cancelled
     */
    public static String askName(final Component parent, final String title, final String message,
                                 final Function<String, String> problem) {
        String name = "";
        while(true) {
            final Object answer = JOptionPane.showInputDialog(parent, message, title,
                    JOptionPane.QUESTION_MESSAGE, null, null, name);
            if(answer == null) {
                return null;
            }
            name = answer.toString().trim();
            final String wrong = problem.apply(name);
            if(wrong == null) {
                return name;
            }
            JOptionPane.showMessageDialog(parent, wrong, title, JOptionPane.WARNING_MESSAGE);
        }
    }



    /** @return a message with one line for each: any number of them fits on the screen */
    public static JComponent list(final String intro, final List<String> lines) {
        final StringBuilder text = new StringBuilder(intro).append("\n\n");
        for(final String line : lines) {
            text.append("• ").append(line).append('\n');
        }
        final JTextArea area = new JTextArea(text.toString(), Math.min(16, lines.size() + 3), 70);
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setCaretPosition(0);
        return new JScrollPane(area);
    }
}
