package ahnung.db;

import ahnung.AppIcon;
import ahnung.Help;
import ahnung.HintChooser;
import ahnung.NewFolderChooser;
import ahnung.transcription.ApiSettings;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.GridLayout;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.io.File;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.filechooser.FileFilter;



/**
 * Asks at startup which database to work on: an existing or a new one. It's
 * then chosen in a file chooser that says what to do, as for another database
 * later.
 */
public final class DatabaseDialog extends JDialog {

    /** Opens or creates the chosen database. */
    @FunctionalInterface
    public interface Opener {
        /**
         * @param parent for messages
         * @param files of the database
         * @param create whether it's a new one
         * @return whether it's open now, else the user was told why
         */
        boolean open(Component parent, DatabaseFiles files, boolean create);
    }

    /** Chooses any file of a database, or its folder. */
    static class OpenChooser extends HintChooser {
        OpenChooser() {
            super("Open database", "A database is a <b>folder</b> with several files."
                    + "<br>Open the folder of yours and select the file in it.");
            setFileSelectionMode(FILES_AND_DIRECTORIES);
            setFileFilter(new Filter("Ahnung database", true));
        }

        @Override
        public void approveSelection() {
            final File selected = getSelectedFile();
            if(DatabaseFiles.find(selected) != null) {
                super.approveSelection();
            } else if(selected.isDirectory()) {
                setCurrentDirectory(selected);
            } else {
                refuse("“" + selected.getName() + "” isn't a database.");
            }
        }
    }

    /** Chooses the name of a new database and where its folder is created. */
    static class CreateChooser extends NewFolderChooser {
        CreateChooser() {
            super("Create database", "Enter a <b>name</b> for the new database, e.g. Huber family."
                    + "<br>A folder of this name is created here, with the files of the database in it.");
            setFileFilter(new Filter("Folders", false));
        }

        @Override
        protected String getTaken(final File folder) {
            return !DatabaseFiles.inNewFolder(folder).exist() ? null
                    : "There is already a database “" + folder.getName() + "”.\n"
                    + "Enter another name, or cancel and open the existing one.";
        }

        @Override
        public void approveSelection() {
            final File selected = getSelectedFile();
            if(!selected.exists() && DatabaseFiles.inNewFolder(selected).isUnusable()) {
                refuse("The name and the folders it's in can't contain “;” or “${”.");
            } else {
                super.approveSelection();
            }
        }
    }

    /** Shows folders, and of each database only one of its files. */
    private static final class Filter extends FileFilter {
        private final String description;
        private final boolean databases;

        Filter(final String description, final boolean databases) {
            this.description = description;
            this.databases = databases;
        }

        @Override
        public boolean accept(final File file) {
            return file.isDirectory() ? !file.getName().endsWith(".tmp") //HSQLDB's, while a database is open
                    : databases && file.getName().endsWith(DatabaseFiles.ENDING);
        }

        @Override
        public String getDescription() {
            return description;
        }
    }



    private boolean opened = false;



    private DatabaseDialog(final Opener opener) {
        super((Window)null, "Ahnung", ModalityType.APPLICATION_MODAL); //without owner it's in the task bar
        setIconImages(AppIcon.images());

        final JButton btOpen = button("Open existing…", "Continue with a database you made before");
        btOpen.addActionListener(e -> close(open(this, opener)));
        final JButton btCreate = button("Create new…", "Start with an empty database");
        btCreate.addActionListener(e -> close(create(this, opener)));
        final JPanel pButtons = new JPanel(new GridLayout(0, 1, 0, 8));
        pButtons.add(btOpen);
        pButtons.add(btCreate);
        final JButton settings = new JButton("Settings…");
        settings.addActionListener(e -> ApiSettings.show(this));
        pButtons.add(settings);

        final JPanel pMain = new JPanel(new BorderLayout(0, 12));
        pMain.setBorder(BorderFactory.createEmptyBorder(14, 16, 16, 16));
        final JPanel pTop = new JPanel(new BorderLayout(12, 0));
        pTop.add(new JLabel("Which database do you want to work on?"), BorderLayout.CENTER);
        pTop.add(Help.button(Help.Topic.CONTENTS), BorderLayout.EAST);
        pMain.add(pTop, BorderLayout.NORTH);
        pMain.add(pButtons, BorderLayout.CENTER);
        setContentPane(pMain);

        Help.install(getRootPane(), Help.Topic.CONTENTS);
        getRootPane().registerKeyboardAction(e -> dispose(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        getRootPane().setDefaultButton(btOpen);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        pack();
        setResizable(false);
        setLocationRelativeTo(null);
        btOpen.requestFocusInWindow();
    }

    private static JButton button(final String title, final String description) {
        final JButton button = new JButton("<html><b>" + title + "</b><br>" + description + "</html>");
        button.setHorizontalAlignment(JButton.LEFT);
        button.setBorder(BorderFactory.createCompoundBorder(button.getBorder(),
                BorderFactory.createEmptyBorder(8, 10, 8, 40)));
        return button;
    }



    /** Stays if none was opened, to choose another one. */
    private void close(final boolean opened) {
        this.opened = opened;
        if(opened) {
            dispose();
        }
    }

    private static boolean open(final Component parent, final Opener opener, final DatabaseFiles files,
                                final boolean create) {
        parent.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        try {
            return opener.open(parent, files, create);
        } finally {
            parent.setCursor(null);
        }
    }

    /**
     * Lets the user choose an existing database, and opens it.
     *
     * @return whether it was opened, else cancelled or the user was told why
     */
    public static boolean open(final Component parent, final Opener opener) {
        final JFileChooser chooser = new OpenChooser();
        return chooser.showOpenDialog(parent) == JFileChooser.APPROVE_OPTION
               && open(parent, opener, DatabaseFiles.find(chooser.getSelectedFile()), false);
    }

    /**
     * Lets the user choose name and place of a new database, and creates it.
     *
     * @return whether it was created, else cancelled or the user was told why
     */
    public static boolean create(final Component parent, final Opener opener) {
        final JFileChooser chooser = new CreateChooser();
        return chooser.showDialog(parent, "Create") == JFileChooser.APPROVE_OPTION
               && open(parent, opener, DatabaseFiles.inNewFolder(chooser.getSelectedFile()), true);
    }



    /**
     * Asks until a database is open.
     *
     * @return whether one was opened, false if the dialog was closed
     */
    public static boolean show(final Opener opener) {
        final DatabaseDialog dialog = new DatabaseDialog(opener);
        dialog.setVisible(true);
        return dialog.opened;
    }
}
