package ahnung.evidence;

import betterswing.blobs.ImmutableFileBlob;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;



public class EvidenceTest {

    private static Page page(final String type, final String... values) {
        final Map<String, String> map = new LinkedHashMap<>();
        for(int i=0; i<values.length; i+=2) {
            map.put(values[i], values[i+1]);
        }
        return new Page("1", Image.NONE, type, map, Snippet.EMPTY);
    }



    @Test
    public void theTitleIsTheNameElseTheFileName() {
        final Page both = page("Scan", "url", "u", "filename", "12.jpg", "name", "Baptism");
        assertEquals("Baptism", both.getTitle());
        assertEquals("name", both.getTitleAttribute());
        assertEquals("the others", "u · 12.jpg", Describer.values(both));
        assertEquals("12.jpg", page(null, "filename", "12.jpg", "url", "u").getTitle());
        assertEquals("empty is none", "12.jpg", page(null, "filename", "12.jpg", "name", " ").getTitle());
        for(final Page none : new Page[]{page(null), page("Scan", "url", "u"), page(null, "Name", "n")}) {
            assertNull(none.getTitle());
            assertNull(none.getTitleAttribute());
        }
        assertEquals("Book", Titles.document("Book", Collections.<Page>emptyList()).getTitle());
    }

    @Test
    public void withoutATitleItIsCalledByWhatItHas() {
        assertEquals("Baptism", page("Scan", "url", "u", "name", "Baptism").toString());
        assertEquals("u · 12", page("Scan", "url", "u", "page", "12").toString());
        assertEquals("Scan", page("Scan").toString());
        assertEquals("within a text", "a page", page(null).toString());
        assertEquals("a document", new Document(Collections.<Page>emptyList()).toString());
        assertNull(page(null).getLabel());
        assertEquals("Scan", page("Scan").getLabel());
        final Page page = page(null, "page", "12");
        assertEquals("Book › 12", Titles.document("Book", Collections.singletonList(page)).nameOf(page));
    }

    @Test
    public void pagesWithoutLabelAreCalledByTheirNumber() {
        final Page scan = page(null, "filename", "12.jpg"), other = new Page(new ImmutableFileBlob()); //another id
        final Document book = Titles.document("Book", Arrays.asList(scan, other)), none = new Document(Arrays.asList(scan, other));
        assertEquals("Book › 12.jpg", book.nameOf(scan));
        assertEquals("Book › page 2", book.nameOf(other));
        assertEquals("page 2", book.shortNameOf(other));
        assertEquals("12.jpg", none.nameOf(scan));
        assertEquals("page 2 of a document", none.nameOf(other));
        assertEquals("a document", none.nameOf(none));
        assertEquals("a page", other.nameOf(other));
    }

    @Test
    public void aNewPageHasTheNameOfItsFile() {
        final Page page = new Page(new ImmutableFileBlob("12.jpg", new byte[]{1}));
        assertEquals(Collections.singletonMap("filename", "12.jpg"), page.getValues());
        assertNull(page.getType());
        assertTrue("none known", new Page(new ImmutableFileBlob()).getValues().isEmpty());
        assertTrue(new Document(Collections.singletonList(page)).getValues().isEmpty());
    }
}
