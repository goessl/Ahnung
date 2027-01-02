package ahnung.evidence;

import ahnung.ink.Ink;
import betterswing.blobs.ImmutableFileBlob;
import java.io.File;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;



/**
 * Evidence that is one image, with the objects deduced from it: on its own,
 * e.g. a photograph, or in a {@link Document}, e.g. a church book's page. Its
 * values, e.g. the page number, and its objects have their ink on this image.
 * <p>
 * Immutable.
 */
public final class Page extends Evidence {

    private final Image image;
    private final Map<String, Ink> ink;
    private final Snippet snippet;



    /** A new page of a file: its image and, if it has one, its name as {@link #FILE_NAME}; no type, no objects. */
    public Page(final ImmutableFileBlob file) throws NullPointerException {
        this(file.getFileName(), Image.of(file));
    }

    /** A new page of a file like above, its image is read when it's needed. */
    Page(final File file) throws NullPointerException {
        this(file.getName(), Image.of(file));
    }

    private Page(final String fileName, final Image image) {
        this(UUID.randomUUID().toString(), image, null, Collections.singletonMap(FILE_NAME, fileName), Snippet.EMPTY);
    }

    /** A page without a note and ink of its own values. */
    public Page(final String id, final Image image, final String type, final Map<String, String> values,
                final Snippet snippet) throws NullPointerException {
        this(id, image, type, values, Collections.<String, Ink>emptyMap(), null, snippet);
    }

    /**
     * @param type its evidence type, null if it has none
     * @param values attribute name to value, null values are left out
     * @param ink attribute name to the ink stating its value; null ink and
     *        the ink of attributes without a value are left out
     * @param note any text of the user, null if none
     */
    public Page(final String id, final Image image, final String type, final Map<String, String> values,
                final Map<String, Ink> ink, final String note, final Snippet snippet) throws NullPointerException {
        super(id, type, values, note);
        this.image = Objects.requireNonNull(image);
        this.ink = Collections.unmodifiableMap(ofValues(ink));
        this.snippet = Objects.requireNonNull(snippet);
    }



    public Image getImage() {
        return image;
    }

    /** @return attribute name to the ink stating its value, for those marked */
    public Map<String, Ink> getInk() {
        return ink;
    }

    /** @return whether it's still as it was loaded from its file: nothing was entered about what it is */
    public boolean isAsLoaded() {
        return getType()==null && Collections.singleton(FILE_NAME).containsAll(getValues().keySet());
    }

    /** @return the objects deduced from it */
    public Snippet getSnippet() {
        return snippet;
    }

    @Override
    public String getNoun() {
        return "page";
    }

    @Override
    public List<Page> getPages() {
        return Collections.singletonList(this);
    }

    @Override
    public List<Evidence> getParts() {
        return Collections.singletonList(this);
    }

    @Override
    public Map<String, PageInk> getPageInk() {
        final Map<String, PageInk> here = new LinkedHashMap<>();
        ink.forEach((attribute, marked) -> here.put(attribute, new PageInk(getId(), marked)));
        return here;
    }



    /** @param id e.g. the one the database assigned on storing */
    public Page withId(final String id) throws NullPointerException {
        return new Page(id, image, getType(), getValues(), ink, getNote(), snippet);
    }

    public Page withImage(final Image image) throws NullPointerException {
        return new Page(getId(), image, getType(), getValues(), ink, getNote(), snippet);
    }

    @Override
    public Page withType(final String type, final Map<String, String> values) throws NullPointerException {
        return new Page(getId(), image, type, values, ink, getNote(), snippet);
    }

    /** @param ink attribute name to the ink stating its value, of all marked */
    public Page withInk(final Map<String, Ink> ink) throws NullPointerException {
        return new Page(getId(), image, getType(), getValues(), ink, getNote(), snippet);
    }

    @Override
    public Page withPageInk(final Map<String, PageInk> ink) throws NullPointerException {
        return withInk(PageInk.on(ink, getId()));
    }

    @Override
    public Page withNote(final String note) {
        return new Page(getId(), image, getType(), getValues(), ink, note, snippet);
    }

    public Page withSnippet(final Snippet snippet) throws NullPointerException {
        return new Page(getId(), image, getType(), getValues(), ink, getNote(), snippet);
    }



    @Override
    public int hashCode() {
        return Objects.hash(super.hashCode(), image, ink, snippet);
    }

    @Override
    public boolean equals(final Object obj) {
        if(!super.equals(obj)) {
            return false;
        }
        final Page other = (Page)obj;
        return image.equals(other.image) && ink.equals(other.ink) && snippet.equals(other.snippet);
    }
}
