package ahnung;

import ahnung.db.AhnungDatabase;
import ahnung.db.DatabaseFiles;
import ahnung.evidence.Document;
import ahnung.evidence.Evidence;
import ahnung.evidence.Instance;
import ahnung.evidence.Page;
import ahnung.evidence.PageInk;
import ahnung.evidence.Reference;
import ahnung.evidence.Snippet;
import ahnung.graph.Decision;
import ahnung.graph.InstanceKey;
import ahnung.ink.Bitmap;
import ahnung.ink.Ink;
import ahnung.schema.Schema;
import betterswing.blobs.ImmutableFileBlob;
import java.io.File;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static ahnung.evidence.Titles.document;
import static ahnung.evidence.Titles.named;
import static org.junit.Assert.*;



public class ProjectTest {

    private static final AtomicInteger DATABASES = new AtomicInteger();

    private Project project;



    private static Page evidence(final String name, final Instance... instances) {
        return new Page(new ImmutableFileBlob(name, new byte[]{1}))
                .withSnippet(new Snippet(Arrays.asList(instances)));
    }

    private static Instance person(final int id, final String forename) {
        return new Instance(id, "Person", Collections.singletonMap("forename", forename));
    }

    /** @return evidence that is a page on its own */
    private static Page page(final List<Evidence> evidence, final int index) {
        return (Page)evidence.get(index);
    }

    private AhnungDatabase connect() throws SQLException {
        return new AhnungDatabase(DriverManager.getConnection(
                "jdbc:hsqldb:mem:project" + DATABASES.incrementAndGet() + ";shutdown=true", "SA", ""),
                "test");
    }

    private static List<String> names(final Iterable<Evidence> evidence) {
        final List<String> names = new ArrayList<>();
        for(final Evidence e : evidence) {
            names.add(e.getTitle());
        }
        return names;
    }

    private List<String> names() {
        return names(project.getEvidence());
    }

    /** @return what the database has stored */
    private AhnungDatabase.Content stored() throws SQLException {
        return project.getDatabase().load();
    }

    @Before
    public void setUp() throws SQLException {
        project = new Project();
        project.open(connect());
    }

    @After
    public void tearDown() throws SQLException {
        project.close();
    }



    @Test
    public void listChangesAreStored() throws SQLException {
        for(final String name : Arrays.asList("a", "b", "c", "d")) {
            project.addEvidence(evidence(name));
        }
        final List<Evidence> stored = new ArrayList<>(project.getEvidence());
        project.moveEvidence(Arrays.asList(stored.get(2).getId(), stored.get(3).getId()), true);
        project.removeEvidence(Collections.singleton(stored.get(0).getId()));
        assertEquals(Arrays.asList("c", "d", "b"), names());
        assertEquals(Arrays.asList("c", "d", "b"), names(stored().getEvidence()));
    }

    @Test
    public void renumberingKeepsDecisionsOnTheirObjects() throws SQLException {
        final Page a = project.addEvidence(evidence("a", person(5, "Paul"), person(2, "Maria")));
        final Page b = project.addEvidence(evidence("b", person(1, "Paul"), person(2, "Maria")));
        project.setDecisions(Arrays.asList(
                new Decision(Decision.Kind.SAME, new InstanceKey(a.getId(), 5), new InstanceKey(b.getId(), 1), "why"),
                new Decision(Decision.Kind.DISTINCT, new InstanceKey(a.getId(), 2), new InstanceKey(b.getId(), 2))));

        final Page renumbered = a.withSnippet(a.getSnippet().renumbered());
        project.setPage(renumbered, a.getSnippet().renumbering());
        final List<Decision> expected = Arrays.asList(
                new Decision(Decision.Kind.SAME, new InstanceKey(a.getId(), 1), new InstanceKey(b.getId(), 1), "why"),
                new Decision(Decision.Kind.DISTINCT, new InstanceKey(a.getId(), 2), new InstanceKey(b.getId(), 2)));
        assertEquals(expected, project.getDecisions());
        assertEquals(renumbered, stored().getEvidence().get(0));
        assertEquals(expected, stored().getDecisions()); //stored like that
    }

    @Test
    public void swappingEqualObjectsKeepsDecisions() throws SQLException {
        final Page a = project.addEvidence(evidence("a", person(1, "Paul"), person(2, "Paul")));
        final Page b = project.addEvidence(evidence("b", person(1, "Paul")));
        final List<Decision> same = Collections.singletonList(
                new Decision(Decision.Kind.SAME, new InstanceKey(a.getId(), 1), new InstanceKey(b.getId(), 1)));
        project.setDecisions(same);
        final Map<Integer, Integer> swapped = new HashMap<>();
        swapped.put(1, 2);
        swapped.put(2, 1);
        project.setPage(named(a, "renamed"), swapped);
        assertEquals(same, project.getDecisions());
        assertEquals("shown as stored", same, stored().getDecisions());
    }

    @Test
    public void decisionsAreStored() throws SQLException {
        final Page a = project.addEvidence(evidence("a", person(1, "Paul"), person(2, "Maria")));
        final Page b = project.addEvidence(evidence("b", person(1, "Paul"), person(2, "Maria")));
        final Decision distinct = new Decision(Decision.Kind.DISTINCT,
                new InstanceKey(a.getId(), 1), new InstanceKey(b.getId(), 1));
        final Decision same = new Decision(Decision.Kind.SAME,
                new InstanceKey(a.getId(), 2), new InstanceKey(b.getId(), 2));
        project.decide(Arrays.asList(distinct, same));
        //merging overrules the distinct decision about the same pair
        final Decision merged = new Decision(Decision.Kind.SAME, distinct.getFirst(), distinct.getSecond());
        project.decide(Collections.singletonList(distinct), Collections.singletonList(merged));
        assertEquals(Arrays.asList(same, merged), project.getDecisions());
        assertEquals(new java.util.HashSet<>(Arrays.asList(same, merged)),
                new java.util.HashSet<>(stored().getDecisions()));

        project.removeEvidence(Collections.singleton(b.getId()));
        assertTrue(project.getDecisions().isEmpty());
        assertTrue(stored().getDecisions().isEmpty());
    }

    @Test
    public void failedDecisionChangesNothing() throws SQLException {
        final Page a = project.addEvidence(evidence("a", person(1, "Paul")));
        final Page b = project.addEvidence(evidence("b", person(1, "Paul")));
        try {
            project.decide(Collections.singletonList(new Decision(Decision.Kind.SAME,
                    new InstanceKey(a.getId(), 1), new InstanceKey(b.getId(), 9))));
            fail("no such object");
        } catch(final SQLException ex) {
            //expected
        }
        assertTrue(project.getDecisions().isEmpty());
    }

    @Test
    public void removedObjectsDropTheirDecisions() throws SQLException {
        final Page a = project.addEvidence(evidence("a", person(1, "Paul"), person(2, "Maria")));
        final Page b = project.addEvidence(evidence("b", person(1, "Paul")));
        project.setDecisions(Collections.singletonList(
                new Decision(Decision.Kind.SAME, new InstanceKey(a.getId(), 2), new InstanceKey(b.getId(), 1))));
        //#2 removed, then #1 renumbered to... #1: the decision must not move to another object
        final Map<Integer, Integer> mapping = new HashMap<>();
        mapping.put(1, 1);
        project.setPage(a.withSnippet(new Snippet(Arrays.asList(person(1, "Paul"), person(2, "Anna")))), mapping);
        assertTrue(project.getDecisions().isEmpty());
    }

    @Test
    public void failedWritesChangeNothing() throws SQLException {
        project.addEvidence(evidence("a"));
        project.getDatabase().close(); //e.g. the server is gone
        try {
            project.addEvidence(evidence("b"));
            fail("closed connection");
        } catch(final SQLException ex) {
            //expected
        }
        try {
            project.removeEvidence(Collections.singleton(project.getEvidence().get(0).getId()));
            fail("closed connection");
        } catch(final SQLException ex) {
            //expected
        }
        assertEquals(Collections.singletonList("a"), names());
    }

    @Test
    public void openingAnotherDatabaseClosesThePrevious() throws SQLException {
        final AhnungDatabase first = project.getDatabase();
        project.addEvidence(evidence("a"));
        project.open(connect());
        assertTrue(project.getEvidence().isEmpty());
        try {
            first.load();
            fail("closed");
        } catch(final SQLException ex) {
            //expected
        }
    }

    @Test
    public void schemaChangesFitEvidenceButKeepObjects() throws Exception {
        final Snippet objects = new Snippet(Arrays.asList(new Instance(1, "Person",
                Collections.singletonMap("birth", new Reference(2))), new Instance(2, "Event")));
        project.addEvidence(evidence("a").withSnippet(objects).withType(
                "ChurchRecord", Collections.singletonMap("parish", "St. Andrä")));
        project.setSchema(ahnung.schema.Schema.parse("", "type Person { Text forename }"));
        assertNull(project.getEvidence().get(0).getType());
        final Page stored = page(stored().getEvidence(), 0);
        assertEquals(objects, stored.getSnippet());
        assertNull(stored.getType());
        assertEquals("the values stay", Collections.singletonMap("parish", "St. Andrä"), stored.getValues());
        assertTrue("stored as fitted", stored().getWarnings().isEmpty());
    }

    @Test
    public void colorsAreStoredAndLeaveTheEvidenceAlone() throws Exception {
        project.setSchema(ahnung.schema.Schema.parse("", "type Person { Text forename }"));
        final Page a = project.addEvidence(evidence("a", person(1, "Paul")));
        project.setSchema(project.getSchema().withColor("Person", java.awt.Color.RED));
        assertSame(a, project.getEvidence().get(0));
        assertEquals(java.awt.Color.RED, stored().getSchema().getObjectType("Person").getColor());
        assertEquals(project.getSchema(), stored().getSchema());
    }

    @Test
    public void renamingEverywhereKeepsDecisions() throws Exception {
        final Page a = project.addEvidence(evidence("a", person(1, "Paul"), new Instance(2, "Job")));
        final Page b = project.addEvidence(evidence("b", person(1, "Paul")));
        final Decision same = new Decision(Decision.Kind.SAME,
                new InstanceKey(a.getId(), 1), new InstanceKey(b.getId(), 1));
        project.setDecisions(Collections.singletonList(same));
        project.setSchema(ahnung.schema.Schema.parse("", "type Person { Text forename }"));

        final ahnung.schema.SchemaChange change = new ahnung.schema.SchemaChange(
                ahnung.schema.Schema.parse("", "type Person { Text givenName }"),
                new ahnung.schema.Renaming(Collections.<String, String>emptyMap(), Collections.emptyMap()),
                new ahnung.schema.Renaming(Collections.<String, String>emptyMap(),
                        Collections.singletonMap("Person", Collections.singletonMap("forename", "givenName"))));
        final List<Evidence> renamed = change.rename(new ArrayList<>(project.getEvidence()));
        project.rewrite(change.getSchema(), renamed);
        assertEquals(renamed, new ArrayList<>(project.getEvidence()));
        final AhnungDatabase.Content stored = stored();
        assertEquals("type Person { Text givenName }", stored.getSchema().getObjectTypesText());
        assertEquals("Paul", page(stored.getEvidence(), 1).getSnippet().getInstance(1).get("givenName"));
        assertNull(page(stored.getEvidence(), 1).getSnippet().getInstance(1).get("forename"));
        assertEquals("Job", page(stored.getEvidence(), 0).getSnippet().getInstance(2).getType());
        assertEquals(Collections.singletonList(same), stored.getDecisions());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rewritingNeedsTheSameEvidence() throws Exception {
        project.addEvidence(evidence("a"));
        project.rewrite(project.getSchema(), Collections.<Evidence>emptyList());
    }

    @Test
    public void pagesOfDocumentsAreReplacedWhereTheyAre() throws SQLException {
        final Page a = project.addEvidence(evidence("a", person(1, "Paul")));
        final Document book = project.addEvidence(document("book", Arrays.asList(
                evidence("cover"), evidence("12", person(5, "Paul"), person(2, "Maria")))));
        assertEquals(Arrays.asList("a", "book"), names());
        final Page cover = book.getPages().get(0), page = book.getPages().get(1);
        assertEquals(1, project.indexOf(page.getId()));
        assertEquals(-1, project.indexOf(book.getId()));
        assertSame(page, project.getPage(page.getId()));
        assertEquals("book › 12", project.getPageName(page.getId()));
        assertEquals("a", project.getPageName(a.getId()));
        assertEquals("Maria", project.getInstance(new InstanceKey(page.getId(), 2)).get("forename"));
        project.setDecisions(Arrays.asList(
                new Decision(Decision.Kind.SAME, new InstanceKey(a.getId(), 1), new InstanceKey(page.getId(), 5)),
                new Decision(Decision.Kind.DISTINCT, new InstanceKey(a.getId(), 1), new InstanceKey(page.getId(), 2))));

        project.setPage(named(page.withSnippet(page.getSnippet().renumbered()), "13"), page.getSnippet().renumbering());
        final Document changed = (Document)project.getEvidence().get(1);
        assertSame(cover, changed.getPages().get(0));
        assertEquals("13", changed.getPages().get(1).getTitle());
        assertEquals(Arrays.asList(
                new Decision(Decision.Kind.SAME, new InstanceKey(a.getId(), 1), new InstanceKey(page.getId(), 1)),
                new Decision(Decision.Kind.DISTINCT, new InstanceKey(a.getId(), 1), new InstanceKey(page.getId(), 2))),
                project.getDecisions());
        assertEquals(project.getEvidence(), stored().getEvidence());
        assertEquals(project.getDecisions(), stored().getDecisions());

        project.setDocument(named(changed.withType(null, Collections.singletonMap("title", "I")), "renamed"));
        assertEquals(Arrays.asList("a", "renamed"), names());
        assertEquals(project.getEvidence(), stored().getEvidence());
        project.moveEvidence(Collections.singleton(book.getId()), true);
        assertEquals(Arrays.asList("renamed", "a"), names(stored().getEvidence()));
        project.removeEvidence(Collections.singleton(book.getId()));
        assertEquals(Arrays.asList("a"), names(stored().getEvidence()));
        assertTrue("gone with their page", project.getDecisions().isEmpty());
        assertTrue(stored().getDecisions().isEmpty());
    }

    @Test
    public void onlyKnownEvidenceIsReplaced() throws SQLException {
        final Document book = project.addEvidence(document("book", Arrays.asList(evidence("1"), evidence("2"))));
        try {
            project.setPage(evidence("other"), null);
            fail();
        } catch(final IllegalArgumentException ex) {
            assertEquals(Collections.singletonList(book), project.getEvidence());
        }
        for(final Document other : Arrays.asList(document("other", book.getPages()),
                book.withPages(page -> named(page, "renamed")))) {
            try {
                project.setDocument(other);
                fail();
            } catch(final IllegalArgumentException ex) {
                assertEquals(Collections.singletonList(book), project.getEvidence());
            }
        }
    }

    /** a, a book of 1, 2 and 3 with its title on 1, b. */
    private Document withBook() throws SQLException {
        project.addEvidence(evidence("a"));
        final Document added = named(new Document(Arrays.asList(evidence("1", person(1, "Paul")), evidence("2"),
                evidence("3"))).withType(null, Collections.singletonMap("title", "I")), "book");
        final Bitmap dot = new Bitmap(1, 1);
        dot.set(0, 0, true);
        final Document book = project.addEvidence(added.withPageInk(Collections.singletonMap("title",
                new PageInk(added.getPages().get(0).getId(), Ink.of(dot, 0, 0)))));
        project.addEvidence(evidence("b", person(1, "Paul")));
        return book;
    }

    /** @return e.g. "a book(1 2 3) b", as shown and as stored */
    private String arranged() throws SQLException {
        assertEquals(project.getEvidence(), stored().getEvidence());
        assertEquals(project.getDecisions(), stored().getDecisions());
        final List<String> names = new ArrayList<>();
        for(final Evidence e : project.getEvidence()) {
            names.add(e instanceof Page ? e.toString()
                    : e + "(" + String.join(" ", names(new ArrayList<>(e.getPages()))) + ")");
        }
        return String.join(" ", names);
    }

    private String id(final String name) {
        for(final Evidence e : project.getEvidence()) {
            for(final Evidence part : e.getParts()) {
                if(part.toString().equals(name)) {
                    return part.getId();
                }
            }
        }
        throw new AssertionError(name);
    }

    private List<String> ids(final String... names) {
        return Arrays.stream(names).map(this::id).collect(java.util.stream.Collectors.toList());
    }

    private List<Page> pages(final String... names) {
        return Arrays.stream(names).map(name -> project.getPage(id(name))).collect(java.util.stream.Collectors.toList());
    }

    @Test
    public void pagesAreCombined() throws SQLException {
        withBook();
        final Decision decision = new Decision(Decision.Kind.SAME, new InstanceKey(id("1"), 1), new InstanceKey(id("b"), 1));
        project.setDecisions(Collections.singletonList(decision));
        Document made = project.combine(document("album", pages("b", "a")));
        assertEquals("instead of the first", "album(b a) book(1 2 3)", arranged());
        assertSame(project.getEvidence().get(0), made);
        made = project.combine(document("second", pages("2", "3")));
        assertEquals("beside its document", "album(b a) book(1) second(2 3)", arranged());
        assertSame(project.getEvidence().get(2), made);
        project.combine(document("mixed", pages("1", "a", "3")));
        assertEquals("album(b) mixed(1 a 3) book() second(2)", arranged());
        assertEquals("objects stay the same", Collections.singletonList(decision), project.getDecisions());
        try {
            project.combine(document("empty", Collections.<Page>emptyList()));
            fail();
        } catch(final IllegalArgumentException ex) {
            assertEquals("album(b) mixed(1 a 3) book() second(2)", arranged());
        }
    }

    @Test
    public void pagesAreMovedToDocuments() throws SQLException {
        final Document book = withBook();
        project.moveToDocument(book.getId(), ids("b", "2", "a"));
        assertEquals("those in it stay where they are", "book(1 2 3 a b)", arranged());
        final Document other = project.combine(document("other", pages("3", "a")));
        project.moveToDocument(other.getId(), ids("1"));
        assertEquals("book(2 b) other(3 a 1)", arranged());
        assertTrue("the ink stayed on its page", project.getEvidence().get(0).getPageInk().isEmpty());
        assertEquals("its value too", "I", project.getEvidence().get(0).getValues().get("title"));
        final List<Page> added = project.addPages(other.getId(), 3, Arrays.asList(evidence("x"), evidence("y")));
        assertEquals("book(2 b) other(3 a 1 x y)", arranged());
        assertEquals(pages("x", "y"), added);
        project.addPages(other.getId(), 0, Collections.singletonList(evidence("w")));
        project.addPages(other.getId(), 2, Collections.singletonList(evidence("4")));
        assertEquals("book(2 b) other(w 3 4 a 1 x y)", arranged());
    }

    @Test
    public void pagesAreTakenOut() throws SQLException {
        withBook();
        project.takeOut(ids("3", "1", "a"));
        assertEquals("a book(2) 1 3 b", arranged());
        project.moveToDocument(id("book"), ids("1"));
        project.takeOut(ids("book"));
        assertEquals("in its place", "a 2 1 3 b", arranged());
    }

    @Test
    public void pagesAreRemovedAndMovedInTheirDocument() throws SQLException {
        final Document book = withBook();
        project.moveEvidence(ids("2", "3", "a"), true);
        assertEquals("a book(2 3 1) b", arranged());
        project.moveEvidence(ids("2", "b"), false);
        assertEquals("a book(3 2 1) b", arranged());
        project.moveEvidence(ids("book", "3"), true);
        assertEquals("with its pages as they are", "book(3 2 1) a b", arranged());
        project.setDocument(((Document)project.getEvidence().get(0)).withPages(pages("1", "2", "3")).withNote("sorted"));
        assertEquals("book(1 2 3) a b", arranged());
        assertEquals(book.withNote("sorted"), project.getEvidence().get(0));

        assertEquals(Arrays.asList("title of book on 1"), project.getInkOnlyIn(ids("1", "a")));
        assertTrue(project.getInkOnlyIn(ids("2", "book")).isEmpty());
        final Page first = project.getPage(id("1"));
        project.setPage(first.withType(null, Collections.<String, String>emptyMap()), null);
        assertEquals("without a name", Arrays.asList("title of book on page 1"),
                project.getInkOnlyIn(Collections.singleton(first.getId())));
        project.setPage(first, null);
        project.removeEvidence(ids("1", "a"));
        assertEquals("book(2 3) b", arranged());
    }

    @Test
    public void evidenceIsMovedToAPlace() throws SQLException {
        final Document book = withBook();
        final String id = book.getId();
        final Decision decision = new Decision(Decision.Kind.SAME, new InstanceKey(id("1"), 1), new InstanceKey(id("b"), 1));
        project.setDecisions(Collections.singletonList(decision));
        project.moveEvidenceTo(id("b"), null, 0);
        assertEquals("b a book(1 2 3)", arranged());
        project.moveEvidenceTo(id("b"), null, 2);
        assertEquals("counted as they were", "a b book(1 2 3)", arranged());
        project.moveEvidenceTo(id, null, 0);
        assertEquals("book(1 2 3) a b", arranged());
        project.moveEvidenceTo(id, null, 3);
        assertEquals("a b book(1 2 3)", arranged());
        project.moveEvidenceTo(id, null, 2);
        project.moveEvidenceTo(id, null, 3);
        assertEquals("already there", "a b book(1 2 3)", arranged());

        project.moveEvidenceTo(id("1"), id, 2);
        assertEquals("a b book(2 1 3)", arranged());
        assertFalse("the ink stays with its page", project.getEvidence().get(2).getPageInk().isEmpty());
        project.moveEvidenceTo(id("3"), id, 0);
        project.moveEvidenceTo(id("a"), id, 1);
        project.moveEvidenceTo(id("b"), id, 4);
        assertEquals("book(3 a 2 1 b)", arranged());
        project.moveEvidenceTo(id("2"), null, 0);
        project.moveEvidenceTo(id("a"), null, 2);
        assertEquals("2 book(3 1 b) a", arranged());

        final Document other = project.combine(document("other", pages("2", "a")));
        assertEquals("other(2 a) book(3 1 b)", arranged());
        project.moveEvidenceTo(id("3"), other.getId(), 1);
        assertEquals("other(2 3 a) book(1 b)", arranged());
        assertFalse(project.getEvidence().get(1).getPageInk().isEmpty());
        project.moveEvidenceTo(id("1"), other.getId(), 3);
        project.moveEvidenceTo(id("b"), null, 1);
        assertEquals("other(2 3 a 1) b book()", arranged());
        assertTrue("the ink left with its page", project.getEvidence().get(2).getPageInk().isEmpty());
        assertEquals("objects stay the same", Collections.singletonList(decision), project.getDecisions());

        try {
            project.moveEvidenceTo(id, other.getId(), 0);
            fail("a document in a document");
        } catch(final IllegalArgumentException ex) {
            assertEquals("other(2 3 a 1) b book()", arranged());
        }
        try {
            project.moveEvidenceTo("unknown", null, 0);
            fail();
        } catch(final IllegalArgumentException ex) {
            assertEquals("other(2 3 a 1) b book()", arranged());
        }
    }

    /** The list keeps its selection if only what changed is told. */
    @Test
    public void unchangedEvidenceIsLeftAlone() throws SQLException {
        withBook();
        final List<String> events = new ArrayList<>();
        project.getEvidence().addListDataListener(new javax.swing.event.ListDataListener() {
            @Override
            public void intervalAdded(final javax.swing.event.ListDataEvent e) {
                events.add("+" + e.getIndex0());
            }
            @Override
            public void intervalRemoved(final javax.swing.event.ListDataEvent e) {
                events.add("-" + e.getIndex0());
            }
            @Override
            public void contentsChanged(final javax.swing.event.ListDataEvent e) {
                events.add("=" + e.getIndex0());
            }
        });
        project.moveEvidence(ids("a"), true); //already first
        assertEquals(Collections.<String>emptyList(), events);
        project.moveEvidence(ids("2"), true);
        project.takeOut(ids("3"));
        assertEquals(Arrays.asList("=1", "=1", "+2"), events);
    }

    @Rule
    public final TemporaryFolder temporary = new TemporaryFolder();

    @Test
    public void isOpenedAgainToLookAtItAndToEditIt() throws Exception {
        final DatabaseFiles files = DatabaseFiles.inNewFolder(new File(temporary.getRoot(), "Huber"));
        project.open(AhnungDatabase.create(files));
        project.addEvidence(evidence("a", person(1, "Paul")));
        final List<String> events = new ArrayList<>();
        project.addPropertyChangeListener(e -> events.add(e.getPropertyName() + " " + e.getNewValue()));

        project.reopen(true);
        assertTrue(project.isViewing());
        assertEquals("the same database", Arrays.asList("viewing true"), events);
        assertEquals(Arrays.asList("a"), names());
        assertEquals("from the one open now", 1, page(project.getEvidence(), 0).getImage().read().getLength());
        final Page page = page(project.getEvidence(), 0);
        final Schema schema = Schema.parse("", "type Person { Text forename }");
        for(final Storing.Change change : Arrays.<Storing.Change>asList(
                () -> project.addEvidence(evidence("b")),
                () -> project.addEvidence(document("book", Collections.<Page>emptyList())),
                () -> project.setPage(page.withNote("changed"), null),
                () -> project.setNote(new InstanceKey(page.getId(), 1), "changed"),
                () -> project.setSchema(schema),
                () -> project.combine(new Document(Collections.singletonList(page))),
                () -> project.removeEvidence(Collections.singleton(page.getId())))) {
            try {
                change.run();
                fail("changed");
            } catch(final SQLException ex) {
                assertEquals(Collections.singletonList(page), project.getEvidence());
                assertEquals(Schema.EMPTY, project.getSchema());
            }
        }

        //someone else has it: it stays as it was
        final File lock = new File(files.getFolder(), "Huber.lck"), inside = new File(lock, "in use");
        assertTrue(inside.mkdirs()); //can't be replaced
        try {
            project.reopen(false);
            fail("open twice");
        } catch(final java.io.IOException ex) {
            assertTrue(ex.getMessage(), ex.getMessage().contains("already open"));
        }
        assertTrue(project.isViewing());
        assertEquals(1, stored().getEvidence().size());
        assertTrue(inside.delete() && lock.delete());

        //a window fails to show it: it's open nevertheless, and only once
        final java.beans.PropertyChangeListener failing = e -> {
            throw new IllegalStateException("window");
        };
        project.addPropertyChangeListener(failing);
        try {
            project.reopen(false);
            fail("shown");
        } catch(final IllegalStateException ex) {
            assertFalse(project.isViewing());
        }
        project.removePropertyChangeListener(failing);
        project.reopen(true);
        assertFalse("closed", lock.exists());
        assertTrue(project.isViewing());

        project.reopen(false);
        assertFalse(project.isViewing());
        project.addEvidence(evidence("b"));
        assertEquals(Arrays.asList("a", "b"), names(stored().getEvidence()));
        assertEquals(Arrays.asList("viewing true", "viewing false"), events.subList(0, 2));

        //its files are gone: nothing is left to work on
        project.reopen(true);
        for(final File file : files.getFolder().listFiles()) {
            file.delete();
        }
        try {
            project.reopen(true);
            fail("nothing there");
        } catch(final java.io.IOException ex) {
            assertNull(project.getDatabase());
            assertFalse(project.isViewing());
            assertEquals(0, project.getEvidence().size());
        }
    }
}
