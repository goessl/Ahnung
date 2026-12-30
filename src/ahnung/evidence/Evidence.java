package ahnung.evidence;

import ahnung.ink.Ink;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;



/**
 * What knowledge is deduced from: a {@link Page}, e.g. a photograph, or a
 * {@link Document} of several pages, e.g. a church book. Both have what
 * they are (an evidence type), the values they state about themselves (of
 * their type's attributes, e.g. the parish, and of their own ones) with the ink
 * stating them where it was marked, and a note. None of these is required. A
 * {@link #NAME} or {@link #FILE_NAME} among the attributes is their title.
 * <p>
 * Immutable. Values are texts, missing ones are left out, and so is the ink
 * of attributes without a value. The note is any text for the user, it states
 * nothing. The id is stable across edits, so manual merge decisions survive
 * them. New evidence has a random id until the database assigns one.
 */
public abstract class Evidence {

    /** The attribute that is the title, if there is one. */
    public static final String NAME = "name";
    /** The attribute with the name of a page's image file: the title if there is no {@link #NAME}. */
    public static final String FILE_NAME = "filename";

    private final String id;
    private final String type;
    private final Map<String, String> values;
    private final String note;



    /**
     * @param type its evidence type, null if it has none
     * @param values attribute name to value, null values are left out
     * @param note any text of the user, null if none
     */
    Evidence(final String id, final String type, final Map<String, String> values, final String note)
            throws NullPointerException {
        this.id = Objects.requireNonNull(id);
        this.type = type;
        final Map<String, String> copy = new LinkedHashMap<>(values);
        copy.values().removeIf(Objects::isNull);
        copy.keySet().forEach(Objects::requireNonNull);
        this.values = Collections.unmodifiableMap(copy);
        this.note = note;
    }

    /** @return the ink without null and that of attributes without a value */
    <T> Map<String, T> ofValues(final Map<String, T> ink) {
        final Map<String, T> copy = new LinkedHashMap<>();
        for(final Map.Entry<String, T> entry : ink.entrySet()) {
            if(entry.getValue()!=null && values.containsKey(entry.getKey())) {
                copy.put(entry.getKey(), entry.getValue());
            }
        }
        return copy;
    }



    public String getId() {
        return id;
    }

    /** @return its evidence type, null if it has none */
    public String getType() {
        return type;
    }

    /** @return attribute name to value: its type's in their order, then its own */
    public Map<String, String> getValues() {
        return values;
    }

    /** @return the attribute whose value is its title: the name, else the file name; null if it has neither */
    public String getTitleAttribute() {
        for(final String attribute : new String[]{NAME, FILE_NAME}) {
            final String value = values.get(attribute);
            if(value!=null && !value.trim().isEmpty()) {
                return attribute;
            }
        }
        return null;
    }

    /** @return its name, else its file name; null if it has neither */
    public String getTitle() {
        final String attribute = getTitleAttribute();
        return attribute!=null ? values.get(attribute) : null;
    }

    /** @return its title, else its attributes' values, else its type; null if it has none of them */
    public String getLabel() {
        final String title = getTitle(), described = title!=null ? title : Describer.values(this);
        return !described.trim().isEmpty() ? described : type;
    }

    /** @return what it is for the user, e.g. "page" */
    public abstract String getNoun();

    /** @return what to call it for the user if it's known which one is meant: its label, else e.g. "the page" */
    public String getMention() {
        return Objects.toString(getLabel(), "the " + getNoun());
    }

    /** @return any text of the user, null if none */
    public String getNote() {
        return note;
    }

    /** @return a document's pages in their order, or the page itself */
    public abstract List<Page> getPages();

    /** @return itself, followed by its pages if it's a document: all with a type and values */
    public abstract List<Evidence> getParts();

    /** @return attribute name to the ink stating its value and the page it's on, for those marked */
    public abstract Map<String, PageInk> getPageInk();

    /** @return attribute name to the ink on the page stating its own value, not the page's */
    public Map<String, Ink> getInkOn(final Page page) {
        return PageInk.on(getPageInk(), page.getId());
    }

    /**
     * @param id a page's id
     * @return the page, null if it hasn't got it
     */
    public Page getPage(final String id) {
        for(final Page page : getPages()) {
            if(page.getId().equals(id)) {
                return page;
            }
        }
        return null;
    }

    /**
     * @param part itself or one of its pages
     * @return what to call it for the user, a document's page with the
     *         document, e.g. "Taufbuch 1820 › 12.jpg", or "page 2 of a
     *         document" if neither has a label
     */
    public String nameOf(final Evidence part) {
        if(part == this) {
            return toString();
        }
        final String label = getLabel(), name = shortNameOf(part);
        return label!=null ? label + " › " + name : part.getLabel()!=null ? name : name + " of " + this;
    }

    /** @return what to call one of its pages where the document is known, e.g. "12.jpg", or "page 2" without label */
    public String shortNameOf(final Evidence page) {
        final String label = page.getLabel();
        return label!=null ? label : "page " + (getPages().indexOf(page) + 1);
    }



    /**
     * The ink of the attributes still having a value stays.
     *
     * @param type nullable evidence type
     * @param values the values of its type's attributes and of its own
     */
    public abstract Evidence withType(String type, Map<String, String> values) throws NullPointerException;

    /**
     * @param ink attribute name to the ink stating its value, of all marked;
     *        that on other pages is left out
     */
    public abstract Evidence withPageInk(Map<String, PageInk> ink) throws NullPointerException;

    /** @param note null for none */
    public abstract Evidence withNote(String note);



    @Override
    public int hashCode() {
        return Objects.hash(id, type, values, note);
    }

    @Override
    public boolean equals(final Object obj) {
        if(this == obj) {
            return true;
        }
        if(obj==null || getClass()!=obj.getClass()) {
            return false;
        }
        final Evidence other = (Evidence)obj;
        return id.equals(other.id)
                && Objects.equals(type, other.type)
                && values.equals(other.values)
                && Objects.equals(note, other.note);
    }

    /** @return what to call it for the user within a text: its {@link #getLabel label}, else e.g. "a page" */
    @Override
    public String toString() {
        return Objects.toString(getLabel(), "a " + getNoun());
    }
}
