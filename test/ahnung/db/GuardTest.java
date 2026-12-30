package ahnung.db;

import java.io.File;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;



public class GuardTest {

    @Rule
    public final TemporaryFolder temporary = new TemporaryFolder();

    /** @return only the file every database has */
    private DatabaseFiles database() throws Exception {
        final File folder = temporary.newFolder("Huber");
        assertTrue(new File(folder, "Huber.script").createNewFile());
        return DatabaseFiles.find(folder);
    }

    /** @return done when it's taken; it's given back at once */
    private static CompletableFuture<Boolean> taking(final DatabaseFiles files, final boolean editing) {
        return CompletableFuture.supplyAsync(() -> {
            try(final Guard guard = Guard.take(files, editing)) {
                return guard.isHeld();
            } catch(final java.io.IOException ex) {
                throw new AssertionError(ex);
            }
        });
    }

    private static void assertWaits(final CompletableFuture<Boolean> taking) throws Exception {
        try {
            taking.get(200, TimeUnit.MILLISECONDS);
            fail("both hold it");
        } catch(final TimeoutException ex) {
            assertFalse(taking.isDone());
        }
    }

    @Test
    public void whoeverOpensItWaitsUntilItsWritten() throws Exception {
        final DatabaseFiles files = database();
        final CompletableFuture<Boolean> viewer, editor;
        try(final Guard guard = Guard.take(files, true)) {
            assertTrue(guard.isHeld());
            viewer = taking(files, false);
            editor = taking(files, true);
            assertWaits(viewer);
            assertWaits(editor);
        }
        assertTrue(viewer.get(5, TimeUnit.SECONDS));
        assertTrue(editor.get(5, TimeUnit.SECONDS));
    }

    @Test
    public void whoeverClosesItWaitsUntilItsRead() throws Exception {
        final DatabaseFiles files = database();
        Guard.take(files, true).close();
        final CompletableFuture<Boolean> editor;
        try(final Guard guard = Guard.take(files, false)) {
            assertTrue(guard.isHeld());
            editor = taking(files, true);
            assertWaits(editor);
        }
        assertTrue(editor.get(5, TimeUnit.SECONDS));
    }

    @Test
    public void onlyEditingCreatesItsFile() throws Exception {
        final DatabaseFiles files = database();
        try(final Guard guard = Guard.take(files, false)) {
            assertTrue(guard.isHeld());
        }
        assertEquals(1, files.getFolder().list().length);
        Guard.take(files, true).close();
        assertEquals(2, files.getFolder().list().length);
        final File empty = temporary.newFolder("empty");
        try(final Guard guard = Guard.take(DatabaseFiles.inNewFolder(empty), true)) {
            assertTrue("nothing to protect", guard.isHeld());
        }
        assertEquals(0, empty.list().length);
    }
}
