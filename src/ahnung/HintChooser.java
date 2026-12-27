package ahnung;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.HeadlessException;
import javax.swing.BorderFactory;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;



/** A file chooser with a hint above. */
public class HintChooser extends JFileChooser {

    private final String hint;

    /** @param hint HTML */
    public HintChooser(final String title, final String hint) {
        this.hint = hint;
        setDialogTitle(title);
        setAcceptAllFileFilterUsed(false);
    }

    @Override
    protected JDialog createDialog(final Component parent) throws HeadlessException {
        final JDialog dialog = super.createDialog(parent);
        final JLabel label = new JLabel("<html>" + hint + "</html>");
        label.setBorder(BorderFactory.createEmptyBorder(10, 12, 4, 12));
        dialog.add(label, BorderLayout.NORTH);
        dialog.pack();
        dialog.setLocationRelativeTo(parent);
        return dialog;
    }

    /** Tells the user why what they chose can't be used. */
    protected void refuse(final String message) {
        JOptionPane.showMessageDialog(this, message, getDialogTitle(), JOptionPane.INFORMATION_MESSAGE);
    }
}
