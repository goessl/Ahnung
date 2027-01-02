package ahnung;

import betterswing.editor.Confirmed;
import java.awt.Component;
import java.awt.Cursor;
import java.nio.file.FileSystemException;
import java.sql.SQLException;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;



/** Changes the project for a window, and tells the user if something fails. */
public final class Storing {
    private Storing() { }

    private static final Logger LOGGER = Logger.getLogger(Storing.class.getName());

    /** What is stored with it, or fails. */
    @FunctionalInterface
    public interface Change {
        void run() throws SQLException;
    }

    /** Stores what was entered, or fails. */
    @FunctionalInterface
    public interface Storer<T> {
        void store(T entered) throws SQLException;
    }



    /**
     * Changes the project, with many images it may take a while.
     *
     * @param parent component of the window it's changed in
     * @param failed title of the message if it fails
     * @return whether it succeeded, else the user was told why
     */
    public static boolean store(final Component parent, final String failed, final Change change) {
        final Component root = SwingUtilities.getRoot(parent);
        final Component window = root!=null ? root : parent;
        window.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        try {
            change.run();
            return true;
        } catch(final SQLException ex) {
            window.setCursor(null);
            showError(parent, failed, ex);
            return false;
        } finally {
            window.setCursor(null);
        }
    }

    /**
     * Asks until it's stored or cancelled: if storing fails, what was entered
     * isn't lost.
     *
     * @param window asks the user, each time with the same component: it keeps what was entered
     * @return whether it was stored, else cancelled
     */
    public static <T> boolean storeEntered(final Component parent, final String failed,
                                           final Supplier<Confirmed<T>> window, final Storer<? super T> storer) {
        while(true) {
            final Confirmed<T> entered = window.get();
            if(entered.isEmpty()) {
                return false;
            }
            if(store(parent, failed, () -> storer.store(entered.get()))) {
                return true;
            }
        }
    }

    /** @param title what failed */
    public static void showError(final Component parent, final String title, final Throwable ex) {
        LOGGER.log(Level.INFO, title, ex);
        JOptionPane.showMessageDialog(parent, describe(ex), title, JOptionPane.ERROR_MESSAGE);
    }

    private static String describe(final Throwable ex) {
        if(ex instanceof SQLException) {
            return SqlExceptions.describe((SQLException)ex);
        }
        //the message of some is only the path of the file
        return ex.getMessage()==null || ex instanceof FileSystemException
                ? ex.getClass().getSimpleName() + ": " + ex.getMessage() : ex.getMessage();
    }
}
