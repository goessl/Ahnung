package ahnung;

import java.awt.Component;
import java.awt.Container;
import java.awt.HeadlessException;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import javax.swing.JDialog;
import javax.swing.JTextField;
import javax.swing.filechooser.FileFilter;



/** Chooses the name of a new folder and where it's created. It doesn't create it. */
public class NewFolderChooser extends HintChooser {

    /** Ends the names of HSQLDB's own folders beside a database that is open. */
    public static final String TEMPORARY = ".tmp";



    /** @param hint HTML */
    public NewFolderChooser(final String title, final String hint) {
        super(title, hint);
        setFileFilter(new FileFilter() {
            @Override
            public boolean accept(final File file) {
                return file.isDirectory() && !file.getName().endsWith(TEMPORARY);
            }

            @Override
            public String getDescription() {
                return "Folders";
            }
        });
    }

    /** The name can be typed at once. */
    @Override
    protected JDialog createDialog(final Component parent) throws HeadlessException {
        final JDialog dialog = super.createDialog(parent);
        dialog.addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(final WindowEvent e) {
                final JTextField tfName = textField(NewFolderChooser.this);
                if(tfName != null) {
                    tfName.requestFocusInWindow();
                }
            }
        });
        return dialog;
    }

    private static JTextField textField(final Container container) {
        for(final Component component : container.getComponents()) {
            final JTextField found = component instanceof JTextField ? (JTextField)component
                    : component instanceof Container ? textField((Container)component) : null;
            if(found != null) {
                return found;
            }
        }
        return null;
    }

    /**
     * Called by the constructor too.
     *
     * @return why the folder isn't opened: inside it wouldn't be clear that
     *         its name is taken; null if it is opened
     */
    protected String getTaken(final File folder) {
        return null;
    }

    @Override
    public void setCurrentDirectory(final File folder) {
        final String taken = folder!=null ? getTaken(folder) : null;
        if(taken != null) {
            refuse(taken);
        } else {
            super.setCurrentDirectory(folder);
        }
    }

    @Override
    public void approveSelection() {
        final File selected = getSelectedFile();
        if(selected.exists()) {
            refuse("There is already a file “" + selected.getName() + "”.\nEnter another name.");
        } else {
            super.approveSelection();
        }
    }
}
