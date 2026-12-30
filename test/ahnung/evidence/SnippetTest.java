package ahnung.evidence;

import ahnung.ink.Bitmap;
import ahnung.ink.Ink;
import ahnung.schema.Renaming;
import ahnung.schema.Schema;
import betterswing.editor.InvalidInputException;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.swing.SwingUtilities;
import org.junit.Test;
import static org.junit.Assert.*;



public class SnippetTest {

    @Test
    public void renumberedFollowsOrderAndReferences() {
        final Map<String, Object> person = new LinkedHashMap<>();
        person.put("forename", "Paul");
        person.put("birth", new Reference(2));
        person.put("death", new Reference(42)); //dangling
        final Snippet snippet = new Snippet(Arrays.asList(
                new Instance(7, "Person", person),
                new Instance(2, "Event", Collections.singletonMap("location", new Reference(9))),
                new Instance(9, "Location")));

        final Map<Integer, Integer> expected = new LinkedHashMap<>();
        expected.put(7, 1);
        expected.put(2, 2);
        expected.put(9, 3);
        assertEquals(expected, snippet.renumbering());

        final Map<String, Object> renumberedPerson = new LinkedHashMap<>();
        renumberedPerson.put("forename", "Paul");
        renumberedPerson.put("birth", new Reference(2));
        assertEquals(new Snippet(Arrays.asList(
                new Instance(1, "Person", renumberedPerson),
                new Instance(2, "Event", Collections.singletonMap("location", new Reference(3))),
                new Instance(3, "Location"))), snippet.renumbered());
    }

    @Test
    public void renumberingSwapsWithoutCollisions() {
        final Snippet snippet = new Snippet(Arrays.asList(
                new Instance(2, "Person", Collections.singletonMap("father", new Reference(1))),
                new Instance(1, "Person")));
        assertEquals(new Snippet(Arrays.asList(
                new Instance(1, "Person", Collections.singletonMap("father", new Reference(2))),
                new Instance(2, "Person"))), snippet.renumbered());
    }

    private static Ink ink(final int x) {
        final Bitmap bitmap = new Bitmap(4, 4);
        bitmap.set(1, 1, true);
        return Ink.of(bitmap, x, 0);
    }

    @Test
    public void inkGoesWithItsValue() {
        final Map<String, Object> values = new LinkedHashMap<>();
        values.put("forename", "Paul");
        values.put("surname", null);
        final Map<String, Ink> ink = new LinkedHashMap<>();
        ink.put("forename", ink(10));
        ink.put("surname", ink(20)); //no value: left out
        ink.put("occupation", null);
        final Instance paul = new Instance(5, "Person", values, ink);
        assertEquals(Collections.singletonMap("forename", ink(10)), paul.getInk());
        assertNotEquals(new Instance(5, "Person", values), paul);
        assertEquals(new Instance(5, "Person", values, Collections.singletonMap("forename", ink(10))), paul);

        final Snippet renumbered = new Snippet(Collections.singletonList(paul)).renumbered();
        assertEquals(paul.getInk(), renumbered.getInstance(1).getInk());

        final Instance renamed = new Renaming(Collections.<String, String>emptyMap(),
                Collections.singletonMap("Person", Collections.singletonMap("forename", "given")))
                .apply(paul);
        assertEquals(Collections.singletonMap("given", ink(10)), renamed.getInk());
    }

    @Test
    public void notesGoWithTheirObject() {
        final Instance place = new Instance(5, "Location", Collections.singletonMap("name", "Graz"),
                Collections.<String, Ink>emptyMap(), "maybe Gratz");
        final Instance renumbered = new Snippet(Arrays.asList(new Instance(9, "Person"), place))
                .renumbered().getInstances().get(1);
        assertEquals(2, renumbered.getId());
        assertEquals("maybe Gratz", renumbered.getNote());
        assertNotEquals(place, place.withNote(null));
        assertEquals("Graz", Describer.label(Schema.EMPTY, place, id -> null));
    }

    /** An event has no texts of its own: it's described by its date and place. */
    @Test
    public void objectsWithoutTextsAreDescribedByWhatTheyReferTo() throws Exception {
        final Schema schema = Schema.parse("type Event { Date timestamp, Address address, Person person }"
                + " type Date { Text~ year, Text~ month } type Address { Text street } type Person { Text name, Event birth }");
        final Map<String, Object> values = new LinkedHashMap<>();
        values.put("address", new Reference(3));
        values.put("timestamp", new Reference(2));
        values.put("person", new Reference(4));
        final Map<String, Object> date = new LinkedHashMap<>();
        date.put("month", "7");
        date.put("year", "1933");
        final Snippet snippet = new Snippet(Arrays.asList(new Instance(1, "Event", values), new Instance(2, "Date", date),
                new Instance(3, "Address", Collections.singletonMap("street", "Sturzgasse")),
                new Instance(4, "Person", Collections.singletonMap("birth", new Reference(1)))));
        assertEquals("in the order of the types", "#1 Event: 1933 7, Sturzgasse",
                Describer.summary(schema, snippet.getInstance(1), snippet::getInstance));
        assertEquals("not again itself", "1933 7, Sturzgasse",
                Describer.label(schema, snippet.getInstance(4), snippet::getInstance));
        assertEquals("#1 Event", Describer.summary(schema, snippet.getInstance(1), id -> null));
    }

    @Test
    public void valuesAreTextsOrReferences() {
        for(final Object value : new Object[]{12L, java.time.LocalDate.of(1820, 1, 2)}) {
            try {
                new Instance(1, "Person", Collections.singletonMap("age", value));
                fail(value.toString());
            } catch(final IllegalArgumentException expected) {
                //only texts and references
            }
        }
    }

    @Test
    public void editorKeepsNotes() throws Exception {
        final Instance place = new Instance(1, "Location", Collections.singletonMap("name", "Graz"),
                Collections.<String, Ink>emptyMap(), "maybe Gratz");
        final Snippet snippet = new Snippet(Collections.singletonList(place));
        SwingUtilities.invokeAndWait(() -> {
            final SnippetPanel panel = new SnippetPanel(Schema.EMPTY);
            panel.set(snippet);
            try {
                assertEquals(snippet, panel.get());
                assertFalse(panel.isDirty());
                panel.setEditable(false);
                assertEquals(snippet, panel.get());
            } catch(final InvalidInputException ex) {
                throw new AssertionError(ex);
            }
        });
    }

    @Test
    public void evidenceDialogEditsItsNote() throws Exception {
        final Page evidence = new Page("1", Image.NONE, null,
                Collections.<String, String>emptyMap(), Snippet.EMPTY).withNote("torn");
        SwingUtilities.invokeAndWait(() -> {
            final PagePanel panel = new PagePanel(Schema.EMPTY);
            panel.set(evidence);
            try {
                assertEquals(evidence, panel.get());
                assertFalse(panel.isDirty());
                panel.set(evidence.withNote(null));
                assertNull(panel.get().getNote());
            } catch(final InvalidInputException ex) {
                throw new AssertionError(ex);
            }
        });
    }
}
