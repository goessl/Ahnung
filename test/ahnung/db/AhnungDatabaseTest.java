package ahnung.db;

import ahnung.evidence.Document;
import ahnung.evidence.Evidence;
import ahnung.evidence.Image;
import ahnung.evidence.Instance;
import ahnung.evidence.Page;
import ahnung.evidence.PageInk;
import ahnung.evidence.Reference;
import ahnung.evidence.Snippet;
import ahnung.graph.Decision;
import ahnung.graph.InstanceKey;
import ahnung.ink.Bitmap;
import ahnung.ink.Ink;
import ahnung.schema.Renaming;
import ahnung.schema.Schema;
import ahnung.schema.SchemaChange;
import ahnung.schema.SchemaException;
import ahnung.schema.SchemaMigration;
import betterswing.blobs.ImmutableBlob;
import betterswing.blobs.ImmutableFileBlob;
import java.io.IOException;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import java.io.File;
import static ahnung.evidence.Titles.named;
import static org.junit.Assert.*;



public class AhnungDatabaseTest {

    private static final AtomicInteger DATABASES = new AtomicInteger();
    private static final List<Decision> NONE = Collections.emptyList();

    private Connection connection;
    private AhnungDatabase database;



    /** @param <V> String for evidence, Object for objects: they have references too */
    @SuppressWarnings("unchecked")
    static <V> Map<String, V> values(final Object... pairs) {
        final Map<String, V> map = new LinkedHashMap<>();
        for(int i=0; i<pairs.length; i+=2) {
            map.put((String)pairs[i], (V)pairs[i+1]);
        }
        return map;
    }

    /** Paul, born 2000 in Graz; objects deliberately not in id order. */
    static Page certificate() {
        return new Page(new ImmutableFileBlob("Geburtsurkunde.jpg", new byte[]{1, 2, 3}))
                .withSnippet(new Snippet(Arrays.asList(
                        new Instance(3, "Person", values("forename", "Paul", "surname", "Huber",
                                "birth", new Reference(1))),
                        new Instance(1, "Event", values("timestamp", "2000",
                                "location", new Reference(7))),
                        new Instance(7, "Location", values("name", "Graz")))));
    }

    /** @return evidence that is a page on its own */
    private static Page page(final List<Evidence> evidence, final int index) {
        return (Page)evidence.get(index);
    }

    private void execute(final String sql) throws SQLException {
        try(final Statement statement = connection.createStatement()) {
            statement.executeUpdate(sql);
        }
    }

    private int count(final String table) throws SQLException {
        try(final Statement statement = connection.createStatement();
            final ResultSet result = statement.executeQuery("SELECT COUNT(*) FROM " + table)) {
            result.next();
            return result.getInt(1);
        }
    }

    @Rule
    public final TemporaryFolder temporary = new TemporaryFolder();

    @Before
    public void setUp() throws SQLException {
        connection = DriverManager.getConnection(
                "jdbc:hsqldb:mem:ahnung" + DATABASES.incrementAndGet(), "SA", "");
        database = new AhnungDatabase(connection, "test");
    }

    @After
    public void tearDown() throws SQLException {
        if(!connection.isClosed()) {
            execute("SHUTDOWN");
            connection.close();
        }
    }



    static Page churchRecord() {
        return certificate().withType("ChurchRecord", values(
                "page", "12", "repository", "Diözesanarchiv Graz", "parish", "St. Andrä"));
    }

    /** Stores a schema with ChurchRecord evidence. */
    private void withChurchRecords() throws SQLException {
        try {
            database.replaceSchema(Schema.parse("type ChurchRecord { Text repository, Text parish, "
                    + "Text book, Text page, Text entry }", "type Person { Text forename }"),
                    Collections.<Evidence>emptyList(), Collections.<Evidence>emptyList(), NONE);
        } catch(final SchemaException ex) {
            throw new AssertionError(ex);
        }
    }

    @Test
    public void typeAndValuesRoundTrip() throws SQLException {
        withChurchRecords();
        final Page church = database.insert(churchRecord(), 0);
        final Page plain = database.insert(certificate(), 1);
        assertEquals("ChurchRecord", church.getType());
        assertEquals(churchRecord().getValues(), church.getValues());
        assertEquals(Arrays.asList(church, plain), database.load().getEvidence());
        assertEquals("with the other's file name", 4, count("evidence_value"));
        assertEquals("in attribute order", Arrays.asList("repository", "parish", "page"), new ArrayList<>(
                database.load().getEvidence().get(0).getValues().keySet()));

        final Page changed = church.withType("ChurchRecord", values(
                "repository", "Diözesanarchiv Graz", "parish", "St. Andrä", "page", "13", "entry", "4"));
        database.update(church, changed, NONE);
        assertEquals(changed, database.load().getEvidence().get(0));
        assertEquals(5, count("evidence_value"));

        final Page untyped = changed.withType(null, Collections.emptyMap());
        database.update(changed, untyped, NONE);
        assertNull(database.load().getEvidence().get(0).getType());
        assertEquals(1, count("evidence_value"));
        assertEquals("objects untouched", 3, page(database.load().getEvidence(), 0).getSnippet().size());

        database.arrange(Arrays.asList(plain, changed), Collections.singletonList(changed));
        database.update(untyped, changed, NONE);
        database.arrange(Collections.singletonList(changed), Collections.<Evidence>emptyList());
        assertEquals("gone with their evidence", 0, count("evidence_value"));
    }

    @Test
    public void schemaChanges() throws SQLException, SchemaException {
        withChurchRecords();
        final Page church = database.insert(churchRecord(), 0);
        final Schema schema = Schema.parse("type Letter { Text sender, Text written }",
                "type Person { Text surname }");
        final List<Evidence> old = database.load().getEvidence();
        final List<Evidence> migrated = SchemaMigration.apply(schema, old);
        assertNull("ChurchRecord is gone", migrated.get(0).getType());
        database.replaceSchema(schema, old, migrated, NONE);
        assertEquals("its values stay", 3, count("evidence_value"));

        final Page letter = database.insert(certificate().withType("Letter",
                values("sender", "Maria", "written", "1890")), 1);
        final AhnungDatabase.Content content = database.load();
        assertEquals(schema, content.getSchema());
        assertEquals(Arrays.asList(church.withType(null, church.getValues()), letter), content.getEvidence());
        assertEquals("1890", content.getEvidence().get(1).getValues().get("written"));
        assertTrue(content.getWarnings().isEmpty());
    }

    @Test
    public void evidenceHasValuesItsTypeHasntGot() throws SQLException {
        withChurchRecords();
        final Map<String, String> own = new LinkedHashMap<>(churchRecord().getValues());
        own.put("archive", "Graz");
        final Page stored = database.insert(churchRecord().withType("ChurchRecord", own), 0);
        AhnungDatabase.Content content = database.load();
        assertEquals(stored, content.getEvidence().get(0));
        assertEquals("its own after the type's", Arrays.asList("repository", "parish", "page", "archive"),
                new ArrayList<>(content.getEvidence().get(0).getValues().keySet()));
        assertTrue(content.getWarnings().isEmpty());

        execute("UPDATE evidence SET type_name = 'Will' WHERE id = " + stored.getId());
        content = database.load();
        assertNull("the schema hasn't got Will", content.getEvidence().get(0).getType());
        assertEquals(own, content.getEvidence().get(0).getValues());
        assertEquals(content.getWarnings().toString(), 1, content.getWarnings().size());

        final Page untyped = stored.withType(null, values("note", "torn"));
        database.update(stored, untyped, NONE);
        content = database.load();
        assertEquals("without a type too", untyped, content.getEvidence().get(0));
        assertTrue(content.getWarnings().isEmpty());
        assertEquals(1, count("evidence_value"));
    }

    @Test
    public void itsOwnValuesHaveAnOrder() throws SQLException {
        final Map<String, String> own = values("signature", "7", "archive", "Graz", "note", "torn",
                "condition", "good", "photographer", "Maria", "volume", "2");
        database.insert(certificate().withType(null, own), 0);
        final Page stored = (Page)database.load().getEvidence().get(0);
        assertEquals("as entered", new ArrayList<>(own.keySet()), new ArrayList<>(stored.getValues().keySet()));
        own.remove("archive");
        own.put("archive", "Wien");
        database.update(stored, stored.withType(null, own), NONE);
        assertEquals("now the last one", new ArrayList<>(own.keySet()),
                new ArrayList<>(database.load().getEvidence().get(0).getValues().keySet()));
    }

    /** Databases of older versions have numbers and dates: they mustn't be missing without a word. */
    @Test
    public void valuesThatAreNoTextAreAnError() throws SQLException {
        database.insert(certificate().withType(null, values("page", "12")), 0);
        execute("ALTER TABLE evidence_value ALTER COLUMN text_value SET NULL");
        execute("UPDATE evidence_value SET text_value = NULL");
        try {
            database.load();
            fail("a value without text");
        } catch(final SQLException ex) {
            assertTrue(ex.getMessage(), ex.getMessage().contains("page of evidence"));
        }
    }

    @Test
    public void databasesOfOlderVersionsAreRefused() throws SQLException {
        database.insert(certificate(), 0);
        execute("ALTER TABLE evidence_value DROP COLUMN ordinal");
        assertLoadFails("The database is from an older version of Ahnung.");
    }

    @Test
    public void newDatabaseHasNoTypes() throws SQLException {
        final AhnungDatabase.Content content = database.load();
        assertEquals(Schema.EMPTY, content.getSchema());
        assertTrue(content.getSchema().isEmpty());
        assertTrue(content.getEvidence().isEmpty());
        assertTrue(content.getWarnings().isEmpty());
        assertEquals(1, count("ahnung_schema"));
    }

    @Test
    public void reopeningKeepsEverything() throws SQLException, IOException {
        final Page stored = database.insert(certificate(), 0);
        final AhnungDatabase again = new AhnungDatabase(connection, "again");
        assertEquals(1, count("ahnung_schema"));
        final Page loaded = page(again.load().getEvidence(), 0);
        //images of another store are other images, with the same bytes
        assertEquals(stored.withImage(Image.NONE), loaded.withImage(Image.NONE));
        assertEquals(stored.getImage().read(), loaded.getImage().read());
    }

    @Test
    public void roundTrip() throws SQLException, IOException {
        final Page certificate = certificate();
        final Page first = database.insert(certificate, 0);
        assertNotEquals(certificate.getId(), first.getId());
        assertEquals(certificate.getValues(), first.getValues());
        assertTrue("read when needed", first.getImage().isStored());
        assertEquals(certificate.getImage().read(), first.getImage().read());
        assertEquals(certificate.getSnippet(), first.getSnippet());
        final Page unnamed = database.insert(new Page(new ImmutableFileBlob()), 1);
        assertNotEquals(first.getId(), unnamed.getId());

        final AhnungDatabase.Content content = database.load();
        assertEquals(Arrays.asList(first, unnamed), content.getEvidence());
        assertTrue(content.getWarnings().isEmpty());
        //object order is the stored one, not the id order
        assertEquals(3, page(content.getEvidence(), 0).getSnippet().getInstances().get(0).getId());
    }

    @Test
    public void tablesArePlainSql() throws SQLException {
        final Page stored = database.insert(certificate(), 0);
        try(final Statement statement = connection.createStatement();
            final ResultSet result = statement.executeQuery(
                    "SELECT n.text_value, i.id, i.type_name, v.attribute, v.text_value, v.reference"
                  + " FROM evidence e JOIN evidence_value n ON n.evidence = e.id AND n.attribute = 'filename'"
                  + " JOIN instance i ON i.evidence = e.id"
                  + " JOIN instance_value v ON v.evidence = i.evidence AND v.instance = i.id"
                  + " WHERE e.id = " + stored.getId()
                  + " ORDER BY i.ordinal, v.attribute")) {
            final StringBuilder rows = new StringBuilder();
            while(result.next()) {
                rows.append(result.getString(1)).append(" #").append(result.getInt(2)).append(' ')
                    .append(result.getString(3)).append('.').append(result.getString(4)).append('=')
                    .append(result.getString(5)).append('|').append(result.getObject(6)).append('\n');
            }
            assertEquals("Geburtsurkunde.jpg #3 Person.birth=null|1\n"
                       + "Geburtsurkunde.jpg #3 Person.forename=Paul|null\n"
                       + "Geburtsurkunde.jpg #3 Person.surname=Huber|null\n"
                       + "Geburtsurkunde.jpg #1 Event.location=null|7\n"
                       + "Geburtsurkunde.jpg #1 Event.timestamp=2000|null\n"
                       + "Geburtsurkunde.jpg #7 Location.name=Graz|null\n", rows.toString());
        }
    }

    @Test
    public void updateWritesOnlyChanges() throws SQLException, IOException {
        final Page stored = database.insert(certificate(), 0);
        //the image column is never read for a rename
        final Page renamed = named(stored, "renamed.jpg");
        assertSame(renamed, database.update(stored, renamed, NONE));
        assertEquals(Collections.singletonList(renamed), database.load().getEvidence());

        final ImmutableBlob nine = new ImmutableBlob(new byte[]{9});
        final Page reimaged = database.update(renamed,
                named(renamed, "new.png").withImage(Image.of(nine)), NONE);
        assertTrue("read when needed", reimaged.getImage().isStored());
        assertEquals(nine, reimaged.getImage().read());
        final Page redescribed = reimaged.withSnippet(new Snippet(Collections.singletonList(
                new Instance(1, "Location", values("name", "Wien")))));
        database.update(reimaged, redescribed, NONE);
        assertEquals(Collections.singletonList(redescribed), database.load().getEvidence());
        assertEquals(1, count("instance"));
        assertEquals(1, count("instance_value"));
    }

    @Test
    public void failedUpdateChangesNothing() throws SQLException {
        final Page stored = database.insert(certificate(), 0);
        final Page dangling = stored.withSnippet(new Snippet(Collections.singletonList(
                new Instance(1, "Event", values("location", new Reference(99))))));
        try {
            database.update(stored, dangling, NONE);
            fail("a reference to a missing object");
        } catch(final SQLException ex) {
            assertTrue(ex.getSQLState(), ex.getSQLState().startsWith("23"));
        }
        assertEquals(Collections.singletonList(stored), database.load().getEvidence());
        assertTrue(connection.getAutoCommit());
    }

    @Test
    public void removeCascadesAndKeepsOrder() throws SQLException {
        final Page a = database.insert(certificate(), 0);
        final Page b = database.insert(certificate(), 1);
        final Page c = database.insert(certificate(), 2);
        database.arrange(Arrays.asList(a, b, c), Arrays.asList(a, c));
        assertEquals(Arrays.asList(a, c), database.load().getEvidence());
        assertEquals(6, count("instance"));
        assertEquals(12, count("instance_value"));
    }

    @Test
    public void reorder() throws SQLException {
        final Page a = database.insert(certificate(), 0);
        final Page b = database.insert(new Page(new ImmutableFileBlob("b", new byte[0])), 1);
        database.arrange(Arrays.asList(a, b), Arrays.asList(b, a));
        assertEquals(Arrays.asList(b, a), database.load().getEvidence());
    }

    @Test
    public void replaceSchemaDropsWhatDoesntFit() throws SQLException, SchemaException {
        final Page stored = database.insert(certificate(), 0);
        final Schema schema = Schema.parse("type Person { Text forename }");
        final Page migrated = stored.withSnippet(new Snippet(Collections.singletonList(
                new Instance(3, "Person", values("forename", "Paul")))));
        database.replaceSchema(schema, Collections.singletonList(stored),
                Collections.singletonList(migrated), NONE);
        final AhnungDatabase.Content content = database.load();
        assertEquals(schema, content.getSchema());
        assertEquals(Collections.singletonList(migrated), content.getEvidence());
        assertEquals(1, count("instance_value"));
    }

    @Test
    public void constraintsKeepValuesSound() throws SQLException {
        final Page stored = database.insert(certificate(), 0);
        final String value = "INSERT INTO instance_value"
                + " (evidence, instance, attribute, ordinal, text_value, reference) VALUES (";
        final List<String> invalid = Arrays.asList(
                //two values at once
                value + stored.getId() + ", 7, 'x', 0, 'a', 7)",
                //no value
                value + stored.getId() + ", 7, 'x', 0, NULL, NULL)",
                //reference into another evidence's objects
                value + stored.getId() + ", 7, 'x', 0, NULL, 2)",
                //second schema row
                "INSERT INTO ahnung_schema VALUES (1, '', 'type X { }')",
                //evidence value of no evidence, without value
                "INSERT INTO evidence_value VALUES (999, 'page', 0, '1')",
                "INSERT INTO evidence_value VALUES (" + stored.getId() + ", 'page', 0, NULL)");
        for(final String sql : invalid) {
            try {
                execute(sql);
                fail(sql);
            } catch(final SQLException ex) {
                assertTrue(sql + ": " + ex.getSQLState(), ex.getSQLState().startsWith("23"));
            }
        }
    }

    @Test
    public void objectsOfAnyTypeWithAnyAttributes() throws SQLException {
        final Page stored = database.insert(certificate(), 0);
        execute("INSERT INTO instance (evidence, id, ordinal, type_name) VALUES (" + stored.getId() + ", 8, 3, 'Dragon')");
        execute("INSERT INTO instance_value (evidence, instance, attribute, ordinal, text_value) VALUES ("
                + stored.getId() + ", 7, 'population', 1, '300000')");
        final AhnungDatabase.Content content = database.load();
        assertTrue(content.getWarnings().toString(), content.getWarnings().isEmpty());
        final Snippet snippet = page(content.getEvidence(), 0).getSnippet();
        assertEquals("Dragon", snippet.getInstance(8).getType());
        assertEquals("300000", snippet.getInstance(7).get("population"));
        assertEquals("Graz", snippet.getInstance(7).get("name"));
    }

    @Test
    public void attributesKeepTheirOrder() throws SQLException {
        final Map<String, Object> values = values("zodiac", "Leo", "forename", "Paul",
                "baptism", "1850", "alias", "Pauli");
        final Page stored = database.insert(new Page(new ImmutableFileBlob("o", new byte[0]))
                .withSnippet(new Snippet(Collections.singletonList(new Instance(1, "Person", values)))), 0);
        assertEquals(new ArrayList<>(values.keySet()), new ArrayList<>(page(database.load().getEvidence(), 0)
                .getSnippet().getInstance(1).getValues().keySet()));
        assertEquals(stored, database.load().getEvidence().get(0));
    }

    @Test
    public void invalidStoredSchemaIsAnError() throws SQLException {
        for(final String column : new String[]{"object_types", "evidence_types"}) {
            execute("UPDATE ahnung_schema SET " + column + " = 'type {'");
            try {
                database.load();
                fail("invalid " + column);
            } catch(final SQLException ex) {
                assertTrue(ex.getMessage(), ex.getMessage().contains("schema"));
            }
            execute("UPDATE ahnung_schema SET evidence_types = '', object_types = ''");
        }
    }

    private static Decision decision(final Decision.Kind kind, final Page a, final int ia,
                                     final Page b, final int ib) {
        return new Decision(kind, new InstanceKey(a.getId(), ia), new InstanceKey(b.getId(), ib));
    }

    @Test
    public void decisionsRoundTrip() throws SQLException {
        final Page a = database.insert(certificate(), 0);
        final Page b = database.insert(certificate(), 1);
        final Decision same = decision(Decision.Kind.SAME, a, 3, b, 3);
        final Decision distinct = decision(Decision.Kind.DISTINCT, a, 7, b, 7);
        database.changeDecisions(NONE, Arrays.asList(same, distinct));
        assertEquals(Arrays.asList(same, distinct), database.load().getDecisions());

        //changing the kind of a pair: withdraw, then add
        final Decision same7 = decision(Decision.Kind.SAME, a, 7, b, 7);
        database.changeDecisions(Collections.singletonList(distinct), Collections.singletonList(same7));
        assertEquals(Arrays.asList(same, same7), database.load().getDecisions());
        assertEquals(2, count("decision"));

        final Decision noted = same.withNote("Both were weavers.\nSee the marriage");
        assertNotEquals(same, noted);
        database.changeDecisions(Collections.singletonList(same), Collections.singletonList(noted));
        assertEquals(Arrays.asList(noted, same7), database.load().getDecisions());
    }

    @Test
    public void decisionsNeedTheirObjects() throws SQLException {
        final Page a = database.insert(certificate(), 0);
        final Page b = database.insert(certificate(), 1);
        final List<Decision> invalid = Arrays.asList(
                decision(Decision.Kind.SAME, a, 3, b, 99), //no such object
                decision(Decision.Kind.SAME, a, 3, b, 3)); //fine, but rolled back with the first
        try {
            database.changeDecisions(NONE, invalid);
            fail("unknown object");
        } catch(final SQLException ex) {
            assertTrue(ex.getSQLState(), ex.getSQLState().startsWith("23"));
        }
        assertEquals(0, count("decision"));
        for(final String sql : Arrays.asList(
                "INSERT INTO decision VALUES ('maybe', " + a.getId() + ", 3, " + b.getId() + ", 3, NULL)",
                "INSERT INTO decision VALUES ('same', " + a.getId() + ", 3, " + a.getId() + ", 3, NULL)")) {
            try {
                execute(sql);
                fail(sql);
            } catch(final SQLException ex) {
                assertTrue(sql + ": " + ex.getSQLState(), ex.getSQLState().startsWith("23"));
            }
        }
    }

    @Test
    public void decisionsGoWithTheirObjects() throws SQLException {
        final Page a = database.insert(certificate(), 0);
        final Page b = database.insert(certificate(), 1);
        final Page c = database.insert(certificate(), 2);
        final Decision ab = decision(Decision.Kind.SAME, a, 3, b, 3);
        final Decision bc = decision(Decision.Kind.DISTINCT, b, 1, c, 1);
        final Decision ac = decision(Decision.Kind.SAME, a, 7, c, 7);
        database.changeDecisions(NONE, Arrays.asList(ab, bc, ac));

        //editing b without telling about its decisions loses them...
        final Page b2 = b.withSnippet(b.getSnippet().renumbered());
        database.update(b, b2, NONE);
        assertEquals(Collections.singletonList(ac), database.load().getDecisions());
        //...the caller passes them, following the new ids (#3 -> #1, #1 -> #2)
        database.changeDecisions(NONE, Arrays.asList(
                decision(Decision.Kind.SAME, a, 3, b2, 1), decision(Decision.Kind.DISTINCT, b2, 2, c, 1)));
        final Page b3 = named(b2, "renamed");
        database.update(b2, b3, NONE); //objects unchanged: decisions untouched
        assertEquals(3, count("decision"));
        final Page b4 = b3.withSnippet(new Snippet(Arrays.asList( //the location removed
                b3.getSnippet().getInstances().get(0),
                new Instance(2, "Event", values("timestamp", "2000")))));
        final List<Decision> after = Arrays.asList(ac, decision(Decision.Kind.SAME, a, 3, b4, 1),
                decision(Decision.Kind.DISTINCT, b4, 2, c, 1));
        database.update(b3, b4, after);
        assertEquals(new java.util.HashSet<>(after), new java.util.HashSet<>(database.load().getDecisions()));

        //removing evidence takes its decisions along
        database.arrange(Arrays.asList(a, b4, c), Arrays.asList(a, b4));
        assertEquals(Collections.singletonList(decision(Decision.Kind.SAME, a, 3, b4, 1)),
                database.load().getDecisions());
    }

    @Test
    public void schemaChangeKeepsDecisionsOfKeptObjects() throws SQLException, SchemaException {
        final Page a = database.insert(certificate(), 0);
        final Page b = database.insert(certificate(), 1);
        final Decision persons = decision(Decision.Kind.SAME, a, 3, b, 3);
        final Decision locations = decision(Decision.Kind.DISTINCT, a, 7, b, 7);
        database.changeDecisions(NONE, Arrays.asList(persons, locations));
        final Schema schema = Schema.parse("type Person { Text forename }");
        final List<Evidence> old = Arrays.asList(a, b);
        final List<Evidence> migrated = Arrays.asList(
                a.withSnippet(new Snippet(Collections.singletonList(new Instance(3, "Person", values("forename", "Paul"))))),
                b.withSnippet(new Snippet(Collections.singletonList(new Instance(3, "Person", values("forename", "Paul"))))));
        database.replaceSchema(schema, old, migrated, Collections.singletonList(persons));
        assertEquals(Collections.singletonList(persons), database.load().getDecisions());
    }

    @Test
    public void decisionsAboutObjectsOfAnyType() throws SQLException {
        final Page a = database.insert(certificate(), 0);
        final Page b = database.insert(certificate(), 1);
        execute("INSERT INTO instance (evidence, id, ordinal, type_name) VALUES (" + a.getId() + ", 8, 3, 'Dragon')");
        execute("INSERT INTO instance (evidence, id, ordinal, type_name) VALUES (" + b.getId() + ", 8, 3, 'Dragon')");
        execute("INSERT INTO decision VALUES ('same', " + a.getId() + ", 8, " + b.getId() + ", 8, NULL)");
        final AhnungDatabase.Content content = database.load();
        assertEquals(Collections.singletonList(decision(Decision.Kind.SAME, a, 8, b, 8)),
                content.getDecisions());
        assertTrue(content.getWarnings().toString(), content.getWarnings().isEmpty());
    }

    @Test
    public void aNewDatabaseIsStoredInItsOwnFolder() throws Exception {
        final File folder = new File(temporary.getRoot(), "St. Georgen & Söhne");
        final DatabaseFiles files = DatabaseFiles.inNewFolder(folder);
        try(final AhnungDatabase created = AhnungDatabase.create(files)) {
            assertEquals("St. Georgen & Söhne", created.getName());
            created.insert(certificate(), 0);
        }
        assertArrayEquals("nothing beside it", new String[]{folder.getName()}, temporary.getRoot().list());
        for(final String name : folder.list()) {
            assertTrue(name, name.startsWith("St. Georgen & Söhne."));
        }
        assertEquals(files, DatabaseFiles.find(folder));
        try(final AhnungDatabase opened = AhnungDatabase.open(DatabaseFiles.find(folder))) {
            assertEquals(1, opened.load().getEvidence().size());
        }
        try {
            AhnungDatabase.create(files);
            fail("exists");
        } catch(final IOException ex) {
            assertTrue(ex.getMessage(), ex.getMessage().contains(files.getFolder().getPath()));
        }
    }

    @Test
    public void openingDoesntCreateAnything() throws Exception {
        final File folder = temporary.newFolder("empty");
        try {
            AhnungDatabase.open(DatabaseFiles.inNewFolder(folder));
            fail();
        } catch(final IOException ex) {
            assertEquals(0, folder.list().length);
        }
    }

    /** Other programs use HSQLDB too: theirs isn't touched. */
    @Test
    public void theDatabaseOfAnotherProgramIsRefused() throws Exception {
        final File folder = temporary.newFolder("Shop");
        try(final Connection other = DriverManager.getConnection(
                "jdbc:hsqldb:file:" + new File(folder, "Shop").getPath() + ";shutdown=true", "SA", "");
            final Statement statement = other.createStatement()) {
            statement.execute("CREATE TABLE customer (id INT PRIMARY KEY)");
        }
        for(final boolean viewing : new boolean[]{true, false}) {
            try {
                (viewing ? AhnungDatabase.view(DatabaseFiles.find(folder)) : AhnungDatabase.open(DatabaseFiles.find(folder))).close();
                fail("opened");
            } catch(final SQLException ex) {
                assertEquals("It isn't a database of Ahnung.", ex.getMessage());
            }
        }
        final String script = new String(Files.readAllBytes(new File(folder, "Shop.script").toPath()), "UTF-8");
        assertTrue(script, script.contains("CUSTOMER") && !script.contains("EVIDENCE"));
        assertFalse("closed again", new File(folder, "Shop.lck").exists());
    }

    /** As if the program was killed right after it: only what's in the files counts. */
    @Test
    public void whatIsStoredIsInTheFilesAtOnce() throws Exception {
        final DatabaseFiles files = DatabaseFiles.inNewFolder(new File(temporary.getRoot(), "Huber"));
        final File copy = temporary.newFolder("copy");
        try(final AhnungDatabase opened = AhnungDatabase.create(files)) {
            opened.insert(withInk(), 0);
            for(final File file : files.getFolder().listFiles()) {
                if(!file.getName().endsWith(".lck")) {
                    Files.copy(file.toPath(), new File(copy, file.getName()).toPath());
                }
            }
        }
        try(final AhnungDatabase killed = AhnungDatabase.open(DatabaseFiles.find(copy))) {
            final Page page = page(killed.load().getEvidence(), 0);
            assertEquals(withInk().getSnippet(), page.getSnippet());
            assertEquals(3, page.getImage().read().getLength());
        }
    }

    /** Ink is written again with every change of its page. */
    @Test
    public void theFilesDontGrowWithEveryChange() throws Exception {
        final DatabaseFiles files = DatabaseFiles.inNewFolder(new File(temporary.getRoot(), "Huber"));
        final File images = new File(files.getFolder(), "Huber.lobs");
        try(final AhnungDatabase opened = AhnungDatabase.create(files)) {
            Page page = opened.insert(withInk(), 0);
            final long size = images.length();
            for(int i=0; i<5; ++i) {
                final List<Instance> objects = new ArrayList<>(page.getSnippet().getInstances());
                objects.set(0, objects.get(0).withNote("changed " + i));
                page = opened.update(page, page.withSnippet(new Snippet(objects)), NONE);
            }
            assertEquals(size, images.length());
        }
    }

    /** HSQLDB opens a database only once in a program, for both or for none. */
    @Test
    public void itsNotOpenForBothInOneProgram() throws Exception {
        final DatabaseFiles files = DatabaseFiles.inNewFolder(new File(temporary.getRoot(), "Huber"));
        try(final AhnungDatabase editing = AhnungDatabase.create(files)) {
            try {
                AhnungDatabase.view(files).close();
                fail("could be changed");
            } catch(final IOException ex) {
                editing.insert(certificate(), 0);
            }
        }
        try(final AhnungDatabase viewing = AhnungDatabase.view(files)) {
            try {
                AhnungDatabase.open(files).close();
                fail("couldn't be changed");
            } catch(final IOException ex) {
                assertEquals(1, viewing.load().getEvidence().size());
            }
        }
    }

    @Test
    public void unusablePathsAreRefused() throws Exception {
        final File folder = new File(temporary.getRoot(), "Huber;Moser");
        try {
            AhnungDatabase.create(DatabaseFiles.inNewFolder(folder));
            fail();
        } catch(final IOException ex) {
            assertFalse(folder.exists());
        }
    }

    /** The certificate with the ink of Paul's forename and of the place. */
    static Page withInk() {
        final Bitmap word = new Bitmap(30, 8);
        word.set(2, 3, true);
        word.set(25, 6, true);
        final Bitmap place = new Bitmap(5, 5);
        place.set(4, 4, true);
        final List<Instance> instances = new ArrayList<>();
        for(final Instance instance : certificate().getSnippet().getInstances()) {
            final Map<String, Ink> ink = new LinkedHashMap<>();
            if(instance.getId() == 3) {
                ink.put("forename", Ink.of(word, 100, 40));
            } else if(instance.getId() == 7) {
                ink.put("name", Ink.of(place, 0, 0));
            }
            instances.add(new Instance(instance.getId(), instance.getType(), instance.getValues(), ink));
        }
        return certificate().withSnippet(new Snippet(instances));
    }

    @Test
    public void inkIsStoredWithItsValue() throws SQLException {
        final Page stored = database.insert(withInk(), 0);
        assertEquals(2, count("instance_ink"));
        final AhnungDatabase again = new AhnungDatabase(connection, "again");
        final Page loaded = page(again.load().getEvidence(), 0);
        assertEquals(stored.withImage(Image.NONE), loaded.withImage(Image.NONE));
        assertEquals(new java.awt.Rectangle(102, 43, 24, 4),
                loaded.getSnippet().getInstance(3).getInk().get("forename").getBounds());

        //ink without its value is left out, and goes with its objects
        final Map<String, Object> unnamed = new LinkedHashMap<>(stored.getSnippet().getInstance(3).getValues());
        unnamed.remove("forename");
        final List<Instance> instances = new ArrayList<>(stored.getSnippet().getInstances());
        instances.set(0, new Instance(3, "Person", unnamed, stored.getSnippet().getInstance(3).getInk()));
        final Page forgotten = database.update(stored, stored.withSnippet(new Snippet(instances)), NONE);
        assertEquals(1, count("instance_ink"));
        assertEquals(forgotten.withImage(Image.NONE), page(database.load().getEvidence(), 0).withImage(Image.NONE));
        database.arrange(Collections.singletonList(forgotten), Collections.<Evidence>emptyList());
        assertEquals(0, count("instance_ink"));
    }

    @Test
    public void inkIsPlainSqlToo() throws SQLException {
        database.insert(withInk(), 0);
        try {
            execute("INSERT INTO instance_ink (evidence, instance, attribute, x, y, png)"
                  + " SELECT evidence, instance, 'surname', -1, 0, png FROM instance_ink WHERE attribute = 'name'");
            fail("ink is in the image");
        } catch(final SQLException expected) {
        }
        try {
            execute("INSERT INTO instance_ink (evidence, instance, attribute, x, y, png)"
                  + " SELECT evidence, instance, 'religion', 0, 0, png FROM instance_ink WHERE attribute = 'name'");
            fail("ink needs its value");
        } catch(final SQLException expected) {
        }
        execute("UPDATE instance_ink SET png = X'0102'");
        try {
            database.load();
            fail("broken ink");
        } catch(final SQLException expected) {
            assertTrue(expected.getMessage(), expected.getMessage().contains("ink of"));
        }
    }

    private static Ink ink(final int x) {
        final Bitmap bitmap = new Bitmap(9, 5);
        bitmap.set(1, 2, true);
        bitmap.set(7, 4, true);
        return Ink.of(bitmap, x, 20);
    }

    @Test
    public void inkOfTheEvidenceItselfIsStored() throws SQLException {
        withChurchRecords();
        final Page plain = database.insert(withInk().withType("ChurchRecord", churchRecord().getValues()), 0);
        assertEquals(0, count("evidence_ink"));

        //only ink changed
        Page stored = database.update(plain, plain.withInk(Collections.singletonMap("page", ink(5))), NONE);
        assertEquals(1, count("evidence_ink"));
        assertEquals("the objects keep theirs", 2, count("instance_ink"));
        assertEquals(stored, database.load().getEvidence().get(0));
        assertEquals(new java.awt.Rectangle(6, 22, 7, 3),
                page(database.load().getEvidence(), 0).getInk().get("page").getBounds());

        //another value keeps it, none doesn't
        final Map<String, String> values = new LinkedHashMap<>(stored.getValues());
        values.put("page", "13");
        stored = database.update(stored, stored.withType("ChurchRecord", values), NONE);
        assertEquals(ink(5), page(database.load().getEvidence(), 0).getInk().get("page"));
        values.remove("page");
        stored = database.update(stored, stored.withType("ChurchRecord", values), NONE);
        assertEquals(0, count("evidence_ink"));
        assertEquals(stored, database.load().getEvidence().get(0));

        //new evidence has it at once, and it goes with the evidence
        final Page second = database.insert(churchRecord().withInk(Collections.singletonMap("parish", ink(0))), 1);
        assertEquals(Arrays.asList(stored, second), database.load().getEvidence());
        database.arrange(Arrays.asList(stored, second), Collections.<Evidence>emptyList());
        assertEquals(0, count("evidence_ink"));
    }

    @Test
    public void inkFollowsRenamedAttributes() throws SQLException, SchemaException {
        withChurchRecords();
        final Map<String, String> same = values("repository", "r", "parish", "p", "page", "12", "entry", "12");
        final Page stored = database.insert(certificate().withType("ChurchRecord", same)
                .withInk(Collections.singletonMap("page", ink(5))), 0);
        final Map<String, String> swapped = new LinkedHashMap<>();
        swapped.put("page", "entry");
        swapped.put("entry", "page");
        final Page renamed = new Renaming(Collections.<String, String>emptyMap(),
                Collections.singletonMap("ChurchRecord", swapped)).applyToType(stored);
        assertEquals("equal values, only the ink tells", stored.getValues(), renamed.getValues());
        assertEquals(Collections.singletonMap("entry", ink(5)), renamed.getInk());
        database.replaceSchema(database.load().getSchema(), Collections.singletonList(stored),
                Collections.singletonList(renamed), NONE);
        assertEquals(renamed.getInk(), page(database.load().getEvidence(), 0).getInk());
    }

    @Test
    public void inkOfTheEvidenceItselfIsPlainSqlToo() throws SQLException {
        withChurchRecords();
        database.insert(churchRecord().withInk(Collections.singletonMap("page", ink(5))), 0);
        for(final String wrong : Arrays.asList("'parish', -1", "'entry', 0")) { //outside, without value
            try {
                execute("INSERT INTO evidence_ink (evidence, attribute, x, y, png)"
                      + " SELECT evidence, " + wrong + ", 0, png FROM evidence_ink");
                fail(wrong);
            } catch(final SQLException expected) {
            }
        }
        execute("UPDATE evidence_ink SET png = X'0102'");
        try {
            database.load();
            fail("broken ink");
        } catch(final SQLException expected) {
            assertTrue(expected.getMessage(), expected.getMessage().contains("ink of page"));
        }
    }

    @Test
    public void notesAreStored() throws SQLException {
        final Page plain = certificate();
        final List<Instance> instances = new ArrayList<>(plain.getSnippet().getInstances());
        final Instance person = instances.get(0);
        instances.set(0, new Instance(person.getId(), person.getType(), person.getValues(), person.getInk(),
                "Two lines\nof \"any\" text"));
        final Page noted = plain.withNote("torn at the corner").withSnippet(new Snippet(instances));

        final Page stored = database.insert(noted, 0);
        Page loaded = page(database.load().getEvidence(), 0);
        assertEquals(stored, loaded);
        assertEquals("torn at the corner", loaded.getNote());
        assertEquals("Two lines\nof \"any\" text", loaded.getSnippet().getInstances().get(0).getNote());

        loaded = database.update(stored, stored.withNote(null).withSnippet(plain.getSnippet()), NONE);
        assertNull(loaded.getNote());
        assertEquals(loaded, database.load().getEvidence().get(0));
        assertEquals(0, count("evidence WHERE note IS NOT NULL"));
        assertEquals(0, count("instance WHERE note IS NOT NULL"));
    }

    private static Ink dot(final int x) {
        final Bitmap bitmap = new Bitmap(3, 3);
        bitmap.set(1, 1, true);
        return Ink.of(bitmap, x, 7);
    }

    /** A church book of a cover with its title, a page with objects and one without an image. */
    static Document book() {
        final Page cover = new Page(new ImmutableFileBlob("cover.jpg", new byte[]{7}));
        final Page baptism = churchRecord().withInk(Collections.singletonMap("page", dot(5))).withNote("torn");
        final Page lost = new Page("lost", Image.NONE, null, values("page", "14"), Snippet.EMPTY);
        return new Document(Arrays.asList(cover, baptism, lost))
                .withType("ChurchRecord", values("name", "Taufbuch", "repository", "Diözesanarchiv Graz", "parish", "St. Andrä",
                        "book", "Taufbuch 1820", "signature", "471"))
                .withPageInk(Collections.singletonMap("book", new PageInk(cover.getId(), dot(2))))
                .withNote("bound anew");
    }

    @Test
    public void documentsRoundTrip() throws SQLException, IOException {
        withChurchRecords();
        final Page before = database.insert(certificate(), 0);
        final Document stored = database.insert(book(), 1);
        final Page after = database.insert(certificate(), 2);
        assertEquals(Arrays.asList(before, stored, after), database.load().getEvidence());
        assertTrue(database.load().getWarnings().isEmpty());

        final Document book = book();
        assertEquals(book.getValues(), stored.getValues());
        assertEquals(book.getNote(), stored.getNote());
        assertEquals("the ink is on the stored page", new PageInk(stored.getPages().get(0).getId(), dot(2)),
                stored.getPageInk().get("book"));
        for(int i=0; i<3; ++i) {
            final Page page = book.getPages().get(i), storedPage = stored.getPages().get(i);
            assertNotEquals(page.getId(), storedPage.getId());
            assertEquals(page.withId("same").withImage(Image.NONE), storedPage.withId("same").withImage(Image.NONE));
            assertEquals(page.getImage().read(), storedPage.getImage().read());
        }
        assertTrue(stored.getPages().get(2).getImage().isNone());

        final AhnungDatabase again = new AhnungDatabase(connection, "again");
        final Document loaded = (Document)again.load().getEvidence().get(1);
        assertEquals(stored.withPages(page -> page.withImage(Image.NONE)),
                loaded.withPages(page -> page.withImage(Image.NONE)));
        assertEquals(1, (int)database.count().get(Stored.DOCUMENTS));
        assertEquals(5, (int)database.count().get(Stored.PAGES));

        final Document empty = database.insert(new Document(Collections.<Page>emptyList()), 3);
        assertEquals(empty, database.load().getEvidence().get(3));
    }

    @Test
    public void documentsAndTheirPagesAreUpdatedOnTheirOwn() throws SQLException {
        final Document stored = database.insert(book(), 0);
        final Page old = stored.getPages().get(1);
        final Page updated = old.withType("Letter", values("page", "13", "name", "Seite 12"))
                .withSnippet(new Snippet(Collections.singletonList(new Instance(1, "Person"))));
        database.update(old, updated, NONE);
        final Document changed = stored.withPages(page -> page==old ? updated.withType(null, updated.getValues()) : page);
        assertEquals("the schema hasn't got Letter", 2, database.load().getWarnings().size());
        assertTrue(database.load().getWarnings().toString(),
                database.load().getWarnings().contains("Taufbuch › Seite 12: the type Letter is gone, its values stay"));
        assertEquals(changed.withType(null, changed.getValues()), database.load().getEvidence().get(0));

        final Page last = changed.getPages().get(2);
        final Document described = changed.withNote(null)
                .withType(null, values("book", "Taufbuch 1821", "title", "II", "name", "Taufbuch II"))
                .withPageInk(Collections.singletonMap("title", new PageInk(last.getId(), dot(9))));
        arrange(changed, described);
        assertEquals(described, database.load().getEvidence().get(0));
        final Document moved = described.withPageInk(Collections.singletonMap("title",
                new PageInk(old.getId(), dot(9))));
        arrange(described, moved);
        assertEquals("the same ink on another page", moved, database.load().getEvidence().get(0));

        for(final Evidence wrong : Arrays.asList(
                moved.withPages(page -> page.getId().equals(old.getId()) ? named(page, "other") : page),
                moved.withPages(Collections.singletonList(certificate())), certificate())) {
            try {
                arrange(moved, wrong);
                fail("pages are stored and changed on their own");
            } catch(final IllegalArgumentException ex) {
                assertEquals(moved, database.load().getEvidence().get(0));
            }
        }
    }

    private void arrange(final Evidence old, final Evidence updated) throws SQLException {
        assertEquals(Collections.singletonList(updated),
                database.arrange(Collections.singletonList(old), Collections.singletonList(updated)));
    }

    @Test
    public void aDocumentIsRemovedWithItsPages() throws SQLException {
        final Page photograph = database.insert(certificate(), 0);
        final Document book = database.insert(book(), 1);
        final Page baptism = book.getPages().get(1);
        database.changeDecisions(NONE, Collections.singletonList(
                decision(Decision.Kind.SAME, photograph, 3, baptism, 3)));
        assertEquals(1, count("decision"));
        database.arrange(Arrays.asList(photograph, book), Collections.<Evidence>singletonList(photograph));
        assertEquals(Collections.<Evidence>singletonList(photograph), database.load().getEvidence());
        assertEquals(1, count("evidence"));
        assertEquals(3, count("instance"));
        assertEquals("the photograph's file name", 1, count("evidence_value"));
        for(final String table : Arrays.asList("evidence_ink", "decision")) {
            assertEquals(table, 0, count(table));
        }
    }

    @Test
    public void schemaChangesReachThePagesOfDocuments() throws Exception {
        withChurchRecords();
        final Page photograph = database.insert(certificate(), 0);
        final Document book = database.insert(book(), 1);
        final List<Decision> decisions = Collections.singletonList(
                decision(Decision.Kind.SAME, photograph, 3, book.getPages().get(1), 3));
        database.changeDecisions(NONE, decisions);
        final Map<String, String> attributes = new LinkedHashMap<>();
        attributes.put("book", "title");
        attributes.put("page", "number");
        final SchemaChange change = new SchemaChange(Schema.parse("type Register { Text repository, Text parish, "
                + "Text title, Text number }", "type Human { Text forename }"),
                new Renaming(Collections.singletonMap("ChurchRecord", "Register"),
                        Collections.singletonMap("ChurchRecord", attributes)),
                new Renaming(Collections.singletonMap("Person", "Human"),
                        Collections.<String, Map<String, String>>emptyMap()));
        final List<Evidence> old = database.load().getEvidence(), renamed = change.rename(old);
        database.replaceSchema(change.getSchema(), old, renamed, decisions);

        final AhnungDatabase.Content content = database.load();
        assertEquals(renamed, content.getEvidence());
        assertEquals(decisions, content.getDecisions());
        final Document changed = (Document)content.getEvidence().get(1);
        assertEquals("Register", changed.getType());
        assertEquals(book.getPageInk().get("book"), changed.getPageInk().get("title"));
        final Page page = changed.getPages().get(1);
        assertEquals("Register", page.getType());
        assertEquals("12", page.getValues().get("number"));
        assertEquals(dot(5), page.getInk().get("number"));
        assertEquals("Human", page.getSnippet().getInstance(3).getType());
    }

    /** Whatever would be left out without a word is refused. */
    @Test
    public void strayPagesAndInkAreTold() throws SQLException {
        final Page alone = database.insert(certificate(), 0);
        final Document book = database.insert(book(), 1);
        final String page = book.getPages().get(1).getId();
        execute("UPDATE evidence_ink SET page = " + alone.getId() + " WHERE evidence = " + book.getId());
        assertLoadFails("The ink of book of evidence " + book.getId());
        execute("UPDATE evidence_ink SET page = " + page + " WHERE evidence = " + book.getId());
        assertEquals(page, database.load().getEvidence().get(1).getPageInk().get("book").getPageId());
        execute("UPDATE evidence SET document = " + alone.getId() + " WHERE id = " + book.getPages().get(2).getId());
        assertLoadFails("Evidence " + alone.getId() + " has pages but is no document");
        for(final String sql : Arrays.asList("UPDATE evidence SET image = X'00' WHERE id = " + book.getId(),
                "UPDATE evidence SET document = " + alone.getId() + " WHERE id = " + book.getId(),
                "UPDATE evidence SET kind = 'book' WHERE id = " + book.getId())) {
            try {
                execute(sql);
                fail(sql);
            } catch(final SQLException ex) {
                assertTrue(ex.getMessage(), ex.getMessage().contains("check constraint"));
            }
        }
    }

    private void assertLoadFails(final String message) {
        try {
            database.load();
            fail(message);
        } catch(final SQLException ex) {
            assertTrue(ex.getMessage(), ex.getMessage().startsWith(message));
        }
    }

    @Test
    public void pagesAreCombinedMovedAndTakenOut() throws SQLException {
        withChurchRecords();
        final Page a = database.insert(certificate(), 0), b = database.insert(churchRecord(), 1);
        final Document stored = database.insert(book(), 2);
        final Page c = database.insert(certificate(), 3);
        final Page cover = stored.getPages().get(0), baptism = stored.getPages().get(1), lost = stored.getPages().get(2);
        final Decision decision = decision(Decision.Kind.SAME, a, 3, c, 3);
        database.changeDecisions(NONE, Collections.singletonList(decision));

        //c and a make a new document, b and the cover change places
        final Document album = new Document(Arrays.asList(c, a))
                .withType(null, values("title", "Album")).withNote("mine")
                .withPageInk(Collections.singletonMap("title", new PageInk(a.getId(), dot(4))));
        List<Evidence> old = Arrays.asList(a, b, stored, c);
        List<Evidence> now = database.arrange(old, Arrays.asList(cover,
                stored.withPages(Arrays.asList(lost, b, baptism)), album));
        assertEquals(now, database.load().getEvidence());
        final Document newAlbum = (Document)now.get(2);
        assertEquals(album.withId(newAlbum.getId()), newAlbum);
        assertTrue("it left with the cover", now.get(1).getPageInk().isEmpty());
        assertEquals("its values stay", stored.getValues(), now.get(1).getValues());
        assertEquals(Collections.singletonList(decision), database.load().getDecisions());

        //the album is dissolved, a deleted with the decision about it, and with the book its pages but one
        old = now;
        now = database.arrange(old, Arrays.asList(c, baptism, cover));
        assertEquals(Arrays.asList(c, baptism, cover), now);
        assertEquals(now, database.load().getEvidence());
        assertTrue(database.load().getDecisions().isEmpty());
        assertEquals(3, count("evidence"));
        assertEquals(baptism.getPageInk().size(), count("evidence_ink"));
    }

    @Test
    public void whatCantBeArrangedChangesNothing() throws SQLException {
        withChurchRecords();
        final Page a = database.insert(certificate(), 0);
        final Document book = database.insert(book(), 1);
        final List<Evidence> old = Arrays.asList(a, book);
        final Page first = book.getPages().get(0);
        for(final List<Evidence> wrong : Arrays.<List<Evidence>>asList(Arrays.asList(a, a, book),
                Arrays.asList(a, book, first), Arrays.asList(a, book, new Document(Arrays.asList(first))),
                Arrays.asList(a, certificate()), Arrays.asList(a.withNote("changed"), book),
                Arrays.asList(book, book))) {
            try {
                database.arrange(old, wrong);
                fail(wrong.toString());
            } catch(final IllegalArgumentException ex) {
                assertEquals(old, database.load().getEvidence());
            }
        }
    }

    @Test
    public void pagesAreAddedToDocuments() throws SQLException, IOException {
        withChurchRecords();
        final Document book = database.insert(book(), 0);
        final List<Page> added = database.insert(Arrays.asList(certificate(), churchRecord()), book, 3);
        final List<Page> pages = new ArrayList<>(book.getPages());
        pages.addAll(added);
        assertEquals(book.withPages(pages), database.load().getEvidence().get(0));
        final Document longer = book.withPages(pages);
        pages.addAll(1, database.insert(Arrays.asList(churchRecord(), certificate()), longer, 1));
        assertEquals("in between", book.withPages(pages), database.load().getEvidence().get(0));
        try {
            database.insert(Collections.singletonList(certificate()), longer, 6);
            fail();
        } catch(final IndexOutOfBoundsException ex) {
            assertEquals(book.withPages(pages), database.load().getEvidence().get(0));
        }
        assertEquals(certificate().getImage().read(), added.get(0).getImage().read());
        assertEquals(certificate().getSnippet(), added.get(0).getSnippet());
    }

    /** @return file name to content */
    private static Map<String, List<Byte>> contents(final File folder) throws IOException {
        final Map<String, List<Byte>> contents = new java.util.TreeMap<>();
        for(final File file : folder.listFiles()) {
            final List<Byte> bytes = new ArrayList<>();
            for(final byte b : java.nio.file.Files.readAllBytes(file.toPath())) {
                bytes.add(b);
            }
            contents.put(file.getName(), bytes);
        }
        return contents;
    }

    @Test
    public void lookingChangesNothing() throws Exception {
        final File folder = new File(temporary.getRoot(), "Huber");
        final DatabaseFiles files = DatabaseFiles.inNewFolder(folder);
        try(final AhnungDatabase created = AhnungDatabase.create(files)) {
            assertFalse(created.isReadOnly());
            assertEquals(files, created.getFiles());
            created.insert(certificate(), 0);
        }
        final Map<String, List<Byte>> before = contents(folder);
        try(final AhnungDatabase first = AhnungDatabase.view(files); final AhnungDatabase second = AhnungDatabase.view(files)) {
            assertTrue(first.isReadOnly() && second.isReadOnly());
            final List<Evidence> evidence = first.load().getEvidence();
            assertEquals(certificate().getSnippet(), page(evidence, 0).getSnippet());
            assertEquals(3, page(second.load().getEvidence(), 0).getImage().read().getLength());
            assertEquals(1, (int)first.count().get(Stored.PAGES));
            try {
                first.insert(certificate(), 1);
                fail("written");
            } catch(final SQLException ex) {
                assertEquals(evidence, first.load().getEvidence());
            }
            try {
                first.replaceSchema(Schema.parse("", "type Person { Text forename }"), evidence, evidence, NONE);
                fail("written");
            } catch(final SQLException ex) {
                assertEquals(Schema.EMPTY, first.load().getSchema());
            }
        }
        assertEquals(before, contents(folder));
    }
}
