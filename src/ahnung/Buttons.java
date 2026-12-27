package ahnung;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;



/**
 * Small buttons with a sign, and the row of them below a list. It's the same
 * for all lists: ＋ adds, ✎ edits and － removes, after a gap ˄ and ˅ move what
 * is selected.
 */
public final class Buttons {
    private Buttons() { }



    /** @return a button not much larger than its text */
    public static JButton small(final String text, final String toolTip) {
        return small(new JButton(text), toolTip);
    }

    /** Makes the button not much larger than its text. */
    public static JButton small(final JButton button, final String toolTip) {
        button.setMargin(new Insets(1, 6, 1, 6));
        button.setToolTipText(toolTip);
        return button;
    }

    /**
     * @param changing those to add, edit and remove
     * @param moving those to move up and down, maybe none
     * @return the buttons side by side at the left, all of one size
     */
    public static JComponent row(final List<JButton> changing, final List<JButton> moving) {
        final JPanel pButtons = new JPanel(new GridLayout(1, 0, 2, 0));
        changing.forEach(pButtons::add);
        if(!moving.isEmpty()) {
            pButtons.add(new JLabel());
            moving.forEach(pButtons::add);
        }
        final JPanel pRow = new JPanel(new BorderLayout());
        pRow.add(pButtons, BorderLayout.WEST);
        return pRow;
    }
}
