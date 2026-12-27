package ahnung.report;

import ahnung.About;
import ahnung.db.AhnungDatabase;
import ahnung.db.Stored;
import ahnung.evidence.Evidence;
import ahnung.evidence.Instance;
import ahnung.evidence.Reference;
import ahnung.evidence.Snippet;
import ahnung.graph.Decision;
import ahnung.graph.Entity;
import ahnung.graph.InstanceKey;
import ahnung.graph.Merger;
import ahnung.ink.Bitmap;
import ahnung.ink.Ink;
import ahnung.schema.Schema;
import betterswing.blobs.ImmutableFileBlob;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import static org.junit.Assert.*;



public class ReportTest {

    private static final Report.Progress NO_PROGRESS = (done, all) -> { };
    private static final String HOSTILE = "<script>alert(\"x\")</script> & 'so' &amp; \u0001 end";

    @Rule
    public final TemporaryFolder temporary = new TemporaryFolder();
    private AhnungDatabase database;
    private byte[] large, damaged;



    private static Map<String, Object> values(final Object... pairs) {
        final Map<String, Object> map = new LinkedHashMap<>();
        for(int i=0; i<pairs.length; i+=2) {
            map.put((String)pairs[i], pairs[i+1]);
        }
        return map;
    }

    private static byte[] image(final int width, final int height, final String format) throws IOException {
        final BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        final Graphics2D g = image.createGraphics();
        g.setColor(new Color(240, 230, 200));
        g.fillRect(0, 0, width, height);
        g.setColor(Color.BLACK);
        g.drawString("Paul Huber", 20, 40);
        g.dispose();
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, format, out);
        return out.toByteArray();
    }

    private static Ink ink() {
        final Bitmap bitmap = new Bitmap(40, 10);
        for(int i=0; i<40; ++i) {
            bitmap.set(i, i % 10, true);
        }
        return Ink.of(bitmap, 20, 30);
    }

    private static Evidence evidence(final String name, final byte[] image, final Instance... objects) {
        return new Evidence(new ImmutableFileBlob(name, image)).withSnippet(new Snippet(Arrays.asList(objects)));
    }

    @Before
    public void setUp() throws Exception {
        database = new AhnungDatabase(DriverManager.getConnection(
                "jdbc:hsqldb:mem:report" + System.nanoTime() + ";shutdown=true", "SA", ""), "Huber <family> & co");
        final Schema schema = Schema.parse("type Record { Text! parish, Text page, Date written }",
                "type Person { Text forename, Text surname, Text trade, Event birth }\n"
                + "type Event { Date timestamp, Location location }\ntype Location { Text name }");
        database.replaceSchema(schema, Collections.<Evidence>emptyList(), Collections.<Evidence>emptyList(),
                Collections.<Decision>emptyList());
        large = image(3000, 2000, "jpg");
        damaged = "no image at all".getBytes(StandardCharsets.UTF_8);
        final StringBuilder longNote = new StringBuilder();
        for(int i=0; i<300; ++i) {
            longNote.append("line ").append(i).append('\n');
        }

        final Evidence a = database.insert(evidence("birth.jpg", large,
                new Instance(1, "Person", values("forename", "Paul", "surname", "Huber", "trade", HOSTILE,
                        "birth", new Reference(2), "nickname", "Pauli", "title", ""), Collections.singletonMap("surname", ink()),
                        "Written in the margin"),
                new Instance(2, "Event", values("timestamp", LocalDate.of(1820, 1, 2), "location", new Reference(3))),
                new Instance(3, "Location", values("name", "Graz")))
                .withType("Record", values("page", "12", "written", LocalDate.of(1820, 1, 3), "own", HOSTILE))
                .withNote(longNote.append("last line").toString()), 0);
        final Evidence b = database.insert(evidence("Größe & co.png", image(300, 200, "png"),
                new Instance(1, "Person", values("forename", "paul", "surname", "HUBER", "trade", "weaver"),
                        Collections.<String, Ink>emptyMap(), HOSTILE),
                new Instance(5, "Person", values("forename", "Paul", "surname", "Hueber")),
                new Instance(6, "Dragon", values("name", "Fafnir"))), 1);
        final Evidence c = database.insert(evidence("damaged.xyz", damaged), 2);
        final Evidence d = database.insert(new Evidence("x", null, ahnung.evidence.Image.NONE, null,
                Collections.<String, Object>emptyMap(), new Snippet(Collections.singletonList(
                        new Instance(1, "Person", values("forename", "Anna", "surname", "Huber"))))), 3);
        assertNotNull(c);
        database.changeDecisions(Collections.<Decision>emptyList(), Arrays.asList(
                new Decision(Decision.Kind.SAME, new InstanceKey(a.getId(), 1), new InstanceKey(b.getId(), 1),
                        "Same house, see " + HOSTILE),
                new Decision(Decision.Kind.DISTINCT, new InstanceKey(a.getId(), 1), new InstanceKey(d.getId(), 1))));
    }

    @After
    public void tearDown() throws Exception {
        database.close();
    }

    private Report report() throws Exception {
        final AhnungDatabase.Content content = database.load();
        return new Report("Huber <family> & co", content.getSchema(), content.getEvidence(), content.getDecisions());
    }

    private static Document parse(final Path folder) throws Exception {
        return DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(
                folder.resolve(Report.PAGE).toFile());
    }

    private static List<String> attributes(final Document page, final String attribute) {
        final List<String> values = new ArrayList<>();
        final NodeList elements = page.getElementsByTagName("*");
        for(int i=0; i<elements.getLength(); ++i) {
            final Element element = (Element)elements.item(i);
            if(element.hasAttribute(attribute)) {
                values.add(element.getAttribute(attribute));
            }
        }
        return values;
    }

    private static Set<String> files(final Path folder) throws IOException {
        try(final Stream<Path> files = Files.walk(folder)) {
            return files.filter(Files::isRegularFile)
                    .map(file -> folder.relativize(file).toString().replace(File.separatorChar, '/'))
                    .collect(Collectors.toSet());
        }
    }



    @Test
    public void everythingStoredIsWritten() throws Exception {
        final Path folder = temporary.getRoot().toPath().resolve("report");
        final Map<Stored, Integer> stored = database.count();
        for(final Stored kind : Stored.values()) {
            assertTrue("the test has none: " + kind, stored.get(kind) > 0);
        }
        assertEquals(Collections.emptyList(), report().write(folder, stored, NO_PROGRESS));

        final Document page = parse(folder);
        final String text = page.getDocumentElement().getTextContent();
        final String hostile = HOSTILE.replace('\u0001', '\uFFFD');
        for(final Evidence e : database.load().getEvidence()) {
            final List<Object> texts = new ArrayList<>(e.getValues().values());
            texts.add(e.getName());
            texts.add(e.getNote());
            texts.addAll(e.getValues().keySet());
            for(final Instance instance : e.getSnippet().getInstances()) {
                texts.addAll(instance.getValues().values());
                texts.addAll(instance.getValues().keySet());
                texts.add(instance.getNote());
                texts.add("#" + instance.getId() + " " + instance.getType());
            }
            for(final Object expected : texts) {
                if(expected instanceof String) {
                    assertTrue(expected.toString(), text.contains(expected.equals(HOSTILE) ? hostile : (String)expected));
                }
            }
        }
        assertTrue(text.contains("Same house, see " + hostile));
        assertTrue(text.contains("last line"));
        assertTrue(text.contains("Everything is in this report."));
        final String program = About.TITLE + ", a program by " + About.AUTHOR + ": " + About.PAGE;
        assertTrue("heading", text.matches("(?s).*Report of everything in this database, created [0-9: -]+ with "
                + Pattern.quote(program) + ".*"));
        assertTrue("footer", text.contains("Created with " + program));
        assertTrue("states that there is none", text.contains("titleempty text")
                || text.contains("title (not in the schema)empty text"));
        assertTrue("written differently there", text.contains("written “HUBER”"));
        assertEquals(0, page.getElementsByTagName("script").getLength());
    }

    @Test
    public void linksLeadSomewhere() throws Exception {
        final Path folder = temporary.getRoot().toPath().resolve("report");
        report().write(folder, database.count(), NO_PROGRESS);
        final Document page = parse(folder);
        final List<String> ids = attributes(page, "id");
        assertEquals("unique", ids.size(), new HashSet<>(ids).size());
        final Set<String> used = new HashSet<>(Collections.singleton(Report.PAGE));
        final List<String> links = attributes(page, "href");
        links.addAll(attributes(page, "src"));
        for(final String link : links) {
            if(link.startsWith("#")) {
                assertTrue(link, ids.contains(link.substring(1)));
            } else if(!link.equals(About.LINK)) {
                assertTrue(link, Files.isRegularFile(folder.resolve(link)));
                used.add(link);
            }
        }
        assertEquals("no file without link", files(folder), used);
        assertTrue(links.contains(About.LINK));
    }

    @Test
    public void imagesAreKeptAsTheyAre() throws Exception {
        final Path folder = temporary.getRoot().toPath().resolve("report");
        report().write(folder, database.count(), NO_PROGRESS);
        assertArrayEquals(large, Files.readAllBytes(folder.resolve("images/E1.jpg")));
        assertArrayEquals(image(300, 200, "png"), Files.readAllBytes(folder.resolve("images/E2.png")));
        assertArrayEquals("the name's ending", damaged, Files.readAllBytes(folder.resolve("images/E3.xyz")));
        assertEquals(new HashSet<>(Arrays.asList(Report.PAGE, Report.SCHEMA_FILE, "images/E1.jpg", "images/E2.png",
                "images/E3.xyz", "previews/E1.jpg", "ink/E1-1-surname.png", "ink/E1-1-surname-ink.png")), files(folder));
        assertEquals(1400, ImageIO.read(folder.resolve("previews/E1.jpg").toFile()).getWidth());
        final Schema schema = database.load().getSchema();
        assertEquals("can be imported again", schema.toText(), Schema.parseText(new String(
                Files.readAllBytes(folder.resolve(Report.SCHEMA_FILE)), StandardCharsets.UTF_8)).toText());
    }

    @Test
    public void whatIsMissingIsTold() throws Exception {
        final Path folder = temporary.getRoot().toPath().resolve("report");
        final Map<Stored, Integer> stored = new EnumMap<>(database.count());
        stored.merge(Stored.OBJECT_NOTES, 1, Integer::sum);
        assertEquals(Collections.singletonList(Stored.OBJECT_NOTES), report().write(folder, stored, NO_PROGRESS));
        assertTrue(parse(folder).getDocumentElement().getTextContent().contains("This report isn’t complete."));
    }

    @Test
    public void cancelledNothingIsLeft() throws Exception {
        final Path folder = temporary.getRoot().toPath().resolve("report");
        try {
            report().write(folder, database.count(), (done, all) -> {
                if(done == 2) {
                    assertTrue(Files.exists(folder.resolve("images/E1.jpg")));
                    throw new CancellationException();
                }
            });
            fail();
        } catch(final CancellationException ex) {
            assertFalse(Files.exists(folder));
        }
    }

    @Test
    public void existingFoldersStayAsTheyAre() throws Exception {
        final Path folder = temporary.newFolder("report").toPath();
        final Path other = Files.write(folder.resolve("mine.txt"), new byte[]{1});
        try {
            report().write(folder, database.count(), NO_PROGRESS);
            fail();
        } catch(final IOException ex) {
            assertTrue(Files.exists(other));
            assertEquals(Collections.singleton("mine.txt"), files(folder));
        }
    }

    /** Sorting many entities of which only some have an attribute of their own. */
    @Test
    public void attributesOfTheirOwnAreSortedToo() throws Exception {
        final Schema schema = Schema.parse("type Event { Date timestamp, Text place }");
        final Random random = new Random(1);
        for(int run=0; run<20; ++run) {
            final List<Evidence> evidence = new ArrayList<>();
            for(int i=0; i<200; ++i) {
                evidence.add(evidence("e" + i, new byte[0], new Instance(1, "Event", random.nextBoolean()
                        ? values("remark", random.nextInt(50) + "-" + i) : values())).withId(Integer.toString(i)));
            }
            final Numbers numbers = new Numbers(schema, evidence,
                    Merger.merge(schema, evidence, Collections.<Decision>emptyList()).getEntities());
            boolean known = true;
            for(final Entity entity : numbers.getEntities().get("Event")) { //the unknown ones are last
                final boolean remark = entity.getAttributes().contains("remark");
                assertTrue(known || !remark);
                known = remark;
            }
        }
    }

    @Test
    public void numbersAreSortedBySize() throws Exception {
        final Schema schema = Schema.parse("type House { Number number }");
        final List<Evidence> evidence = new ArrayList<>();
        final Object[] sizes = {null, "12a", 112L, 9L, -3L, 12L};
        for(int i=0; i<sizes.length; ++i) {
            evidence.add(evidence("e" + i, new byte[0], new Instance(1, "House", values("number", sizes[i])))
                    .withId(Integer.toString(i)));
        }
        final List<String> labels = new ArrayList<>();
        for(final Entity entity : new Numbers(schema, evidence,
                Merger.merge(schema, evidence, Collections.<Decision>emptyList()).getEntities()).getEntities().get("House")) {
            labels.add(entity.getLabel());
        }
        assertEquals(Arrays.asList("-3", "9", "12", "112", "12a", ""), labels);
    }

    @Test
    public void anEmptyDatabaseHasAReport() throws Exception {
        final Path folder = temporary.getRoot().toPath().resolve("report");
        final Report empty = new Report("empty", Schema.EMPTY, Collections.<Evidence>emptyList(),
                Collections.<Decision>emptyList());
        assertEquals(Collections.emptyList(), empty.write(folder, Collections.<Stored, Integer>emptyMap(), NO_PROGRESS));
        parse(folder);
    }

    @Test
    public void referencesToNothingAreWritten() throws Exception {
        final Path folder = temporary.getRoot().toPath().resolve("report");
        new Report("dangling", Schema.EMPTY, Collections.singletonList(evidence("a", new byte[]{1},
                new Instance(1, "Person", values("birth", new Reference(9))))), Collections.<Decision>emptyList())
                .write(folder, Collections.<Stored, Integer>emptyMap(), NO_PROGRESS);
        assertTrue(parse(folder).getDocumentElement().getTextContent().contains("an object that doesn’t exist"));
    }

    @Test
    public void proposedNamesAreNew() throws Exception {
        final File parent = temporary.getRoot();
        assertEquals(new File(parent, "a report"), ReportDialog.Chooser.proposed(parent, "a report"));
        temporary.newFolder("a report");
        assertEquals(new File(parent, "a report (2)"), ReportDialog.Chooser.proposed(parent, "a report"));
    }
}
