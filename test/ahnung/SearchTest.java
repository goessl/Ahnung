package ahnung;

import ahnung.evidence.Document;
import ahnung.evidence.Evidence;
import ahnung.evidence.Image;
import ahnung.evidence.Instance;
import ahnung.evidence.Page;
import ahnung.evidence.Reference;
import ahnung.evidence.Snippet;
import ahnung.graph.Decision;
import ahnung.graph.Entity;
import ahnung.graph.KnowledgeGraph;
import ahnung.graph.Merger;
import ahnung.schema.Schema;
import betterswing.blobs.ImmutableFileBlob;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;



public class SearchTest {

    /** @param <V> String for evidence, Object for objects: they have references too */
    @SuppressWarnings("unchecked")
    private static <V> Map<String, V> values(final Object... pairs) {
        final Map<String, V> values = new LinkedHashMap<>();
        for(int i=0; i<pairs.length; i+=2) {
            values.put((String)pairs[i], (V)pairs[i+1]);
        }
        return values;
    }

    /** Taufe Jörg Huber, 2 March 1850 in St. Andrä */
    private static Page baptism() {
        return new Page(new ImmutableFileBlob("Taufbuch 3.jpg", new byte[]{1})).withId("1")
                .withType("ChurchRecord", values("filename", "Taufbuch 3.jpg", "parish", "St. Andrä",
                        "page", "12", "entry", "471"))
                .withSnippet(new Snippet(Arrays.asList(
                        new Instance(1, "Person", values("forename", "Jörg", "surname", "Huber",
                                "birth", new Reference(2))),
                        new Instance(2, "Event", values("timestamp", new Reference(3))),
                        new Instance(3, "Date", values("year", "1850", "month", "3", "day", "2")))));
    }

    private static boolean finds(final String text, final Evidence evidence) {
        return Search.of(text).matches(evidence);
    }



    @Test
    public void emptySearchMatchesEverything() {
        assertTrue(Search.of("  ").isEmpty());
        assertEquals(Search.NONE, Search.of(""));
        assertTrue(Search.NONE.matches(baptism()));
        assertTrue(Search.NONE.matches(new Page(new ImmutableFileBlob())));
    }

    @Test
    public void allWordsAnywhereIgnoringCaseAndAccents() {
        final Page baptism = baptism();
        assertTrue(finds("huber", baptism));
        assertTrue(finds("JORG", baptism));
        assertTrue("accents on both sides", finds("andrä", baptism));
        assertTrue(finds("andra", baptism));
        assertTrue("file name", finds("taufbuch", baptism));
        assertTrue("evidence type", finds("churchrecord", baptism));
        assertTrue("object type and value", finds("Person Huber", baptism));
        assertTrue(finds("Date 1850", baptism));
        assertTrue("number", finds("471", baptism));
        assertFalse("all words", finds("Huber Maria", baptism));
        assertFalse(finds("Location", baptism));
        assertEquals(Search.of("Jörg  huber"), Search.of(" jorg HUBER "));
        assertEquals("jorg huber", Search.of("Jörg Huber").toString());
    }

    @Test
    public void entitiesByTypeAndValues() {
        final KnowledgeGraph graph = Merger.merge(Schema.EMPTY, Collections.singletonList(baptism()),
                Collections.<Decision>emptyList());
        int persons = 0, dates = 0;
        for(final Entity entity : graph.getEntities()) {
            persons += Search.of("person huber").matches(entity) ? 1 : 0;
            dates += Search.of("Date 1850").matches(entity) ? 1 : 0;
            assertFalse("references aren't text", Search.of("event").matches(entity)
                    && entity.getType().equals("Person"));
        }
        assertEquals(1, persons);
        assertEquals(1, dates);
    }

    @Test
    public void notesAreFound() {
        final Page evidence = new Page("1", Image.NONE, null,
                Collections.<String, String>emptyMap(), new Snippet(Collections.singletonList(
                        new Instance(1, "Person").withNote("lived at the mill")))).withNote("torn corner");
        assertTrue(Search.of("torn").matches(evidence));
        assertTrue(Search.of("mill").matches(evidence));
        final Entity person = Merger.merge(Schema.EMPTY, Collections.singletonList(evidence),
                Collections.<Decision>emptyList()).getEntities().get(0);
        assertTrue(Search.of("mill").matches(person));
        assertFalse("of the evidence, not of the person", Search.of("torn").matches(person));
    }

    @Test
    public void documentsAreFoundByOneOfTheirPages() {
        final Page burial = new Page(new ImmutableFileBlob("13.jpg", new byte[]{1})).withId("2").withNote("torn")
                .withSnippet(new Snippet(Collections.singletonList(
                        new Instance(1, "Person", values("forename", "Maria", "surname", "Moser")))));
        final Document book = new Document(Arrays.asList(baptism(), burial))
                .withType("Register", values("name", "Matriken", "archive", "Diözesanarchiv")).withNote("bound anew");
        for(final String text : Arrays.asList("matriken", "register", "diozesanarchiv", "bound", "Jörg Huber",
                "Maria Moser", "torn", "471", "Matriken Moser", "Register 13.jpg Maria")) {
            assertTrue(text, finds(text, book));
        }
        assertFalse("on different pages", finds("Huber Moser", book));
        assertFalse(finds("Matriken Theresia", book));
        assertFalse("the page alone", finds("Matriken", burial));
        assertNull("for itself", Search.of("matriken register").getPages(book));
        assertNull(Search.NONE.getPages(book));
        assertEquals(Collections.singletonList(burial), Search.of("Matriken Moser").getPages(book));
        assertEquals(book.getPages(), Search.of("Person").getPages(book));
        assertTrue(finds("bound", new Document(Collections.<Page>emptyList()).withNote("bound")));
    }
}
