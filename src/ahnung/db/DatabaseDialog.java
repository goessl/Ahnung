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
 * Asks at startup which database to work on: an existing one, to edit it or
 * only to look at it, or a new one. It's then chosen in a file chooser that says
 * what to do, as for another database later.
 */
public final class DatabaseDialog extends JDialog {

    /** What to do with a database. */
    public enum Mode {
        CREATE, EDIT,
        /** only look at it: nothing can be changed */
        VIEW
    }

    /** Opens or creates the chosen database. */
    @FunctionalInterface
    public interface Opener {
        /**
         * @param parent for messages
         * @param files of the database
         * @param mode what it's opened for
         * @return whether it's open now, else the user was told why
         */
        boolean open(Component parent, DatabaseFiles files, Mode mode);
    }

    /** Chooses any file of a database, or its folder. */
    static class OpenChooser extends HintChooser {
        OpenChooser(final String title) {
            super(title, "A database is a <b>folder</b> with several files."
                    + "<br>Open the folder of yours and select the file in it.");
            setFileSelectionMode(FILES_AND_DIRECTORIES);
            setFileFilter(new FileFilter() { //of each database only one of its files
                @Override
                public boolean accept(final File file) {
                    return file.isDirectory() ? !file.getName().endsWith(NewFolderChooser.TEMPORARY)
                            : file.getName().endsWith(DatabaseFiles.ENDING);
                }

                @Override
                public String getDescription() {
                    return "Ahnung database";
                }
            });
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



    private boolean opened = false;



    private DatabaseDialog(final Opener opener) {
        super((Window)null, "Ahnung", ModalityType.APPLICATION_MODAL); //without owner it's in the task bar
        setIconImages(AppIcon.images());

        final JButton btOpen = button("Open existing…", "Continue with a database you made before");
        btOpen.addActionListener(e -> close(open(this, opener)));
        final JButton btView = button("Look at existing…", "Explore a database without changing anything");
        btView.addActionListener(e -> close(view(this, opener)));
        final JButton btCreate = button("Create new…", "Start with an empty database");
        btCreate.addActionListener(e -> close(create(this, opener)));
        final JPanel pButtons = new JPanel(new GridLayout(0, 1, 0, 8));
        pButtons.add(btOpen);
        pButtons.add(btView);
        pButtons.add(btCreate);
        final JButton btSettings = button("Settings…", "Set up optional handwriting recognition");
        btSettings.addActionListener(e -> ApiSettings.show(this));
        pButtons.add(btSettings);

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
                                final Mode mode) {
        parent.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        try {
            return opener.open(parent, files, mode);
        } finally {
            parent.setCursor(null);
        }
    }

    private static boolean open(final Component parent, final Opener opener, final String title, final Mode mode) {
        final JFileChooser chooser = new OpenChooser(title);
        return chooser.showOpenDialog(parent) == JFileChooser.APPROVE_OPTION
               && open(parent, opener, DatabaseFiles.find(chooser.getSelectedFile()), mode);
    }

    /**
     * Lets the user choose an existing database, and opens it to edit it.
     *
     * @return whether it was opened, else cancelled or the user was told why
     */
    public static boolean open(final Component parent, final Opener opener) {
        return open(parent, opener, "Open database", Mode.EDIT);
    }

    /**
     * Lets the user choose an existing database, and opens it only to look at it.
     *
     * @return whether it was opened, else cancelled or the user was told why
     */
    public static boolean view(final Component parent, final Opener opener) {
        return open(parent, opener, "Look at database", Mode.VIEW);
    }

    /**
     * Lets the user choose name and place of a new database, and creates it.
     *
     * @return whether it was created, else cancelled or the user was told why
     */
    public static boolean create(final Component parent, final Opener opener) {
        final JFileChooser chooser = new CreateChooser();
        return chooser.showDialog(parent, "Create") == JFileChooser.APPROVE_OPTION
               && open(parent, opener, DatabaseFiles.inNewFolder(chooser.getSelectedFile()), Mode.CREATE);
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
