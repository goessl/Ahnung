package ahnung.matricula;

import ahnung.About;
import ahnung.evidence.Document;
import ahnung.evidence.Evidence;
import ahnung.evidence.Page;
import ahnung.schema.Attribute;
import ahnung.schema.Schema;
import ahnung.schema.SchemaException;
import ahnung.schema.SchemaMigration;
import betterswing.blobs.ImmutableFileBlob;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import static ahnung.evidence.Titles.document;
import static org.junit.Assert.*;



public class MatriculaOnlineTest {

    private static final String OBJECT_TYPES = "type Person { Text forename }\n";

    private static final URI PAGE = URI.create(
            "https://data.matricula-online.eu/de/oesterreich/wien/01-st-stephan/01-001/?pg=2");

    private static String entry(final String image) {
        return "/image/" + Base64.getUrlEncoder().encodeToString(image.getBytes(StandardCharsets.UTF_8)) + "/";
    }

    /** A viewer page listing its scans. */
    private static String html(final String... images) {
        final StringBuilder files = new StringBuilder();
        for(final String image : images) {
            files.append(files.length()==0 ? "" : ", ").append('"').append(entry(image)).append('"');
        }
        return "<html><script>var dv1 = new arc.imageview.MatriculaDocView(\"document\", "
                + "{\"labels\": [\"0001\", \"0002\"], \"files\": [" + files + "], "
                + "\"path\": \"https://img.data.matricula-online.eu\", \"zoom\": 1});</script></html>";
    }



    @Test
    public void addsTheEvidenceTypeIfMissing() throws SchemaException {
        assertEquals(MatriculaOnline.EVIDENCE_TYPE_TEXT,
                MatriculaOnline.withEvidenceType(Schema.EMPTY).getEvidenceTypesText());

        final Schema schema = Schema.parse("type ChurchRecord { Text parish }\n", OBJECT_TYPES);
        final Schema added = MatriculaOnline.withEvidenceType(schema);
        assertEquals("type ChurchRecord { Text parish }\n\ntype MatriculaOnlinePage { Text url, Text pagina }\n",
                added.getEvidenceTypesText());
        assertEquals(schema.getObjectTypesText(), added.getObjectTypesText());
        assertEquals(new Attribute("url", "Text"), added.getEvidenceType("MatriculaOnlinePage").getAttribute("url"));
        assertNotNull("the others stay", added.getEvidenceType("ChurchRecord"));
        assertSame("once", added, MatriculaOnline.withEvidenceType(added));

        final Schema none = Schema.parse("", OBJECT_TYPES);
        assertEquals("type MatriculaOnlinePage { Text url, Text pagina }\n",
                MatriculaOnline.withEvidenceType(none).getEvidenceTypesText());
        final Schema unterminated = Schema.parse("type A { Text a } // no line end", OBJECT_TYPES);
        assertEquals(2, MatriculaOnline.withEvidenceType(unterminated).getEvidenceTypes().size());
    }

    @Test
    public void usesTheUsersEvidenceType() throws SchemaException {
        for(final String text : new String[]{
                "type MatriculaOnlinePage { Text url }",
                "type MatriculaOnlinePage { Text book, Text url, Text seen }",
                "type MatriculaOnlinePage { Text page }",
                "type MatriculaOnlinePage { }"}) {
            final Schema schema = Schema.parse(text, OBJECT_TYPES);
            assertSame(text, schema, MatriculaOnline.withEvidenceType(schema));
            final Page evidence = MatriculaOnline.evidence(new ImmutableFileBlob("p.jpg", new byte[]{1}), PAGE);
            assertEquals("the address is kept in any case", PAGE.toString(),
                    SchemaMigration.conform(schema, evidence).getValues().get("url"));
        }
    }

    @Test
    public void evidenceFitsTheAddedType() {
        final Schema schema = MatriculaOnline.withEvidenceType(Schema.EMPTY);
        final Page evidence = MatriculaOnline.evidence(new ImmutableFileBlob("p.jpg", new byte[]{1}), PAGE);
        assertEquals("MatriculaOnlinePage", evidence.getType());
        assertSame(evidence, SchemaMigration.conform(schema, evidence));
        assertEquals(PAGE.toString(), evidence.getValues().get("url"));
        assertEquals("p.jpg", evidence.getValues().get("filename"));
        assertEquals(2, evidence.getValues().size());
    }

    @Test
    public void parsesPages() {
        assertEquals(PAGE, MatriculaOnline.parsePage("  " + PAGE + "\n"));
        assertEquals(URI.create("http://DATA.matricula-online.eu/en/"),
                MatriculaOnline.parsePage("http://DATA.matricula-online.eu/en/"));
        for(final String text : new String[]{"https://www.matricula-online.eu/de/", "data.matricula-online.eu/x",
                "https://example.org/data.matricula-online.eu", "ftp://data.matricula-online.eu/", "Taufbuch S. 12"}) {
            try {
                MatriculaOnline.parsePage(text);
                fail(text);
            } catch(final IllegalArgumentException ex) {
                assertEquals("That's not the address of a Matricula Online page, it starts with "
                        + "https://data.matricula-online.eu/", ex.getMessage());
            }
        }
    }

    @Test
    public void findsTheScanOfThePage() throws IOException {
        final String html = html("http://hosted-images.matricula-online.eu/images/matricula/AT/1/01_0001.jpg",
                                 "http://hosted-images.matricula-online.eu/images/matricula/AT/1/01_0002%20b.jpg");
        final String entry = MatriculaOnline.entry(PAGE, html);
        assertEquals(entry("http://hosted-images.matricula-online.eu/images/matricula/AT/1/01_0002%20b.jpg"), entry);
        assertEquals("01_0002 b.jpg", MatriculaOnline.name(entry));
        assertEquals("first page without pg", "01_0001.jpg", MatriculaOnline.name(
                MatriculaOnline.entry(URI.create("https://data.matricula-online.eu/x/"), html)));
        assertEquals(13, MatriculaOnline.pg(URI.create("https://data.matricula-online.eu/x/?a=1&pg=13")));
        assertEquals("no such page", Integer.MAX_VALUE,
                MatriculaOnline.pg(URI.create("https://data.matricula-online.eu/x/?pg=99999999999")));
    }

    @Test
    public void asksForTheScanLikeTheViewer() throws IOException {
        assertEquals("7e0838f83249728c331458b2e94fcd62", MatriculaOnline.checksum("/image/YQ==/?csrf=token"));
        assertEquals("leading zero", "07c57cd2c92eca8dc8ab9566eef8de2f", MatriculaOnline.checksum("/image/YQ==/?csrf=token16"));
        assertEquals(URI.create("https://img.data.matricula-online.eu/image/YQ==/?csrf=token&ctrl=7e0838f83249728c331458b2e94fcd62"),
                MatriculaOnline.imageAddress(html("a"), "/image/YQ==/", "token"));
        try {
            MatriculaOnline.imageAddress("\"files\": [\"/image/YQ==/\"]", "/image/YQ==/", "token");
            fail();
        } catch(final IOException ex) {
            assertEquals("The Matricula Online page doesn't say where its scans are", ex.getMessage());
        }
    }

    @Test
    public void takesTheTokenOfTheCookie() throws IOException {
        final MatriculaOnline.Answer answer = answer("HTTP/1.1 200 OK\r\nConnection: close\r\n"
                + "Set-Cookie: other=1; Path=/\r\n"
                + "set-cookie: shared_csrftoken=aB3; Domain=.data.matricula-online.eu; Path=/; SameSite=Lax\r\n\r\n");
        assertEquals("aB3", MatriculaOnline.token(answer.cookies));
        for(final List<String> cookies : Arrays.asList(Collections.<String>emptyList(),
                Arrays.asList("other=1; Path=/", "not_shared_csrftoken=1"))) {
            try {
                MatriculaOnline.token(cookies);
                fail(cookies.toString());
            } catch(final IOException ex) {
                assertTrue(ex.getMessage(), ex.getMessage().startsWith("Matricula Online sent no cookie"));
            }
        }
    }

    /** @return what's got of a local server answering that */
    private static MatriculaOnline.Answer answer(final String answer) throws IOException {
        try(final ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            final Thread thread = new Thread(() -> {
                try(final Socket socket = server.accept()) {
                    while(socket.getInputStream().read() != '\n') { } //the request line
                    socket.getOutputStream().write(answer.getBytes(StandardCharsets.US_ASCII));
                    socket.shutdownOutput();
                    while(socket.getInputStream().read() != -1) { }
                } catch(final IOException ex) {
                    //the client is gone
                }
            });
            thread.setDaemon(true);
            thread.start();
            return MatriculaOnline.get(new URL("http", server.getInetAddress().getHostAddress(),
                    server.getLocalPort(), "/scan.jpg"), null);
        }
    }

    @Test
    public void saysWhoAsksAndSendsTheCookieBack() throws IOException {
        final List<String> agents = Collections.synchronizedList(new ArrayList<>());
        final List<String> cookies = Collections.synchronizedList(new ArrayList<>());
        final HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            agents.addAll(exchange.getRequestHeaders().get("User-Agent"));
            cookies.add(exchange.getRequestHeaders().getFirst("Cookie"));
            exchange.sendResponseHeaders(200, 1);
            exchange.getResponseBody().write(1);
            exchange.close();
        });
        server.start();
        try {
            final URL scan = new URL("http", server.getAddress().getAddress().getHostAddress(),
                    server.getAddress().getPort(), "/scan.jpg");
            MatriculaOnline.get(scan, null);
            MatriculaOnline.get(scan, "aB3");
        } finally {
            server.stop(0);
        }
        assertEquals(Collections.nCopies(2, "Ahnung/" + About.VERSION + " (+https://github.com/goessl/Ahnung)"), agents);
        assertEquals(Arrays.asList(null, "shared_csrftoken=aB3"), cookies);
    }

    @Test
    public void refusesHalfAScan() throws IOException {
        final String head = "HTTP/1.1 200 OK\r\nConnection: close\r\n";
        assertEquals(4, answer(head + "Content-Length: 4\r\n\r\nscan").content.length);
        assertEquals("length unknown", 4, answer(head + "\r\nscan").content.length);
        try {
            answer(head + "Content-Length: 100\r\n\r\nscan");
            fail();
        } catch(final IOException ex) {
            assertEquals("The download was cut off, try again", ex.getMessage());
        }
    }

    @Test
    public void explainsWhatsWrong() {
        try {
            MatriculaOnline.entry(PAGE, "<html>no viewer</html>");
            fail();
        } catch(final IOException ex) {
            assertTrue(ex.getMessage(), ex.getMessage().startsWith("Not a Matricula Online viewer page"));
        }
        try {
            MatriculaOnline.entry(URI.create(PAGE + "0"), html("https://a/1.jpg"));
            fail();
        } catch(final IOException ex) {
            assertEquals("The register has 1 pages, there's no page 20", ex.getMessage());
        }
        for(final String entry : new String[]{"/a", "/image/!!/"}) {
            try {
                MatriculaOnline.name(entry);
                fail(entry);
            } catch(final IOException ex) {
                assertEquals("Unexpected scan entry on the page: " + entry, ex.getMessage());
            }
        }
    }

    private static final String REGISTER = "https://data.matricula-online.eu/de/oesterreich/wien/01-st-stephan/01-001/";
    private static final String OTHER = "https://data.matricula-online.eu/de/oesterreich/wien/01-st-stephan/01-002/";

    private static Page scan(final String address) {
        return MatriculaOnline.evidence(new ImmutableFileBlob(address, new byte[]{1}), URI.create(address));
    }

    private static Document scans(final String name, final String... addresses) {
        final List<Page> pages = new ArrayList<>();
        for(final String address : addresses) {
            pages.add(scan(address));
        }
        return document(name, pages);
    }

    @Test
    public void aRegisterIsTheSameInAllLanguages() {
        for(final String address : new String[]{REGISTER, REGISTER + "?pg=7", REGISTER + "#x",
                REGISTER.replace("/de/", "/en/") + "?pg=1", REGISTER.replace("/de/", "/"),
                REGISTER.replace("https", "http").replaceAll("/$", "")}) {
            assertEquals(address, "/oesterreich/wien/01-st-stephan/01-001",
                    MatriculaOnline.register(URI.create(address)));
        }
        assertEquals("", MatriculaOnline.register(URI.create("https://data.matricula-online.eu/de")));
        assertEquals("", MatriculaOnline.register(URI.create("https://data.matricula-online.eu")));
    }

    @Test
    public void findsTheDocumentsOfTheRegister() {
        final Page photograph = new Page(new ImmutableFileBlob("cover.jpg", new byte[]{2}));
        final Document register = scans("register", REGISTER + "?pg=1", REGISTER.replace("/de/", "/en/") + "?pg=5");
        final Document other = scans("other", OTHER + "?pg=2");
        final Document family = scans("family", REGISTER + "?pg=2", OTHER + "?pg=2");
        final Document mixed = document("mixed", Arrays.asList(scan(REGISTER), photograph));
        final Document empty = document("empty", Collections.<Page>emptyList());
        final List<Evidence> evidence = Arrays.asList(scan(REGISTER + "?pg=3"), photograph, register, other,
                family, mixed, empty);
        assertEquals("not the family's", Collections.singletonList(register), MatriculaOnline.documentsOf(PAGE, MatriculaBook.UNKNOWN, evidence));

        //its own address says it, whatever its type and pages
        final Document told = mixed.withType("MatriculaOnlineBook", Collections.singletonMap("url", REGISTER));
        final Document toldEmpty = empty.withType(null, Collections.singletonMap("url", REGISTER + "?pg=9"));
        final Document toldOther = register.withType(null, Collections.singletonMap("url", OTHER));
        final Document elsewhere = register.withType(null, Collections.singletonMap("url", "https://example.org/"));
        assertEquals(Arrays.asList(told, toldEmpty, elsewhere),
                MatriculaOnline.documentsOf(PAGE, MatriculaBook.UNKNOWN, Arrays.asList(told, toldEmpty, toldOther, elsewhere)));

        //or its attributes, unless its address says otherwise
        final MatriculaBook book = MatriculaBookTest.book("Taufbuch", "St. Stephan", "01-001");
        final Map<String, String> attributes = new LinkedHashMap<>();
        attributes.put("parish", "St. Stephan");
        attributes.put("signature", "01-001");
        final Document described = mixed.withType(null, attributes), emptyOne = empty.withType(null, attributes);
        attributes.put("url", OTHER);
        final Document another = other.withType(null, attributes);
        assertEquals(Arrays.asList(register, described, emptyOne), MatriculaOnline.documentsOf(PAGE, book,
                Arrays.asList(register, described, emptyOne, another, mixed, scan(REGISTER))));
        assertTrue("by a page", MatriculaOnline.isLinked(described, PAGE));
        assertTrue("by its address", MatriculaOnline.isLinked(toldEmpty, PAGE));
        assertFalse("by its attributes only", MatriculaOnline.isLinked(emptyOne, PAGE));
    }

    @Test
    public void scansAreInTheOrderOfTheRegister() {
        final Document register = scans("register", REGISTER, REGISTER + "?pg=5", REGISTER + "?pg=9");
        final int[] pages = {1, 2, 5, 8, 9, 10}, places = {1, 1, 2, 2, 3, 3};
        for(int i=0; i<pages.length; ++i) {
            assertEquals("page " + pages[i], places[i],
                    MatriculaOnline.placeIn(register, URI.create(REGISTER + "?pg=" + pages[i])));
        }
        final Page cover = new Page(new ImmutableFileBlob("cover.jpg", new byte[]{2}));
        final Document covered = document("covered", Arrays.asList(cover, scan(REGISTER + "?pg=5"), cover.withId("back")));
        assertEquals("after the cover", 1, MatriculaOnline.placeIn(covered, URI.create(REGISTER + "?pg=2")));
        assertEquals("before the back", 2, MatriculaOnline.placeIn(covered, URI.create(REGISTER + "?pg=6")));
        assertEquals("no scan yet", 1,
                MatriculaOnline.placeIn(new Document(Collections.singletonList(cover)), PAGE));
    }
}
