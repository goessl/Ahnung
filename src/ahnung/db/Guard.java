package ahnung.db;

import java.io.File;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.channels.FileChannel;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.StandardOpenOption;
import java.util.logging.Level;
import java.util.logging.Logger;



/**
 * Held while a database is opened, and while it's closed after editing it.
 * Whoever opens it, HSQLDB cleans up what a crash left there, even if it's
 * only to look at it: meanwhile somebody else closing it would lose what they
 * are just writing.
 * <p>
 * It's a lock on a file of its own, which stays: who deletes it might take it
 * from somebody already waiting for it.
 */
final class Guard implements AutoCloseable {

    /** in ms, longer than HSQLDB waits for a database open elsewhere */
    private static final long PATIENCE = 15_000;

    /** null if there is nothing to hold */
    private final FileChannel channel;
    private final boolean held;



    private Guard(final FileChannel channel, final boolean held) {
        this.channel = channel;
        this.held = held;
    }

    static File fileOf(final DatabaseFiles files) {
        return new File(files.getPath() + ".guard");
    }

    /**
     * Waits until nobody else holds it; those only looking at the database
     * don't wait for each other.
     * <p>
     * It's also held if there can't be one: in a write-protected folder nothing
     * can be cleaned up, and without its file nobody has edited the database.
     *
     * @param editing whether files of the database are written
     */
    static Guard take(final DatabaseFiles files, final boolean editing) throws InterruptedIOException {
        final FileChannel channel;
        try {
            if(editing && files.exist()) {
                fileOf(files).createNewFile(); //if there is none yet
            }
            channel = FileChannel.open(fileOf(files).toPath(),
                    editing ? StandardOpenOption.WRITE : StandardOpenOption.READ);
        } catch(final IOException ex) {
            return new Guard(null, true);
        }
        final long end = System.currentTimeMillis() + PATIENCE;
        while(!lock(channel, !editing)) {
            if(System.currentTimeMillis() > end) {
                return new Guard(channel, false);
            }
            try {
                Thread.sleep(10);
            } catch(final InterruptedException ex) {
                new Guard(channel, false).close();
                Thread.currentThread().interrupt();
                throw new InterruptedIOException();
            }
        }
        return new Guard(channel, true);
    }

    /** @return whether nobody else holds it */
    private static boolean lock(final FileChannel channel, final boolean shared) {
        try {
            return channel.tryLock(0, Long.MAX_VALUE, shared) != null;
        } catch(final OverlappingFileLockException ex) {
            return false; //somebody else in this program
        } catch(final IOException ex) { //some network drives can't
            Logger.getLogger(Guard.class.getName()).log(Level.INFO, null, ex);
            return true;
        }
    }



    /** @return whether it's held, else somebody else still does after a long time */
    boolean isHeld() {
        return held;
    }

    @Override
    public void close() {
        if(channel != null) {
            try {
                channel.close(); //with its lock
            } catch(final IOException ex) {
                Logger.getLogger(Guard.class.getName()).log(Level.INFO, null, ex);
            }
        }
    }
}
