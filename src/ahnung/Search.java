package ahnung;

import ahnung.evidence.Describer;
import ahnung.evidence.Evidence;
import ahnung.evidence.Instance;
import ahnung.evidence.Reference;
import ahnung.graph.Entity;
import ahnung.graph.Link;
import ahnung.graph.Member;
import ahnung.graph.StatedValue;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;



/**
 * What the user searches for: words that all have to be found, ignoring case
 * and accents, in the text of evidence or entities. Types count as text, so
 * "Person Huber" finds persons named Huber, and so do numbers and dates, as
 * dd.MM.yyyy: "1850" finds dates of that year.
 * <p>
 * Immutable.
 */
public final class Search {

    /** Matches everything. */
    public static final Search NONE = new Search(new String[0]);

    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern SPACE = Pattern.compile("\\s+");

    /** normalised, none empty */
    private final String[] words;

    private Search(final String[] words) {
        this.words = words;
    }



    /** @param text as entered, the words separated by spaces */
    public static Search of(final String text) {
        final String normalized = normalize(text).trim();
        return normalized.isEmpty() ? NONE : new Search(SPACE.split(normalized));
    }

    /** @return lower case without accents, e.g. "Jörg" is "jorg" */
    static String normalize(final String text) {
        return MARKS.matcher(Normalizer.normalize(text, Normalizer.Form.NFD))
                .replaceAll("").toLowerCase(Locale.ROOT);
    }



    /** @return whether it matches everything */
    public boolean isEmpty() {
        return words.length == 0;
    }

    private boolean in(final CharSequence text) {
        final String normalized = normalize(text.toString());
        for(final String word : words) {
            if(!normalized.contains(word)) {
                return false;
            }
        }
        return true;
    }

    private static void append(final StringBuilder text, final String note) {
        if(note != null) {
            text.append(' ').append(note);
        }
    }

    private static void append(final StringBuilder text, final Map<String, Object> values) {
        for(final Object value : values.values()) {
            if(!(value instanceof Reference)) {
                text.append(' ').append(Describer.formatValue(value));
            }
        }
    }

    /**
     * @return whether its name, type and values, and the types and values of
     *         its objects have all words
     */
    public boolean matches(final Evidence evidence) {
        if(isEmpty()) {
            return true;
        }
        final StringBuilder text = new StringBuilder();
        if(evidence.getName() != null) {
            text.append(evidence.getName());
        }
        if(evidence.getType() != null) {
            text.append(' ').append(evidence.getType());
        }
        append(text, evidence.getValues());
        append(text, evidence.getNote());
        for(final Instance instance : evidence.getSnippet().getInstances()) {
            text.append(' ').append(instance.getType());
            append(text, instance.getValues());
            append(text, instance.getNote());
        }
        return in(text);
    }

    /** @return whether its type, values and notes have all words */
    public boolean matches(final Entity entity) {
        if(isEmpty()) {
            return true;
        }
        final StringBuilder text = new StringBuilder(entity.getType());
        for(int i=0; i<entity.getAttributes().size(); ++i) {
            for(final StatedValue value : entity.getValues(i)) {
                text.append(' ').append(value);
            }
        }
        for(final Member member : entity.getMembers()) {
            append(text, member.getInstance().getNote());
        }
        for(final Link link : entity.getLinks()) {
            append(text, link.getNote());
        }
        return in(text);
    }



    @Override
    public int hashCode() {
        return Arrays.hashCode(words);
    }

    @Override
    public boolean equals(final Object obj) {
        return obj instanceof Search && Arrays.equals(words, ((Search)obj).words);
    }

    @Override
    public String toString() {
        return String.join(" ", words);
    }
}
