package ahnung.evidence;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;



/** Gives evidence a title: one of its attributes. */
public final class Titles {

    private Titles() {}



    /** @return the evidence with this name and its other values */
    @SuppressWarnings("unchecked") //each kind returns its own
    public static <E extends Evidence> E named(final E evidence, final String name) {
        final Map<String, String> values = new LinkedHashMap<>(evidence.getValues());
        values.put(Evidence.NAME, name);
        return (E)evidence.withType(evidence.getType(), values);
    }

    /** @return a new document with this name */
    public static Document document(final String name, final List<Page> pages) {
        return named(new Document(pages), name);
    }
}
