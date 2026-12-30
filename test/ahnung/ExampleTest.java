package ahnung;

import ahnung.db.AhnungDatabase;
import ahnung.db.DatabaseFiles;
import ahnung.evidence.Evidence;
import ahnung.evidence.ImageFiles;
import ahnung.evidence.Instance;
import ahnung.evidence.Page;
import ahnung.graph.Entity;
import ahnung.graph.KnowledgeGraph;
import ahnung.graph.Merger;
import ahnung.ink.Ink;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;



/** If this fails since databases are stored differently now, run doc/Example.java. */
public class ExampleTest {

    @Rule
    public final TemporaryFolder temporary = new TemporaryFolder();

    /** @return a copy: opening a database changes its files */
    private File copy() throws Exception {
        final File folder = temporary.newFolder("Huber family");
        for(final File file : new File("examples", folder.getName()).listFiles()) {
            Files.copy(file.toPath(), new File(folder, file.getName()).toPath());
        }
        return folder;
    }



    @Test
    public void opensAndHasSomethingToExplore() throws Exception {
        try(final AhnungDatabase database = AhnungDatabase.open(DatabaseFiles.find(copy()))) {
            final AhnungDatabase.Content content = database.load();
            assertEquals("[]", content.getWarnings().toString());
            for(final Evidence evidence : content.getEvidence()) {
                for(final Page page : evidence.getPages()) {
                    final BufferedImage image = ImageFiles.decode(page.getImage().read());
                    final Rectangle all = new Rectangle(image.getWidth(), image.getHeight());
                    for(final Instance object : page.getSnippet().getInstances()) {
                        for(final Ink ink : object.getInk().values()) {
                            assertTrue(page.getValues() + " " + object, all.contains(ink.getBounds()));
                        }
                    }
                }
            }

            final KnowledgeGraph graph = Merger.merge(content.getSchema(), content.getEvidence(), content.getDecisions());
            final List<Entity> conflicts = graph.getEntities().stream()
                    .filter(Entity::hasConflict).collect(Collectors.toList());
            assertEquals("[Person: Paul Huber rk|ev]", conflicts.toString());
            assertEquals("all but the witness are merged", 5, conflicts.get(0).getMembers().size());
            assertEquals("the witness and the groom stay apart", 2, graph.getEntities().stream()
                    .filter(entity -> entity.toString().equals("Person: Johann Gruber")).count());
            assertEquals("[Person: Paul Huber rk|ev ~ Person: Paul Hueber]", graph.getPossibleMatches().stream()
                    .map(match -> match.getFirst() + " ~ " + match.getSecond()).collect(Collectors.toList()).toString());
        }
    }
}
