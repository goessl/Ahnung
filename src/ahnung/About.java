package ahnung;

import java.awt.Component;
import java.awt.Cursor;
import java.awt.Desktop;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.io.IOException;
import java.net.URI;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;



/** The program's version, author and page, for the Help menu and the reports. */
public final class About {

    public static final String VERSION = "0.9.1";
    /** Name and version. */
    public static final String TITLE = "Ahnung v" + VERSION;
    public static final String AUTHOR = "Sebastian Gössl";
    /** The page's address as shown. */
    public static final String PAGE = "github.com/goessl/Ahnung";
    public static final String LINK = "https://" + PAGE;



    private About() {}



    /** Shows version, author and page. */
    public static void show(final Component parent) {
        JOptionPane.showMessageDialog(parent, createPanel(), "About Ahnung",
                JOptionPane.PLAIN_MESSAGE, AppIcon.icon(72));
    }

    static JComponent createPanel() {
        final JLabel lTitle = new JLabel(TITLE);
        lTitle.setFont(lTitle.getFont().deriveFont(Font.BOLD, lTitle.getFont().getSize2D() * 1.6f));
        final JButton btPage = new JButton("<html><a href=\"\">" + PAGE + "</a></html>");
        btPage.setToolTipText("Open " + LINK + " in the browser");
        btPage.setBorder(BorderFactory.createEmptyBorder());
        btPage.setContentAreaFilled(false);
        btPage.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btPage.addActionListener(e -> openPage(btPage));

        final JPanel panel = new JPanel(new GridBagLayout());
        final GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.anchor = GridBagConstraints.LINE_START;
        c.insets = new Insets(0, 6, 8, 6);
        panel.add(lTitle, c);
        panel.add(new JLabel("Knowledge deduced from evidence"), c);
        panel.add(new JLabel("By " + AUTHOR), c);
        panel.add(btPage, c);
        panel.add(new JLabel("Free and open source under the MIT License"), c);
        return panel;
    }

    /** Without a browser to open it with the address is shown to be copied. */
    private static void openPage(final Component parent) {
        try {
            if(Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI.create(LINK));
                return;
            }
        } catch(final IOException ex) {
            Logger.getLogger(About.class.getName()).log(Level.WARNING, null, ex);
        }
        final JTextField tfLink = new JTextField(LINK);
        tfLink.setEditable(false);
        JOptionPane.showMessageDialog(parent, new Object[]{"No browser could be opened. The address is:", tfLink},
                "About Ahnung", JOptionPane.INFORMATION_MESSAGE);
    }
}
