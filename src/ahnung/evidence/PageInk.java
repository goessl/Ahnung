package ahnung.evidence;

import ahnung.ink.Ink;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;



/**
 * Ink stating a value of a {@link Document}, with the page it's on: e.g. the
 * title on the cover.
 * <p>
 * Immutable.
 */
public final class PageInk {

    private final String pageId;
    private final Ink ink;



    /** @param pageId id of the document's page with the ink */
    public PageInk(final String pageId, final Ink ink) throws NullPointerException {
        this.pageId = Objects.requireNonNull(pageId);
        this.ink = Objects.requireNonNull(ink);
    }



    public String getPageId() {
        return pageId;
    }

    /** @return the ink on the page's image */
    public Ink getInk() {
        return ink;
    }


    /**
     * @param ink attribute name to ink, maybe on several pages
     * @param pageId id of a page, null for none
     * @return attribute name to the ink on this page
     */
    static Map<String, Ink> on(final Map<String, PageInk> ink, final String pageId) {
        final Map<String, Ink> there = new LinkedHashMap<>();
        ink.forEach((attribute, marked) -> {
            if(marked.getPageId().equals(pageId)) {
                there.put(attribute, marked.getInk());
            }
        });
        return there;
    }



    @Override
    public int hashCode() {
        return Objects.hash(pageId, ink);
    }

    @Override
    public boolean equals(final Object obj) {
        return obj instanceof PageInk && pageId.equals(((PageInk)obj).pageId) && ink.equals(((PageInk)obj).ink);
    }

    @Override
    public String toString() {
        return ink + " on " + pageId;
    }
}
