package ahnung.matricula;

import ahnung.evidence.Document;
import ahnung.evidence.Evidence;
import ahnung.schema.Schema;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;



/**
 * What Matricula Online says about the book a scan is from: its name, parish
 * and signature. In a project it's a {@link Document} of the type
 * {@value #EVIDENCE_TYPE} with these attributes.
 * <p>
 * They are read from the path above the viewer, e.g. "Home / Österreich /
 * Steiermark / Graz-Karlau / Taufindex 1786-1938 | 935". The table beside the
 * viewer has them too, but tells them apart by words in the viewer's language
 * only.
 */
public final class MatriculaBook {

    public static final String EVIDENCE_TYPE = "MatriculaOnlineBook";
    public static final String PARISH = "parish", SIGNATURE = "signature";
    /** In the order they are shown. */
    static final List<String> ATTRIBUTES = Collections.unmodifiableList(
            Arrays.asList(Evidence.NAME, PARISH, SIGNATURE));
    /** What's added to the evidence types if there's no {@value #EVIDENCE_TYPE}. */
    static final String EVIDENCE_TYPE_TEXT = "type " + EVIDENCE_TYPE
            + " { Text " + String.join(", Text ", ATTRIBUTES) + " }\n";
    /** If the page doesn't say anything about it. */
    public static final MatriculaBook UNKNOWN = new MatriculaBook(Collections.<String, String>emptyMap());

    private static final Pattern PATH   = Pattern.compile("<([uo]l)\\b[^>]*\\bbreadcrumb\\b[^>]*>(.*?)</\\1>", Pattern.DOTALL);
    private static final Pattern STEP   = Pattern.compile("<li\\b[^>]*>(.*?)</li>", Pattern.DOTALL);
    private static final Pattern TAG    = Pattern.compile("<[^>]*>");
    private static final Pattern SPACE  = Pattern.compile("[\\s\\u00A0]+");
    private static final Pattern ESCAPE = Pattern.compile("&(?:#(\\d{1,7})|#[xX]([0-9a-fA-F]{1,6})|(amp|lt|gt|quot|apos|nbsp));");

    private final Map<String, String> values;



    /** @param values of the {@link #ATTRIBUTES}, empty ones are left out */
    MatriculaBook(final Map<String, String> values) {
        final Map<String, String> copy = new LinkedHashMap<>();
        for(final String attribute : ATTRIBUTES) {
            final String value = values.get(attribute);
            if(value!=null && !value.trim().isEmpty()) {
                copy.put(attribute, value.trim());
            }
        }
        this.values = Collections.unmodifiableMap(copy);
    }

    /**
     * @param html of the viewer page
     * @return its book, {@link #UNKNOWN} if it doesn't say: the scan can be used without
     */
    static MatriculaBook of(final String html) {
        final Matcher path = PATH.matcher(html);
        final List<String> steps = new ArrayList<>();
        if(path.find()) {
            for(final Matcher step = STEP.matcher(path.group(2)); step.find(); ) {
                steps.add(text(step.group(1)));
            }
        }
        final String last = steps.isEmpty() ? "" : steps.get(steps.size() - 1);
        final int bar = last.lastIndexOf('|');
        if(steps.size()<2 || bar<0) {
            return UNKNOWN;
        }
        final Map<String, String> values = new LinkedHashMap<>();
        values.put(Evidence.NAME, last.substring(0, bar));
        values.put(PARISH, steps.get(steps.size() - 2));
        values.put(SIGNATURE, last.substring(bar + 1));
        return new MatriculaBook(values);
    }

    /** @return the text of a piece of HTML as it's shown */
    private static String text(final String html) {
        final Matcher m = ESCAPE.matcher(TAG.matcher(html).replaceAll(""));
        final StringBuffer text = new StringBuffer();
        while(m.find()) {
            m.appendReplacement(text, Matcher.quoteReplacement(unescape(m)));
        }
        return SPACE.matcher(m.appendTail(text)).replaceAll(" ").trim();
    }

    private static String unescape(final Matcher escape) {
        if(escape.group(3) != null) {
            switch(escape.group(3)) {
                case "amp":  return "&";
                case "lt":   return "<";
                case "gt":   return ">";
                case "quot": return "\"";
                case "apos": return "'";
                default:     return " ";
            }
        }
        final int code = escape.group(1)!=null ? Integer.parseInt(escape.group(1)) : Integer.parseInt(escape.group(2), 16);
        return Character.isValidCodePoint(code) ? new String(Character.toChars(code)) : escape.group();
    }



    /** @return whether nothing is known about it */
    public boolean isUnknown() {
        return values.isEmpty();
    }

    /** @return the value of the attribute, null if it isn't known */
    public String get(final String attribute) {
        return values.get(attribute);
    }

    /**
     * A signature is of one book of the parish only. Its name isn't, many
     * parishes have several books named "Taufbuch", and the user may have
     * given it another one: it only counts if the document has no signature.
     *
     * @return whether the attributes of the document are those of this book
     */
    public boolean isDescribedBy(final Document document) {
        return isSame(document, PARISH)
                && isSame(document, value(document, SIGNATURE)!=null ? SIGNATURE : Evidence.NAME);
    }

    /** @return whether both have the attribute and agree on it */
    boolean isSame(final Document document, final String attribute) {
        final String value = value(document, attribute), own = values.get(attribute);
        return value!=null && own!=null && plain(value).equals(plain(own));
    }

    /** @return the known attributes the document hasn't got, with their values */
    public Map<String, String> getMissing(final Document document) {
        final Map<String, String> missing = new LinkedHashMap<>(values);
        missing.keySet().removeIf(attribute -> value(document, attribute) != null);
        return missing;
    }

    /** @return the document's value of the attribute, null if it has none */
    static String value(final Document document, final String attribute) {
        final String value = document.getValues().get(attribute);
        return value!=null && !value.trim().isEmpty() ? value : null;
    }

    /** @return the text for comparing: Matricula Online writes "Erloeser" for "Erlöser" */
    private static String plain(final String text) {
        return SPACE.matcher(Normalizer.normalize(text, Normalizer.Form.NFC).toLowerCase(Locale.ROOT)
                .replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss")).replaceAll(" ").trim();
    }



    /** @return the schema with a {@value #EVIDENCE_TYPE} evidence type: the schema itself if it has one */
    public static Schema withEvidenceType(final Schema schema) {
        return schema.withEvidenceType(EVIDENCE_TYPE, EVIDENCE_TYPE_TEXT);
    }

    @Override
    public String toString() {
        return isUnknown() ? "unknown book" : String.join(" · ", values.values());
    }
}
