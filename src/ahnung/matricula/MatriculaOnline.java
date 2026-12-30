package ahnung.matricula;

import ahnung.About;
import ahnung.evidence.Document;
import ahnung.evidence.Evidence;
import ahnung.evidence.Page;
import ahnung.schema.Schema;
import betterswing.blobs.ImmutableFileBlob;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.math.BigInteger;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;



/**
 * Downloads the scan shown on a Matricula Online viewer page, e.g.
 * {@code https://data.matricula-online.eu/de/oesterreich/wien/01-st-stephan/01-001/?pg=13}.
 * The page's address is kept with the evidence: it is a
 * {@value #EVIDENCE_TYPE} with the {@value #URL_ATTRIBUTE}.
 * <p>
 * The viewer page embeds {@code "files": ["/image/<base64url>/", ...]} and the
 * server they are on as {@code "path"}. The server only gives a scan to who has
 * been on the viewer page: it needs the cookie set there, and in the address its
 * token again and a checksum, see {@link #imageAddress}. An entry decodes to the
 * address of the original, which isn't public but has the scan's name.
 * <p>
 * All pages of a register have the same address but for their number and the
 * language of the viewer. So a scan is added to the document of its register,
 * or to one with the attributes of its {@link MatriculaBook}.
 */
public final class MatriculaOnline {

    public static final String EVIDENCE_TYPE = "MatriculaOnlinePage";
    public static final String URL_ATTRIBUTE = "url";
    /** What's added to the evidence types if there's no {@value #EVIDENCE_TYPE}. */
    static final String EVIDENCE_TYPE_TEXT = "type " + EVIDENCE_TYPE + " { Text " + URL_ATTRIBUTE + ", Text pagina }\n";
    public static final String EXAMPLE = "https://data.matricula-online.eu/de/oesterreich/wien/01-st-stephan/01-001/?pg=13";
    static final String HOST = "data.matricula-online.eu";
    /** Tells Matricula Online who asks, e.g. to find Ahnung in its access log. */
    static final String USER_AGENT = "Ahnung/" + About.VERSION + " (+" + About.LINK + ")";

    /** The viewer's language, a register is the same in all of them. */
    private static final Pattern LANGUAGE = Pattern.compile("^/[a-z]{2}(?=/|$)");
    private static final Pattern PG     = Pattern.compile("(?:^|&)pg=(\\d+)");
    private static final Pattern FILES  = Pattern.compile("\"files\"\\s*:\\s*\\[(.*?)\\]", Pattern.DOTALL);
    private static final Pattern STRING = Pattern.compile("\"((?:[^\"\\\\]|\\\\.)*)\"");
    private static final Pattern SERVER = Pattern.compile("\"path\"\\s*:\\s*\"([^\"\\\\]+)\"");
    private static final String COOKIE = "shared_csrftoken";
    private static final Pattern TOKEN  = Pattern.compile("^\\s*" + COOKIE + "=([^;\\s]+)");
    private static final String PREFIX = "/image/";
    /** For the checksum. Not a secret, it's in the script of the viewer. */
    private static final String KEY = "pG58&Qj$?.d=(<.[v!kJkm_XNbsa6e.f";
    private static final String CUT_OFF = "The download was cut off, try again";

    private MatriculaOnline() {}



    // the evidence type

    /**
     * @return the schema with a {@value #EVIDENCE_TYPE} evidence type: the
     *         schema itself if it has one, whatever its attributes, else one
     *         with {@code type MatriculaOnlinePage { Text url, Text pagina }} added
     */
    public static Schema withEvidenceType(final Schema schema) {
        return schema.withEvidenceType(EVIDENCE_TYPE, EVIDENCE_TYPE_TEXT);
    }

    /** @return new evidence of the scan downloaded from the address */
    public static Page evidence(final ImmutableFileBlob scan, final URI page) {
        final Page added = new Page(scan);
        final Map<String, String> values = new LinkedHashMap<>();
        values.put(URL_ATTRIBUTE, page.toString());
        values.putAll(added.getValues()); //the file's name
        return added.withType(EVIDENCE_TYPE, values);
    }



    // registers

    /** @return what the addresses of all pages of the register have in common */
    static String register(final URI page) {
        return LANGUAGE.matcher(page.getPath()).replaceFirst("").replaceAll("/+$", "");
    }

    /** @return the evidence's {@value #URL_ATTRIBUTE}, null if it hasn't got one of Matricula Online */
    private static URI address(final Evidence evidence) {
        final String url = evidence.getValues().get(URL_ATTRIBUTE);
        try {
            return url!=null ? parsePage(url) : null;
        } catch(final IllegalArgumentException ex) {
            return null;
        }
    }

    private static boolean isOfRegister(final Evidence evidence, final URI page) {
        final URI address = address(evidence);
        return address!=null && register(address).equals(register(page));
    }

    /**
     * A document is that of a register if its own address says so or, without
     * one, if all its pages are scans of the register or it has the attributes
     * of the book. One with other pages too is else something else, e.g. what
     * was collected about a family.
     *
     * @param page viewer page
     * @param book what it says about its register
     * @return the documents of its register, in the order given
     */
    public static List<Document> documentsOf(final URI page, final MatriculaBook book,
                                             final Collection<? extends Evidence> evidence) {
        final List<Document> documents = new ArrayList<>();
        for(final Evidence e : evidence) {
            if(e instanceof Document && (address(e)!=null ? isOfRegister(e, page)
                    : !e.getPages().isEmpty() && e.getPages().stream().allMatch(p -> isOfRegister(p, page))
                      || book.isDescribedBy((Document)e))) {
                documents.add((Document)e);
            }
        }
        return documents;
    }

    /** @return whether an address, its own or that of one of its pages, says that the document is of the page's register */
    public static boolean isLinked(final Document document, final URI page) {
        return document.getParts().stream().anyMatch(part -> isOfRegister(part, page));
    }

    /**
     * @param page viewer page
     * @return the index among the document's pages where its scan belongs in
     *         the order of the register: after those up to it, else before
     *         those following it, else at the end
     */
    public static int placeIn(final Document document, final URI page) {
        final List<Page> pages = document.getPages();
        int after = -1, before = -1;
        for(int i=0; i<pages.size(); ++i) {
            if(isOfRegister(pages.get(i), page)) {
                if(pg(address(pages.get(i))) <= pg(page)) {
                    after = i + 1;
                } else if(before < 0) {
                    before = i;
                }
            }
        }
        return after>=0 ? after : before>=0 ? before : pages.size();
    }



    // downloading

    /** A scan with what its viewer page says about the book. */
    public static final class Scan {

        private final ImmutableFileBlob image;
        private final MatriculaBook book;

        Scan(final ImmutableFileBlob image, final MatriculaBook book) {
            this.image = image;
            this.book = book;
        }

        /** @return the image, named like Matricula Online names it */
        public ImmutableFileBlob getImage() {
            return image;
        }

        public MatriculaBook getBook() {
            return book;
        }
    }

    /**
     * @param text a viewer page's address, e.g. copied from the browser
     * @return the address
     * @throws IllegalArgumentException if it isn't one, with a message for the user
     */
    public static URI parsePage(final String text) throws IllegalArgumentException {
        final String notAPage = "That's not the address of a Matricula Online page, it starts with https://"
                + HOST + "/";
        final URI page;
        try {
            page = new URI(text.trim());
        } catch(final URISyntaxException ex) {
            throw new IllegalArgumentException(notAPage, ex);
        }
        final String scheme = page.getScheme();
        if(!("https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme))
                || page.getHost()==null || !HOST.equals(page.getHost().toLowerCase(Locale.ROOT))) {
            throw new IllegalArgumentException(notAPage);
        }
        return page;
    }

    /**
     * Downloads the scan the viewer page shows. Stops if the thread is
     * interrupted.
     *
     * @throws IOException with a message for the user
     */
    public static Scan download(final URI page) throws IOException {
        try {
            final Answer viewer = get(https(page.toString()).toURL(), null);
            final String html = new String(viewer.content, StandardCharsets.UTF_8);
            final String entry = entry(page, html);
            final String token = token(viewer.cookies);
            return new Scan(new ImmutableFileBlob(name(entry), get(imageAddress(html, entry, token).toURL(), token).content),
                    MatriculaBook.of(html));
        } catch(final IllegalArgumentException ex) {
            throw new IOException("Not a Matricula Online viewer page: " + ex.getMessage(), ex);
        }
    }

    /** @return the page number of the viewer page, 1 if none */
    static int pg(final URI page) {
        final String query = page.getRawQuery();
        final Matcher m = PG.matcher(query != null ? query : "");
        if(!m.find()) {
            return 1;
        }
        try {
            return Integer.parseInt(m.group(1));
        } catch(final NumberFormatException ex) { //too large
            return Integer.MAX_VALUE;
        }
    }

    /**
     * @param page viewer page
     * @param html its content
     * @return the entry of the scan shown on it, {@code /image/<base64url>/}
     */
    static String entry(final URI page, final String html) throws IOException {
        final Matcher m = FILES.matcher(html);
        if(!m.find()) {
            throw new IOException("Not a Matricula Online viewer page, it shows no scans: " + page);
        }
        final List<String> files = new ArrayList<>();
        for(final Matcher s = STRING.matcher(m.group(1)); s.find(); ) {
            files.add(s.group(1));
        }
        final int pg = pg(page);
        if(pg<1 || pg>files.size()) {
            throw new IOException("The register has " + files.size() + " pages, there's no page " + pg);
        }
        return files.get(pg - 1);
    }

    /** @return the name of the entry's scan */
    static String name(final String entry) throws IOException {
        if(!entry.startsWith(PREFIX)) {
            throw new IOException("Unexpected scan entry on the page: " + entry);
        }
        final String b64 = entry.substring(PREFIX.length()).replaceAll("/+$", "");
        try {
            final String path = URI.create(new String(Base64.getUrlDecoder().decode(b64), StandardCharsets.UTF_8))
                    .getPath(); //percent-decoded
            return path.substring(path.lastIndexOf('/') + 1);
        } catch(final IllegalArgumentException ex) {
            throw new IOException("Unexpected scan entry on the page: " + entry, ex);
        }
    }

    /**
     * @param cookies set by the viewer page
     * @return the token the scans are asked for with
     */
    static String token(final List<String> cookies) throws IOException {
        for(final String cookie : cookies) {
            final Matcher m = TOKEN.matcher(cookie);
            if(m.find()) {
                return m.group(1);
            }
        }
        throw new IOException("Matricula Online sent no cookie, which it needs to show scans.\n"
                + "Does a firewall or proxy remove cookies?");
    }

    /**
     * @param html of the viewer page
     * @param entry of the scan
     * @param token of the viewer page
     * @return where the viewer gets the scan from
     */
    static URI imageAddress(final String html, final String entry, final String token) throws IOException {
        final Matcher m = SERVER.matcher(html);
        if(!m.find()) {
            throw new IOException("The Matricula Online page doesn't say where its scans are");
        }
        final String path = entry + "?csrf=" + token;
        return https(m.group(1) + path + "&ctrl=" + checksum(path));
    }

    /** @return the checksum the viewer adds to a scan's path: its MD5, encrypted with AES, in hex */
    static String checksum(final String path) throws IOException {
        try {
            final Cipher aes = Cipher.getInstance("AES/ECB/NoPadding"); //a single block
            aes.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(KEY.getBytes(StandardCharsets.US_ASCII), "AES"));
            final byte[] md5 = MessageDigest.getInstance("MD5").digest(path.getBytes(StandardCharsets.UTF_8));
            return String.format("%032x", new BigInteger(1, aes.doFinal(md5)));
        } catch(final GeneralSecurityException ex) { //Java 8 before update 161 has no 256 bit keys
            throw new IOException("This Java is too old to download from Matricula Online, update it", ex);
        }
    }

    /** HttpURLConnection won't follow http->https redirects. */
    private static URI https(final String address) throws IllegalArgumentException {
        return URI.create(address.replaceFirst("(?i)^http:", "https:"));
    }

    private static byte[] read(final InputStream in) throws IOException {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        final byte[] buffer = new byte[8192];
        try {
            for(int n; (n = in.read(buffer)) != -1; ) {
                if(Thread.currentThread().isInterrupted()) {
                    throw new InterruptedIOException("Cancelled");
                }
                out.write(buffer, 0, n);
            }
        } catch(final InterruptedIOException ex) { //or timed out
            throw ex;
        } catch(final IOException ex) { //newer Java versions tell it themselves
            throw new IOException(CUT_OFF, ex);
        }
        return out.toByteArray();
    }

    /** What a server sent. */
    static final class Answer {

        final byte[] content;
        /** The values of the Set-Cookie headers. */
        final List<String> cookies;

        Answer(final byte[] content, final List<String> cookies) {
            this.content = content;
            this.cookies = cookies;
        }
    }

    /** @param token sent back as the cookie, null if none */
    static Answer get(final URL url, final String token) throws IOException {
        final HttpURLConnection c = (HttpURLConnection)url.openConnection();
        c.setConnectTimeout(15_000);
        c.setReadTimeout(60_000);
        c.setRequestProperty("User-Agent", USER_AGENT);
        if(token != null) {
            c.setRequestProperty("Cookie", COOKIE + "=" + token);
        }
        try {
            final int code = c.getResponseCode();
            if(code != HttpURLConnection.HTTP_OK) {
                throw new IOException("Matricula Online answered " + code + " for "
                        + url.toString().replaceAll("(?<=/image/).*", "…")); //too long to show
            }
            try(final InputStream in = c.getInputStream()) {
                final byte[] content = read(in);
                final long length = c.getContentLengthLong(); //-1 if unknown
                if(length>=0 && content.length!=length) { //Java 8 just ends if the connection broke
                    throw new IOException(CUT_OFF);
                }
                final List<String> cookies = new ArrayList<>();
                c.getHeaderFields().forEach((name, values) -> {
                    if("Set-Cookie".equalsIgnoreCase(name)) { //null for the status line
                        cookies.addAll(values);
                    }
                });
                return new Answer(content, cookies);
            }
        } catch(final UnknownHostException ex) {
            throw new IOException("Can't find " + url.getHost() + ": are you online?", ex);
        } catch(final SocketTimeoutException ex) {
            throw new IOException(url.getHost() + " didn't answer in time, try again later", ex);
        } finally {
            c.disconnect();
        }
    }
}
