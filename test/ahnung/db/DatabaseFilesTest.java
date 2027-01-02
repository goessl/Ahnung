package ahnung.db;

import java.io.File;
import java.io.IOException;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;



public class DatabaseFilesTest {

    @Rule
    public final TemporaryFolder temporary = new TemporaryFolder();

    private File create(final String path) throws IOException {
        final File file = new File(temporary.getRoot(), path);
        file.getParentFile().mkdirs();
        assertTrue(file.createNewFile());
        return file;
    }



    @Test
    public void onlyTheEndingsOfADatabaseAreCut() {
        assertEquals("family", DatabaseFiles.withoutEnding("family.script"));
        assertEquals("family", DatabaseFiles.withoutEnding("family.properties"));
        for(final String name : new String[]{"family", "St. Georgen", "family.2024"}) {
            assertEquals(name, DatabaseFiles.withoutEnding(name));
        }
    }

    @Test
    public void isFoundByItsFolderAndByEachOfItsFiles() throws IOException {
        final File script = create("St. Georgen/St. Georgen.script");
        final File lobs = create("St. Georgen/St. Georgen.lobs");
        final DatabaseFiles files = DatabaseFiles.inNewFolder(script.getParentFile());
        assertEquals("St. Georgen", files.getName());
        assertEquals(files, DatabaseFiles.find(script));
        assertEquals(files, DatabaseFiles.find(lobs));
        assertEquals(files, DatabaseFiles.find(script.getParentFile()));
    }

    /** Else it would be opened twice. */
    @Test
    public void isTheSameByWhateverPath() throws IOException {
        final File script = create("Huber/Huber.script");
        final DatabaseFiles files = DatabaseFiles.find(script);
        assertEquals(files, DatabaseFiles.find(new File(script.getParentFile(), "../Huber/Huber.script")));
        assertEquals(files, DatabaseFiles.inNewFolder(new File(script.getParentFile(), "../Huber")));
        final File other = new File(script.getParentFile(), "huber.SCRIPT");
        if(other.isFile()) { //Windows doesn't distinguish them
            assertEquals(files, DatabaseFiles.find(other));
            assertEquals("Huber", DatabaseFiles.find(other).getName());
        }
    }

    @Test
    public void itsFolderMayBeRenamed() throws IOException {
        final File script = create("Backup of May/Huber.script");
        assertEquals("Huber", DatabaseFiles.find(script.getParentFile()).getName());
    }

    @Test
    public void whatIsntADatabaseIsntFound() throws IOException {
        assertNull(DatabaseFiles.find(temporary.getRoot()));
        assertNull(DatabaseFiles.find(create("photos/a.jpg")));
        assertNull("the file with the content is missing", DatabaseFiles.find(create("b.properties")));
        assertNull(DatabaseFiles.find(new File(temporary.getRoot(), "none")));
    }

    @Test
    public void aFolderWithSeveralDatabasesDoesntSayWhichOne() throws IOException {
        final File a = create("a.script");
        create("b.script");
        assertNull(DatabaseFiles.find(temporary.getRoot()));
        assertEquals("a", DatabaseFiles.find(a).getName());
    }
}
