package ahnung.db;

import java.awt.GraphicsEnvironment;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JFileChooser;
import javax.swing.SwingUtilities;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeFalse;



public class DatabaseDialogTest {

    @Rule
    public final TemporaryFolder temporary = new TemporaryFolder();
    private final List<String> messages = new ArrayList<>();
    private File photos, huber;

    @Before
    public void setUp() throws IOException {
        assumeFalse(GraphicsEnvironment.isHeadless());
        photos = temporary.newFolder("photos").getCanonicalFile();
        huber = temporary.newFolder("Huber").getCanonicalFile();
        assertTrue(new File(huber, "Huber.script").createNewFile());
        assertTrue(new File(photos, "a.jpg").createNewFile());
    }

    /** @return whether the chooser accepts the file */
    private static boolean approves(final JFileChooser chooser, final File file) {
        final boolean[] approved = new boolean[1];
        chooser.addActionListener(e -> approved[0] = JFileChooser.APPROVE_SELECTION.equals(e.getActionCommand()));
        chooser.setSelectedFile(file);
        chooser.approveSelection();
        return approved[0];
    }

    private JFileChooser openChooser() {
        return new DatabaseDialog.OpenChooser("Open database") {
            @Override
            protected void refuse(final String message) {
                messages.add(message);
            }
        };
    }

    private JFileChooser createChooser() {
        return new DatabaseDialog.CreateChooser() {
            @Override
            protected void refuse(final String message) {
                messages.add(message);
            }
        };
    }



    @Test
    public void opensAFileOrTheFolderOfADatabase() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            assertTrue(approves(openChooser(), new File(huber, "Huber.script")));
            assertTrue(approves(openChooser(), huber));
            assertFalse(approves(openChooser(), new File(huber, "Moser")));
            assertEquals(1, messages.size());
        });
    }

    @Test
    public void otherFoldersAreEnteredWhenOpening() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            final JFileChooser chooser = openChooser();
            assertFalse(approves(chooser, photos));
            assertEquals(photos, chooser.getCurrentDirectory());
            assertTrue(messages.toString(), messages.isEmpty());
        });
    }

    @Test
    public void aNewDatabaseNeedsANewName() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            assertTrue(approves(createChooser(), new File(photos, "Huber")));
            assertFalse(approves(createChooser(), new File(photos, "a.jpg")));
            assertFalse(approves(createChooser(), new File(photos, "Huber;Moser")));
            assertEquals(messages.toString(), 2, messages.size());

            final JFileChooser chooser = createChooser();
            chooser.setCurrentDirectory(photos);
            chooser.setCurrentDirectory(huber); //also when its name is entered
            assertEquals(photos, chooser.getCurrentDirectory());
            assertEquals(3, messages.size());
        });
    }
}
