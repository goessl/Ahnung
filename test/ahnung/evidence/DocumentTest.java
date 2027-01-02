package ahnung.evidence;

import ahnung.ink.Bitmap;
import ahnung.ink.Ink;
import betterswing.blobs.ImmutableFileBlob;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;



public class DocumentTest {

    private static final Page COVER = page("cover"), FIRST = page("first"), OTHER = page("other");



    private static Page page(final String name) {
        return new Page(new ImmutableFileBlob(name, new byte[]{1})).withId(name);
    }

    private static Ink ink(final int x) {
        final Bitmap bitmap = new Bitmap(3, 3);
        bitmap.set(1, 1, true);
        return Ink.of(bitmap, x, 0);
    }

    private static Document book(final Page... pages) {
        return Titles.named(new Document(Arrays.asList(pages)).withType("Book",
                Collections.singletonMap("title", "Taufbuch 1820")), "Taufbuch");
    }



    @Test
    public void inkBelongsToAValueAndAPage() {
        final Map<String, PageInk> ink = new HashMap<>();
        ink.put("title", new PageInk("cover", ink(1)));
        ink.put("archive", new PageInk("cover", ink(2)));
        final Document marked = book(COVER, FIRST).withPageInk(ink);
        assertEquals("the archive has no value", Collections.singletonMap("title", ink.get("title")), marked.getPageInk());
        assertEquals(Collections.singletonMap("title", ink(1)), marked.getInkOn(COVER));
        assertTrue(marked.getInkOn(FIRST).isEmpty());
        assertTrue("on a page it hasn't got", book(COVER, FIRST).withPageInk(
                Collections.singletonMap("title", new PageInk("other", ink(1)))).getPageInk().isEmpty());
        assertTrue("with its value", marked.withType("Book", Collections.<String, String>emptyMap()).getPageInk().isEmpty());

        final Page page = FIRST.withType(null, Collections.singletonMap("page", "12"))
                .withInk(Collections.singletonMap("page", ink(3)));
        assertEquals(Collections.singletonMap("page", ink(3)), page.getInkOn(page));
        assertTrue("not the document's", book(COVER, page).withPageInk(ink).getInkOn(page).isEmpty());
    }

    @Test
    public void aPageIsNoDocument() {
        final Document book = book(COVER, FIRST);
        assertEquals(Arrays.asList(COVER, FIRST), book.getPages());
        assertEquals(Arrays.asList(book, COVER, FIRST), book.getParts());
        assertEquals("Taufbuch", book.nameOf(book));
        assertEquals("Taufbuch › first", book.nameOf(FIRST));
        assertSame(FIRST, book.getPage("first"));
        assertNull(book.getPage(book.getId()));
        assertNull(book.getPage("other"));

        assertEquals(Collections.singletonList(COVER), COVER.getPages());
        assertEquals(Collections.<Evidence>singletonList(COVER), COVER.getParts());
        assertEquals("cover", COVER.nameOf(COVER));
        assertSame(COVER, COVER.getPage("cover"));
        assertTrue(new Document(Collections.<Page>emptyList()).getPages().isEmpty());
    }

    @Test
    public void changedPagesMakeAnotherDocument() {
        final Document book = book(COVER, FIRST).withPageInk(Collections.singletonMap("title", new PageInk("cover", ink(1))));
        assertSame(book, book.withPages(page -> page));
        final Document noted = book.withPages(page -> page==FIRST ? page.withNote("torn") : page);
        assertNotEquals(book, noted);
        assertEquals("torn", noted.getPage("first").getNote());
        assertSame(COVER, noted.getPage("cover"));
        assertEquals(book.getPageInk(), noted.getPageInk());
        assertEquals(book, noted.withPages(page -> page.withNote(null)));
        assertEquals("the order counts", Arrays.asList(false, true), equal(book(FIRST, COVER), book(COVER, FIRST)));
    }

    /** @return whether they are equal, and whether they are if both have the pages of the second */
    private static List<Boolean> equal(final Document a, final Document b) {
        final Document same = new Document(a.getId(), b.getType(), b.getValues(), b.getPageInk(),
                b.getNote(), b.getPages());
        return Arrays.asList(same.equals(a), same.equals(new Document(a.getId(), a.getType(),
                a.getValues(), a.getPageInk(), a.getNote(), b.getPages())));
    }

    @Test
    public void aPageIsThereOnce() {
        try {
            book(COVER, OTHER, COVER.withNote("again"));
            fail();
        } catch(final IllegalArgumentException ex) {
            assertTrue(ex.getMessage(), ex.getMessage().contains("cover"));
        }
    }
}
