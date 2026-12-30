package ahnung;

import ahnung.evidence.Document;
import ahnung.evidence.Evidence;
import ahnung.evidence.Instance;
import ahnung.evidence.Page;
import ahnung.evidence.Reference;
import ahnung.graph.Entity;
import ahnung.graph.Link;
import ahnung.graph.Member;
import ahnung.graph.StatedValue;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;



/**
 * What the user searches for: words that all have to be found, ignoring case
 * and accents, in the text of evidence or entities. Types count as text, so
 * "Person Huber" finds persons named Huber and "Date 1850" the dates of that
 * year.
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

    /** @param part nullable */
    private static void append(final StringBuilder text, final String part) {
        if(part != null) {
            text.append(' ').append(part);
        }
    }

    private static void append(final StringBuilder text, final Map<String, ?> values) {
        for(final Object value : values.values()) {
            if(!(value instanceof Reference)) {
                text.append(' ').append(value);
            }
        }
    }

    /** Type, values and note, without those of a document's pages. */
    private static void append(final StringBuilder text, final Evidence evidence) {
        append(text, evidence.getType());
        append(text, evidence.getValues());
        append(text, evidence.getNote());
    }

    /**
     * @return whether its type, values and note, and the types, values
     *         and notes of its objects have all words. In a document they are
     *         on one page or say what the document is: "Taufbuch Huber"
     *         finds the document Taufbuch with a page about a Huber.
     */
    public boolean matches(final Evidence evidence) {
        final StringBuilder own = new StringBuilder();
        append(own, evidence);
        if(in(own)) {
            return true;
        }
        return evidence.getPages().stream().anyMatch(page -> in(own, evidence, page));
    }

    /** @return whether the text of the evidence itself together with that of one of its pages has all words */
    private boolean in(final StringBuilder own, final Evidence evidence, final Page page) {
        final StringBuilder text = new StringBuilder(own);
        if(page != evidence) {
            append(text, page);
        }
        for(final Instance instance : page.getSnippet().getInstances()) {
            append(text, instance.getType());
            append(text, instance.getValues());
            append(text, instance.getNote());
        }
        return in(text);
    }

    /**
     * @param document a document that {@link #matches}
     * @return the pages it's found for, null if it's for what it is itself
     */
    public List<Page> getPages(final Document document) {
        final StringBuilder own = new StringBuilder();
        append(own, document);
        return in(own) ? null : document.getPages().stream()
                .filter(page -> in(own, document, page)).collect(Collectors.toList());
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
