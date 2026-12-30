package ahnung.evidence;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;



/**
 * Evidence of several pages in their order, e.g. a church book. It states
 * only what it is itself, e.g. its title, with the ink on one of its pages;
 * the objects are deduced from the pages. Where a page is in the document
 * isn't the number written on it, that is a value of the page.
 * <p>
 * Immutable.
 */
public final class Document extends Evidence {

    private final Map<String, PageInk> ink;
    private final List<Page> pages;



    /** A new document without type. */
    public Document(final List<Page> pages) throws NullPointerException, IllegalArgumentException {
        this(UUID.randomUUID().toString(), null, Collections.<String, String>emptyMap(),
                Collections.<String, PageInk>emptyMap(), null, pages);
    }

    /**
     * @param type its evidence type, null if it has none
     * @param values attribute name to value, null values are left out
     * @param ink attribute name to the ink stating its value; null ink, the
     *        ink of attributes without a value and that on other pages are left out
     * @param note any text of the user, null if none
     * @param pages in their order, maybe none
     * @throws IllegalArgumentException if a page is there twice
     */
    public Document(final String id, final String type, final Map<String, String> values,
                    final Map<String, PageInk> ink, final String note, final List<Page> pages)
            throws NullPointerException, IllegalArgumentException {
        super(id, type, values, note);
        this.pages = Collections.unmodifiableList(new ArrayList<>(pages));
        final Set<String> ids = new HashSet<>();
        for(final Page page : this.pages) {
            if(!ids.add(page.getId())) {
                throw new IllegalArgumentException("There twice: " + page);
            }
        }
        final Map<String, PageInk> own = ofValues(ink);
        own.values().removeIf(pageInk -> !ids.contains(pageInk.getPageId()));
        this.ink = Collections.unmodifiableMap(own);
    }



    @Override
    public Map<String, PageInk> getPageInk() {
        return ink;
    }

    @Override
    public String getNoun() {
        return "document";
    }

    @Override
    public List<Page> getPages() {
        return pages;
    }

    @Override
    public List<Evidence> getParts() {
        final List<Evidence> parts = new ArrayList<>(pages);
        parts.add(0, this);
        return parts;
    }



    /** @param id e.g. the one the database assigned on storing */
    public Document withId(final String id) throws NullPointerException {
        return new Document(id, getType(), getValues(), ink, getNote(), pages);
    }

    @Override
    public Document withType(final String type, final Map<String, String> values) throws NullPointerException {
        return new Document(getId(), type, values, ink, getNote(), pages);
    }

    @Override
    public Document withPageInk(final Map<String, PageInk> ink) throws NullPointerException {
        return new Document(getId(), getType(), getValues(), ink, getNote(), pages);
    }

    @Override
    public Document withNote(final String note) {
        return new Document(getId(), getType(), getValues(), ink, note, pages);
    }

    /**
     * @param pages others or in another order; the document's ink on those
     *        it hasn't got any more is left out
     */
    public Document withPages(final List<Page> pages) throws NullPointerException, IllegalArgumentException {
        return new Document(getId(), getType(), getValues(), ink, getNote(), pages);
    }

    /**
     * @param change gives the new version of a page, or the page itself
     * @return the document with the changed pages, itself if none changed
     */
    public Document withPages(final UnaryOperator<Page> change) throws NullPointerException {
        final List<Page> result = new ArrayList<>();
        boolean changed = false;
        for(final Page page : pages) {
            final Page updated = change.apply(page);
            changed |= updated != page;
            result.add(updated);
        }
        return changed ? withPages(result) : this;
    }



    @Override
    public int hashCode() {
        return Objects.hash(super.hashCode(), ink, pages);
    }

    @Override
    public boolean equals(final Object obj) {
        if(!super.equals(obj)) {
            return false;
        }
        final Document other = (Document)obj;
        return ink.equals(other.ink) && pages.equals(other.pages);
    }
}
