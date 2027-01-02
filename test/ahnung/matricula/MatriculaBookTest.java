package ahnung.matricula;

import ahnung.evidence.Document;
import ahnung.evidence.Page;
import ahnung.schema.Schema;
import ahnung.schema.SchemaException;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;



public class MatriculaBookTest {

    /** @param values name, parish and signature, null if unknown */
    public static MatriculaBook book(final String... values) {
        final Map<String, String> map = new LinkedHashMap<>();
        for(int i=0; i<values.length; ++i) {
            map.put(MatriculaBook.ATTRIBUTES.get(i), values[i]);
        }
        return new MatriculaBook(map);
    }

    /** @param values name, parish and signature, null if it has none */
    static Document document(final String... values) {
        final Map<String, String> map = new LinkedHashMap<>();
        for(int i=0; i<values.length; ++i) {
            map.put(MatriculaBook.ATTRIBUTES.get(i), values[i]);
        }
        return new Document(Collections.<Page>emptyList()).withType(null, map);
    }

    /** The path of a viewer page, as Matricula Online writes it. */
    private static String html(final String parish, final String last) {
        return "<div id=\"page-main-content\">\n<ul class=\"breadcrumb\">\n"
                + "  <li class=\"breadcrumb-item\"><a href=\"/de/\">Startseite</a></li>\n"
                + "  <li class=\"breadcrumb-item\"><a href=\"/de/oesterreich/\">Österreich</a></li>\n"
                + "  <li class=\"breadcrumb-item\"><a href=\"/de/oesterreich/x/\">Steiermark: Rk. Diözese</a></li>\n"
                + "  <li class=\"breadcrumb-item\"><a href=\"/de/oesterreich/x/y/\">" + parish + "</a></li>\n"
                + "  <li class=\"breadcrumb-item active\">" + last + "</li>\n</ul>\n"
                + "<table><tr><th>Signatur</th><td>of the table</td></table></div>";
    }

    /** @return name, parish and signature */
    private static List<String> values(final MatriculaBook book) {
        return Arrays.asList(book.get("name"), book.get("parish"), book.get("signature"));
    }



    @Test
    public void readsThePathAboveTheViewer() {
        assertEquals(Arrays.asList("Taufindex 1786-1938", "Graz-Karlau", "935"),
                values(MatriculaBook.of(html("Graz-Karlau", "Taufindex  1786-1938 | 935"))));
        assertEquals(Arrays.asList("Taufbuch", "01., Dom- und Metropolitanpfarre St. Stephan", "01-001"),
                values(MatriculaBook.of(html("01., Dom- und Metropolitanpfarre St. Stephan", "Taufbuch | 01-001"))));
        assertEquals("shown text", Arrays.asList("Taufen & \"Tod\" | <2>", "St. Peter's Ü 𝄞", "KB 6"),
                values(MatriculaBook.of(html("St.&nbsp;Peter&#x27;s &#220; &#x1D11E;",
                        "\n Taufen &amp; &quot;Tod&quot; | &lt;2&gt;\n | <b>KB</b>\n 6"))));
        assertEquals("once only", "a &lt; b", MatriculaBook.of(html("a &amp;lt; b", "x | y")).get("parish"));
        assertEquals("no signature", Arrays.asList("Taufbuch", "Pola", null),
                values(MatriculaBook.of(html("Pola", "Taufbuch | "))));
        assertEquals("Taufbuch · Pola · 1", MatriculaBook.of(html("Pola", "Taufbuch | 1")).toString());
    }

    @Test
    public void thePageMayNotSay() {
        for(final String html : new String[]{"", "<html>no path</html>", html("Graz", "a parish"),
                "<ul class=\"breadcrumb\"></ul>", "<ul class=\"breadcrumb\"><li>a | b</li></ul>", "<ul class=\"breadcrumb\">"}) {
            assertTrue(html, MatriculaBook.of(html).isUnknown());
        }
        assertFalse(MatriculaBook.UNKNOWN.isDescribedBy(document()));
        assertFalse(MatriculaBook.UNKNOWN.isDescribedBy(document("Taufbuch", "Graz", "1")));
    }

    @Test
    public void theSameAttributesAreTheSameBook() {
        final MatriculaBook book = book("Taufbuch", "Graz-Hl. Erloeser", "01-001");
        assertTrue(book.isDescribedBy(document("Taufbuch", "Graz-Hl. Erloeser", "01-001")));
        assertTrue("as people write it", book.isDescribedBy(document("Taufbuch", " graz-hl.  Erlöser", "01-001")));
        assertTrue("decomposed", book.isDescribedBy(document(null, "Graz-Hl. Erlo\u0308ser", "01-001")));
        assertTrue("another name of the user", book.isDescribedBy(document("Baptisms", "Graz-Hl. Erlöser", "01-001")));
        assertTrue("without signature", book.isDescribedBy(document("Taufbuch", "Graz-Hl. Erlöser", " ")));
        assertFalse("nor its name", book.isDescribedBy(document(null, "Graz-Hl. Erlöser", null)));
        assertFalse("another one", book.isDescribedBy(document("Taufbuch", "Graz-Hl. Erlöser", "01-002")));
        assertFalse("many parishes have it", book.isDescribedBy(document("Taufbuch", "Graz-Karlau", "01-001")));
        assertFalse(book.isDescribedBy(document("Taufbuch", null, "01-001")));

        final Map<String, String> missing = new LinkedHashMap<>();
        missing.put("name", "Taufbuch");
        missing.put("signature", "01-001");
        assertEquals(missing, book.getMissing(document(" ", "Graz", null)));
        assertTrue(book.getMissing(document("Baptisms", "Graz", "1")).isEmpty());
    }

    @Test
    public void addsTheEvidenceTypeIfMissing() throws SchemaException {
        final Schema added = MatriculaBook.withEvidenceType(MatriculaOnline.withEvidenceType(Schema.EMPTY));
        assertEquals("type MatriculaOnlinePage { Text url, Text pagina }\n\n"
                + "type MatriculaOnlineBook { Text name, Text parish, Text signature }\n", added.getEvidenceTypesText());
        final Schema own = Schema.parse("type MatriculaOnlineBook { Text parish }", "");
        assertSame(own, MatriculaBook.withEvidenceType(own));
    }
}
