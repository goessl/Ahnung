package ahnung.schema;

import ahnung.evidence.Document;
import ahnung.evidence.Evidence;
import ahnung.evidence.Instance;
import ahnung.evidence.Page;
import ahnung.evidence.Reference;
import ahnung.evidence.Snippet;
import ahnung.schema.SchemaEditor.AttributeDraft;
import ahnung.schema.SchemaEditor.TypeDraft;
import betterswing.blobs.ImmutableFileBlob;
import betterswing.editor.InvalidInputException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import static ahnung.evidence.Titles.named;
import static org.junit.Assert.*;



/** Usage, renaming and the schema editor that detects renames. */
public class SchemaEditorTest {

    /** @param <V> String for evidence, Object for objects: they have references too */
    @SuppressWarnings("unchecked")
    private static <V> Map<String, V> values(final Object... pairs) {
        final Map<String, V> values = new LinkedHashMap<>();
        for(int i=0; i<pairs.length; i+=2) {
            values.put((String)pairs[i], (V)pairs[i+1]);
        }
        return values;
    }

    private static Page evidence(final String name, final String type, final Map<String, String> values,
                                     final Instance... instances) {
        final Page page = new Page(new ImmutableFileBlob(name + ".jpg", new byte[]{1})).withId(name);
        final Map<String, String> all = new LinkedHashMap<>(values);
        all.putAll(page.getValues()); //the file's name
        return page.withType(type, all).withSnippet(new Snippet(Arrays.asList(instances)));
    }

    /** @return evidence that is a page on its own */
    private static Page page(final List<Evidence> evidence, final int index) {
        return (Page)evidence.get(index);
    }

    /** Two evidence: Paul (Catholic) born, Maria with a job. */
    private static List<Evidence> example() {
        return Arrays.asList(
                evidence("a", "ChurchRecord", values("parish", "St. Andrä", "page", "12"),
                        new Instance(1, "Person", values("forename", "Paul", "religion", "rk",
                                "birth", new Reference(2))),
                        new Instance(2, "Event", values("date", "1820"))),
                evidence("b", null, values(),
                        new Instance(1, "Person", values("forename", "Maria", "occupation", new Reference(2))),
                        new Instance(2, "Occupation", values("name", "Magd"))));
    }

    private static Schema schema(final String evidenceTypes, final String objectTypes) {
        try {
            return Schema.parse(evidenceTypes, objectTypes);
        } catch(final SchemaException ex) {
            throw new AssertionError(ex);
        }
    }

    private static Map<String, String> map(final String... pairs) {
        final Map<String, String> map = new LinkedHashMap<>();
        for(int i=0; i<pairs.length; i+=2) {
            map.put(pairs[i], pairs[i+1]);
        }
        return map;
    }



    @Test
    public void presetColorsAllTypes() throws InvalidInputException {
        final Schema schema = schema("type Letter { Text sender }",
                "type Person { Text name } type Event #123456 { Text date }");
        final SchemaEditor editor = new SchemaEditor(schema, Collections.<Evidence>emptyList());
        editor.color(ColorScheme.MATPLOTLIB);
        assertTrue(editor.isDirty());
        Schema colored = editor.get().getSchema();
        assertEquals(ColorScheme.MATPLOTLIB.get(0), colored.getObjectType("Person").getColor());
        assertEquals("chosen ones too", ColorScheme.MATPLOTLIB.get(1), colored.getObjectType("Event").getColor());
        assertEquals(schema.getEvidenceTypes(), colored.getEvidenceTypes());

        editor.color(ColorScheme.PASTEL);
        colored = editor.get().getSchema();
        assertNull("automatic", colored.getObjectType("Person").getColor());
        assertNull("automatic", colored.getObjectType("Event").getColor());
    }

    @Test
    public void usageCountsTypesAttributesAndValueTypes() {
        final Usage usage = Usage.ofObjects(example());
        assertEquals(Arrays.asList("Person", "Event", "Occupation"), usage.getTypes());
        assertEquals(2, usage.count("Person"));
        assertEquals(Arrays.asList("forename", "religion", "birth", "occupation"), usage.getAttributes("Person"));
        assertEquals(2, usage.count("Person", "forename"));
        assertEquals(1, usage.count("Person", "religion"));
        assertEquals("Text", usage.getValueType("Person", "forename"));
        assertEquals("Event", usage.getValueType("Person", "birth"));
        assertEquals("Text", usage.getValueType("Event", "date"));
        assertNull(usage.getValueType("Person", "unknown"));
        assertEquals(0, usage.count(null));

        final Usage evidenceUsage = Usage.ofEvidence(example());
        assertEquals(Collections.singletonList("ChurchRecord"), evidenceUsage.getTypes());
        assertEquals(1, evidenceUsage.count("ChurchRecord", "page"));
    }



    @Test
    public void renamingRenamesObjectsAndKeepsTheRest() {
        final Renaming renaming = new Renaming(map("Occupation", "Profession"),
                Collections.singletonMap("Person", map("religion", "confession", "forename", "forename")));
        assertEquals(Arrays.asList("type Occupation → Profession", "Person.religion → confession"),
                renaming.describe());
        final List<Evidence> evidence = example();
        assertEquals(2, renaming.countObjects(evidence));

        final Snippet a = renaming.apply(page(evidence, 0).getSnippet());
        assertEquals("rk", a.getInstance(1).get("confession"));
        assertNull(a.getInstance(1).get("religion"));
        assertSame(page(evidence, 0).getSnippet().getInstance(2), a.getInstance(2));
        final Snippet b = renaming.apply(page(evidence, 1).getSnippet());
        assertEquals("Profession", b.getInstance(2).getType());
        assertSame("references stay", page(evidence, 1).getSnippet().getInstance(1), b.getInstance(1));
        assertSame(Snippet.EMPTY, renaming.apply(Snippet.EMPTY));
    }

    @Test
    public void renamingSwapsAttributes() {
        final Renaming swap = new Renaming(Collections.<String, String>emptyMap(),
                Collections.singletonMap("Person", map("forename", "religion", "religion", "forename")));
        final Instance swapped = swap.apply(page(example(), 0).getSnippet().getInstance(1));
        assertEquals("rk", swapped.get("forename"));
        assertEquals("Paul", swapped.get("religion"));
        assertTrue(swap.getObjectClashes(example()).isEmpty());
    }

    @Test
    public void renamingFindsClashes() {
        final Renaming clash = new Renaming(Collections.<String, String>emptyMap(),
                Collections.singletonMap("Person", map("religion", "forename")));
        assertEquals(Collections.singletonList("a.jpg: #1 Person"), clash.getObjectClashes(example()));
        try {
            clash.apply(page(example(), 0).getSnippet());
            fail();
        } catch(final IllegalArgumentException expected) {
        }
        final Renaming evidenceClash = new Renaming(Collections.<String, String>emptyMap(),
                Collections.singletonMap("ChurchRecord", map("page", "parish")));
        assertEquals(Collections.singletonList("a.jpg: ChurchRecord"), evidenceClash.getEvidenceClashes(example()));
    }

    @Test
    public void schemaChangeRenamesEvidenceAndObjects() {
        final SchemaChange change = new SchemaChange(schema("type Record { Text parish, Text folio }", ""),
                new Renaming(map("ChurchRecord", "Record"),
                        Collections.singletonMap("ChurchRecord", map("page", "folio"))),
                new Renaming(map("Event", "Happening"), Collections.<String, Map<String, String>>emptyMap()));
        final List<Evidence> evidence = example();
        final List<Evidence> renamed = change.rename(evidence);
        assertEquals("Record", renamed.get(0).getType());
        assertEquals(values("parish", "St. Andrä", "folio", "12", "filename", "a.jpg"), renamed.get(0).getValues());
        assertEquals("Happening", page(renamed, 0).getSnippet().getInstance(2).getType());
        assertSame("nothing renamed in it", evidence.get(1), renamed.get(1));
        assertEquals(Arrays.asList(
                "In 1 evidence: type ChurchRecord → Record, ChurchRecord.page → folio",
                "In 1 object: type Event → Happening"), change.describe(evidence));
        assertFalse(change.changesNothing(schema("", "")));
    }

    @Test
    public void schemaWritesTypesAsText() throws SchemaException {
        final Schema schema = Schema.of(
                Collections.singletonList(new Type("Record", Arrays.asList(
                        new Attribute("parish", "Text"), new Attribute("date", "Text")))),
                Arrays.asList(new Type("Person", Collections.singletonList(new Attribute("birth", "Event"))),
                        new Type("Event", Collections.<Attribute>emptyList())));
        assertEquals("type Record { Text parish, Text date }\n", schema.getEvidenceTypesText());
        assertEquals("type Person { Event birth }\ntype Event { }\n", schema.getObjectTypesText());
        final List<Attribute> many = new ArrayList<>();
        for(int i=0; i<8; ++i) {
            many.add(new Attribute("attribute" + i, "Text"));
        }
        final String text = Schema.write(Collections.singletonList(new Type("Long", many)));
        assertTrue(text, text.startsWith("type Long {\n    Text attribute0,\n    Text attribute1,"));
        assertEquals(Schema.parse("", text).getObjectTypes(), Collections.singletonList(new Type("Long", many)));
    }



    @Test
    public void editorKeepsTheSchemaAsWrittenWhenNothingChanged() throws InvalidInputException {
        final Schema schema = schema("type ChurchRecord { Text parish /* the parish */ }",
                "type Person {\n  Text forename,\n  Event birth\n}\ntype Event { Text date }");
        final SchemaEditor editor = new SchemaEditor(schema, example());
        assertFalse(editor.isDirty());
        final SchemaChange change = editor.get();
        assertSame(schema, change.getSchema());
        assertTrue(change.changesNothing(schema));
    }

    @Test
    public void editorDetectsRenames() throws InvalidInputException {
        final Schema schema = schema("type ChurchRecord { Text parish, Text page }",
                "type Person { Text forename, Text religion, Event birth } type Event { Text date }");
        final SchemaEditor editor = new SchemaEditor(schema, example());
        final TypeDraft person = editor.draft(false, "Person");
        person.attribute("religion").name = "confession";
        editor.draft(false, "Event").name = "Happening";
        editor.draft(true, "ChurchRecord").attribute("page").name = "folio";
        assertTrue(editor.isDirty());

        final SchemaChange change = editor.get();
        assertEquals("type ChurchRecord { Text parish, Text folio }\n",
                change.getSchema().getEvidenceTypesText());
        assertEquals("type Person { Text forename, Text confession, Happening birth }\n"
                + "type Happening { Text date }\n", change.getSchema().getObjectTypesText());
        assertEquals(Arrays.asList("type Event → Happening", "Person.religion → confession"),
                change.getObjectTypes().describe());
        assertEquals(Collections.singletonList("ChurchRecord.page → folio"), change.getEvidenceTypes().describe());

        final List<Evidence> renamed = change.rename(example());
        assertEquals("rk", page(renamed, 0).getSnippet().getInstance(1).get("confession"));
        assertEquals("Happening", page(renamed, 0).getSnippet().getInstance(2).getType());
        assertEquals("12", renamed.get(0).getValues().get("folio"));
        assertTrue(SchemaMigration.check(change.getSchema(), renamed).isEmpty());
    }

    @Test
    public void editorSwapsNamesAndAddsNewOnesWithoutRenaming() throws InvalidInputException {
        final SchemaEditor editor = new SchemaEditor(schema("", "type Person { Text forename, Text religion }"),
                example());
        final TypeDraft person = editor.draft(false, "Person");
        person.attribute("forename").name = "religion";
        person.attribute("religion").name = "forename";
        person.attributes.add(new AttributeDraft(null, "nickname", Attribute.TEXT, true));
        editor.add(false, new TypeDraft(null, "Location"));

        final SchemaChange change = editor.get();
        assertEquals("type Person { Text religion, Text forename, Text nickname }\ntype Location { }\n",
                change.getSchema().getObjectTypesText());
        final Instance paul = page(change.rename(example()), 0).getSnippet().getInstance(1);
        assertEquals("Paul", paul.get("religion"));
        assertEquals("rk", paul.get("forename"));
    }

    @Test
    public void editorRefusesInvalidNamesAndClashes() {
        final SchemaEditor editor = new SchemaEditor(schema("", "type Person { Text forename, Text religion }"),
                example());
        final TypeDraft person = editor.draft(false, "Person");
        person.attribute("religion").name = "forename";
        try {
            editor.get();
            fail("two attributes forename");
        } catch(final InvalidInputException expected) {
            assertTrue(expected.getMessage(), expected.getMessage().contains("two attributes forename"));
        }
        person.attribute("religion").name = "2nd";
        try {
            editor.get();
            fail("not a name");
        } catch(final InvalidInputException expected) {
            assertTrue(expected.getMessage(), expected.getMessage().contains("is no name"));
        }

        //the objects have an attribute named like the new name already
        final SchemaEditor clashing = new SchemaEditor(schema("", "type Person { Text religion }"), example());
        clashing.draft(false, "Person").attribute("religion").name = "forename";
        try {
            clashing.get();
            fail("Paul would have forename twice");
        } catch(final InvalidInputException expected) {
            assertTrue(expected.getMessage(), expected.getMessage().contains("a.jpg: #1 Person"));
        }
    }

    @Test
    public void editorAddsWhatObjectsUse() throws InvalidInputException {
        final SchemaEditor editor = new SchemaEditor(schema("", "type Person { Text forename }"), example());
        final SchemaEditor.Addition addition = editor.fromUsage();
        final String message = addition.describe();
        assertTrue(message, message.contains("New types:\n• Event: date\n"
                + "• Occupation: name"));
        assertTrue(message, message.contains("New attributes:\n"
                + "• Person: religion, birth → Event, occupation → Occupation"));
        assertFalse("nothing added yet", editor.isDirty());
        editor.apply(addition);
        final SchemaChange change = editor.get();
        assertEquals("type Person { Text forename, Text religion, Event birth, Occupation occupation }\n"
                + "type Event { Text date }\ntype Occupation { Text name }\n",
                change.getSchema().getObjectTypesText());
        assertTrue("nothing renamed", change.getObjectTypes().isEmpty());
        assertTrue(editor.fromUsage().isEmpty());
    }

    @Test
    public void editorChangesColors() throws InvalidInputException {
        final SchemaEditor editor = new SchemaEditor(
                schema("", "type Person #F0B2F7 { Text forename }\ntype Event { }"), example());
        editor.draft(false, "Event").name = "Happening";
        assertEquals("kept by other changes", "type Person #F0B2F7 { Text forename }\ntype Happening { }\n",
                editor.get().getSchema().getObjectTypesText());
        editor.draft(false, "Event").name = "Event";
        assertFalse(editor.isDirty());

        editor.draft(false, "Person").color = null;
        editor.draft(false, "Event").color = java.awt.Color.RED;
        assertTrue(editor.isDirty());
        final SchemaChange change = editor.get();
        assertEquals("type Person { Text forename }\ntype Event #FF0000 { }\n",
                change.getSchema().getObjectTypesText());
        assertTrue(change.getObjectTypes().isEmpty());
    }

    @Test
    public void editorChangesWhatIdentifies() throws InvalidInputException, SchemaException {
        final Schema schema = Schema.parse("type Person { Text name, Text~ religion, Person father }");
        final SchemaEditor editor = new SchemaEditor(schema, Collections.<Evidence>emptyList());
        assertFalse(editor.isDirty());
        assertEquals(schema, editor.get().getSchema());
        final SchemaEditor.TypeDraft person = editor.draft(false, "Person");
        person.attribute("name").identifying = false;
        person.attribute("religion").identifying = true;
        assertTrue(editor.isDirty());
        assertEquals("type Person { Text~ name, Text religion, Person father }\n",
                editor.get().getSchema().toText());
        //references don't unless ticked, whatever it was before
        person.attribute("religion").setValueType(person);
        person.attribute("father").identifying = true;
        assertEquals("type Person { Text~ name, Person religion, Person= father }\n",
                editor.get().getSchema().toText());
        person.attribute("father").setValueType(person);
        assertTrue("another type of object", person.attribute("father").identifying);
        person.attribute("religion").setValueType(Attribute.TEXT);
        assertEquals("type Person { Text~ name, Text religion, Person= father }\n",
                editor.get().getSchema().toText());
    }

    @Test
    public void importReplacesTheTypesAndRenamesNothing() throws InvalidInputException, SchemaException {
        final SchemaEditor editor = new SchemaEditor(schema("type ChurchRecord { Text parish }",
                "type Person { Text forename, Text religion }"), example());
        editor.draft(false, "Person").attribute("religion").name = "confession";

        final Schema imported = Schema.parseText("evidence type ChurchRecord { Text page }\n"
                + "type Person { Text religion, Place home } type Place { }");
        editor.replace(imported);
        assertTrue(editor.isDirty());
        final SchemaChange change = editor.get();
        assertEquals(imported, change.getSchema());
        assertTrue(change.getObjectTypes().isEmpty());
        assertTrue(change.getEvidenceTypes().isEmpty());
        assertEquals("evidence as it was", example().get(0).getValues(), change.rename(example()).get(0).getValues());

        //renaming goes on from the names of the file
        editor.draft(false, "Person").attribute("religion").name = "confession";
        assertEquals(Collections.singletonList("Person.religion → confession"),
                editor.get().getObjectTypes().describe());
    }

    @Test
    public void importIntoANewDatabase() throws InvalidInputException, SchemaException {
        final SchemaEditor editor = new SchemaEditor(Schema.EMPTY, Collections.<Evidence>emptyList());
        assertFalse(editor.isDirty());
        assertEquals(Schema.EMPTY, editor.get().getSchema());
        final Schema imported = Schema.parseText("evidence type Letter { Text written }\ntype Person { }");
        editor.replace(imported);
        assertEquals(imported, editor.get().getSchema());
        editor.replace(Schema.EMPTY);
        assertFalse(editor.isDirty());
    }

    /** The pages of a document count, are renamed and clash like evidence on its own. */
    @Test
    public void documentsAreChangedWithTheirPages() {
        final List<Evidence> evidence = Collections.<Evidence>singletonList(named(new Document(Arrays.asList(
                page(example(), 0), page(example(), 1))).withType("ChurchRecord", values("parish", "St. Andrä")), "book"));
        assertEquals(2, Usage.ofEvidence(evidence).count("ChurchRecord"));
        assertEquals(2, Usage.ofEvidence(evidence).count("ChurchRecord", "parish"));
        assertEquals(1, Usage.ofEvidence(evidence).count("ChurchRecord", "page"));
        assertEquals(2, Usage.ofObjects(evidence).count("Person"));
        assertEquals("Occupation", Usage.ofObjects(evidence).getValueType("Person", "occupation"));

        final Renaming types = new Renaming(map("ChurchRecord", "Register"), Collections.singletonMap("ChurchRecord",
                map("parish", "place"))), objects = new Renaming(map("Person", "Human"), Collections.emptyMap());
        final SchemaChange change = new SchemaChange(schema("type Register { Text place }", "type Human { }"),
                types, objects);
        assertEquals(change.describe(evidence).toString(), 2, change.describe(evidence).size());
        assertTrue(change.describe(evidence).get(0).startsWith("In 2 evidence: "));
        assertTrue(change.describe(evidence).get(1).startsWith("In 2 objects: "));
        final Document renamed = (Document)change.rename(evidence).get(0);
        assertEquals("Register", renamed.getType());
        assertEquals(values("place", "St. Andrä", "name", "book"), renamed.getValues());
        assertEquals("St. Andrä", renamed.getPages().get(0).getValues().get("place"));
        assertEquals("Human", renamed.getPages().get(1).getSnippet().getInstance(1).getType());
        final Renaming nothing = new Renaming(Collections.emptyMap(), Collections.emptyMap());
        assertSame("unchanged", evidence.get(0),
                new SchemaChange(change.getSchema(), nothing, nothing).rename(evidence).get(0));

        final Renaming clash = new Renaming(Collections.emptyMap(), Collections.singletonMap("ChurchRecord",
                map("page", "parish")));
        assertEquals(Arrays.asList("book › a.jpg: ChurchRecord"), clash.getEvidenceClashes(evidence));
        final Renaming objectClash = new Renaming(Collections.emptyMap(), Collections.singletonMap("Person",
                map("religion", "forename")));
        assertEquals(Arrays.asList("book › a.jpg: #1 Person"), objectClash.getObjectClashes(evidence));

        final Schema none = schema("", "");
        assertEquals(2, SchemaMigration.check(none, evidence).size());
        final Document untyped = (Document)SchemaMigration.apply(none, evidence).get(0);
        assertNull(untyped.getType());
        assertNull(untyped.getPages().get(0).getType());
        assertEquals("12", untyped.getPages().get(0).getValues().get("page"));
        assertSame(untyped, SchemaMigration.conform(none, untyped));
    }
}
