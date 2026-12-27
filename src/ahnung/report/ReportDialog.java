package ahnung.report;

import ahnung.NewFolderChooser;
import ahnung.Project;
import ahnung.db.Stored;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Desktop;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.Window;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;



/** Lets the user export a {@link Report}. */
public final class ReportDialog {

    private static final String TITLE = "Export report";

    /** Chooses the name of the report and where its folder is created. */
    static class Chooser extends NewFolderChooser {
        Chooser(final String database) {
            super(TITLE, "Enter a <b>name</b> for the report. A folder of this name is created here."
                    + "<br>It has all documents, names and notes in readable form: "
                    + "<b>everybody who gets it can read them</b>.");
            setApproveButtonText("Export");
            setSelectedFile(proposed(getCurrentDirectory(), database + " report " + LocalDate.now()));
        }

        /** @return the folder of this name, or with a number if it exists */
        static File proposed(final File parent, final String name) {
            File folder = new File(parent, name);
            for(int i=2; folder.exists(); ++i) {
                folder = new File(parent, name + " (" + i + ")");
            }
            return folder;
        }

        @Override
        protected String getTaken(final File folder) {
            return !new File(folder, Report.PAGE).exists() ? null
                    : "There is already a report “" + folder.getName() + "”.\nEnter another name.";
        }
    }

    /** Shows the progress until the report is written, or what was written is deleted again. */
    private static final class ProgressDialog extends JDialog {

        private final JProgressBar progress = new JProgressBar();
        private final JButton btCancel = new JButton("Cancel");
        private volatile boolean cancelled = false;

        ProgressDialog(final Component parent, final Path folder) {
            super(parent instanceof Window ? (Window)parent : SwingUtilities.getWindowAncestor(parent),
                  TITLE, Dialog.ModalityType.APPLICATION_MODAL);
            progress.setStringPainted(true);
            progress.setString("");
            progress.setPreferredSize(new Dimension(360, progress.getPreferredSize().height));
            btCancel.addActionListener(e -> cancel());
            final JPanel pButtons = new JPanel();
            pButtons.add(btCancel);
            final JPanel pMain = new JPanel(new BorderLayout(8, 8));
            pMain.setBorder(BorderFactory.createEmptyBorder(12, 12, 4, 12));
            pMain.add(new JLabel("Writing " + folder.getFileName() + " …"), BorderLayout.NORTH);
            pMain.add(progress, BorderLayout.CENTER);
            pMain.add(pButtons, BorderLayout.SOUTH);
            setContentPane(pMain);
            setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
            addWindowListener(new WindowAdapter() {
                @Override
                public void windowClosing(final WindowEvent e) {
                    cancel();
                }
            });
            pack();
            setLocationRelativeTo(parent);
        }

        private void cancel() {
            cancelled = true;
            btCancel.setEnabled(false);
            progress.setString("Cancelling …");
        }

        void show(final int done, final int all) {
            progress.setMaximum(Math.max(all, 1));
            progress.setValue(done);
            if(!cancelled) {
                progress.setString(done + " of " + all + " evidence");
            }
        }
    }



    private ReportDialog() { }

    /** Asks where, writes it and offers to open it. */
    public static void showDialog(final Component parent, final Project project) {
        final NewFolderChooser chooser = new Chooser(project.getDatabase().getName());
        if(chooser.showDialog(parent, "Export") != JFileChooser.APPROVE_OPTION) {
            return;
        }
        final Path folder = chooser.getSelectedFile().toPath();
        final Map<Stored, Integer> stored;
        try {
            stored = project.getDatabase().count();
        } catch(final SQLException ex) {
            showError(parent, ex);
            return;
        }
        final List<Stored> missing = write(parent, new Report(project.getDatabase().getName(), project.getSchema(),
                project.getEvidence(), project.getDecisions()), folder, stored);
        if(missing != null) {
            showFinished(parent, folder, missing);
        }
    }

    /**
     * Writes in the background while a dialog lets the user cancel.
     *
     * @return the kinds of which some are missing, null if cancelled or failed: the user was told why
     */
    private static List<Stored> write(final Component parent, final Report report, final Path folder,
                                      final Map<Stored, Integer> stored) {
        final ProgressDialog dialog = new ProgressDialog(parent, folder);
        final SwingWorker<List<Stored>, Integer> worker = new SwingWorker<List<Stored>, Integer>() {
            @Override
            protected List<Stored> doInBackground() throws IOException {
                //not cancelled by interrupting: that would close files of the database
                return report.write(folder, stored, (done, all) -> {
                    if(dialog.cancelled) {
                        throw new CancellationException();
                    }
                    publish(done, all);
                });
            }

            @Override
            protected void process(final List<Integer> chunks) {
                dialog.show(chunks.get(chunks.size() - 2), chunks.get(chunks.size() - 1));
            }

            @Override
            protected void done() {
                dialog.dispose();
            }
        };
        worker.execute();
        dialog.setVisible(true); //until it's done
        try {
            return worker.get();
        } catch(final ExecutionException ex) {
            if(!(ex.getCause() instanceof CancellationException)) {
                showError(parent, ex.getCause());
            }
        } catch(final InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
        return null;
    }

    private static void showFinished(final Component parent, final Path folder, final List<Stored> missing) {
        final StringBuilder message = new StringBuilder("The report is in the folder\n").append(folder)
                .append("\n\nOpen ").append(Report.PAGE).append(" in it to read, search or print it.");
        if(!missing.isEmpty()) {
            message.append("\n\nIt isn't complete! See its last part about:");
            missing.forEach(kind -> message.append("\n• ").append(kind));
        }
        final boolean opens = Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN);
        final Object[] options = opens ? new Object[]{"Open report", "Open folder", "Close"} : new Object[]{"Close"};
        final int chosen = JOptionPane.showOptionDialog(parent, message.toString(), TITLE, JOptionPane.DEFAULT_OPTION,
                missing.isEmpty() ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.WARNING_MESSAGE,
                null, options, options[0]);
        if(opens && (chosen==0 || chosen==1)) {
            try {
                Desktop.getDesktop().open((chosen==0 ? folder.resolve(Report.PAGE) : folder).toFile());
            } catch(final IOException | IllegalArgumentException ex) {
                showError(parent, ex);
            }
        }
    }

    private static void showError(final Component parent, final Throwable ex) {
        Logger.getLogger(ReportDialog.class.getName()).log(Level.SEVERE, null, ex);
        JOptionPane.showMessageDialog(parent, ex.toString(), TITLE + " failed", JOptionPane.ERROR_MESSAGE);
    }
}
