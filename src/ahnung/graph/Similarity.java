package ahnung.graph;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;



/**
 * Whether two different values may mean the same, misread or spelled another
 * way: "Huber" and "Hueber", "Schmidt" and "Schmid", the days 12 and 17. It
 * only suggests, {@link Merger} never merges because of it.
 * <p>
 * Values are given normalised, see {@link Merger#normalize}.
 */
final class Similarity {

    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern NEITHER = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final Pattern NO_DIGITS = Pattern.compile("\\P{N}+");
    private static final Pattern REPEATED = Pattern.compile("(\\p{L})\\1+");
    /** shorter ones are only similar if they are spelled another way */
    private static final int MIN_LENGTH = 4;
    /** longer ones are no numbers to count with */
    private static final Pattern NUMBER = Pattern.compile("s:[0-9]{1,9}");
    /** between numbers easily taken for each other, e.g. the days of birth and baptism */
    private static final int NEAR = 7;

    /** spellings by normalised text, folding takes long */
    private final Map<String, String> folded = new HashMap<>();



    /**
     * @param value normalised text
     * @return the same for spellings that mostly mean the same: without
     *         accents and double letters, "ue" as "u", "th" as "t", …
     */
    String fold(final String value) {
        return folded.computeIfAbsent(value, v -> {
            String s = v.substring(2).toLowerCase(Locale.ROOT).replace("ß", "ss");
            s = MARKS.matcher(Normalizer.normalize(s, Normalizer.Form.NFD)).replaceAll("");
            s = NEITHER.matcher(s).replaceAll("");
            s = s.replace("ae", "a").replace("oe", "o").replace("ue", "u")
                 .replace("ph", "f").replace("th", "t").replace("dt", "t")
                 .replace("ck", "k").replace("c", "k").replace("y", "i").replace("v", "f").replace("w", "v");
            return REPEATED.matcher(s).replaceAll("$1");
        });
    }

    /** @return whether it's a text, not a reference */
    static boolean isText(final String value) {
        return value.startsWith("s:");
    }

    /**
     * @return keys two texts have in common if they are similar, besides
     *         others: the spelling, and it without each of its letters
     */
    Collection<String> keys(final String text) {
        final String s = fold(text);
        if(s.length() < MIN_LENGTH) {
            return Collections.singletonList(s);
        }
        final List<String> keys = new ArrayList<>(s.length() + 1);
        keys.add(s);
        for(int i=0; i<s.length(); ++i) {
            if(i==0 || s.charAt(i)!=s.charAt(i-1)) {
                keys.add(s.substring(0, i) + s.substring(i + 1));
            }
        }
        return keys;
    }

    /**
     * @return whether they may mean the same, also if they are equal
     */
    boolean isSimilar(final String a, final String b) {
        if(a.equals(b)) {
            return true;
        }
        final String x = fold(a), y = fold(b);
        if(x.isEmpty() || y.isEmpty()) {
            return false;
        }
        if(x.equals(y)) {
            return true;
        }
        if(Math.min(x.length(), y.length()) < MIN_LENGTH
                || !NO_DIGITS.matcher(x).replaceAll("").equals(NO_DIGITS.matcher(y).replaceAll(""))) {
            return false; //house 12 isn't house 13
        }
        return distance(x, y) <= 1;
    }

    /**
     * Too much to suggest something for it alone, house 12 isn't house 13.
     *
     * @return whether both are numbers, near each other or with one digit misread
     */
    static boolean isNearNumber(final String a, final String b) {
        if(!NUMBER.matcher(a).matches() || !NUMBER.matcher(b).matches()) {
            return false;
        }
        if(Math.abs(Integer.parseInt(a.substring(2)) - Integer.parseInt(b.substring(2))) <= NEAR) {
            return true;
        }
        int different = Math.abs(a.length() - b.length());
        for(int i=0; i<Math.min(a.length(), b.length()); ++i) {
            different += a.charAt(i)!=b.charAt(i) ? 1 : 0;
        }
        return different <= 1;
    }

    /** @return letters to add, leave out, replace or swap with the next one to make them equal */
    static int distance(final String a, final String b) {
        int[] before = new int[b.length() + 1], last = new int[b.length() + 1], row = new int[b.length() + 1];
        for(int j=0; j<=b.length(); ++j) {
            last[j] = j;
        }
        for(int i=1; i<=a.length(); ++i) {
            row[0] = i;
            for(int j=1; j<=b.length(); ++j) {
                final boolean equal = a.charAt(i-1) == b.charAt(j-1);
                row[j] = Math.min(Math.min(row[j-1], last[j]) + 1, last[j-1] + (equal ? 0 : 1));
                if(i>1 && j>1 && a.charAt(i-1)==b.charAt(j-2) && a.charAt(i-2)==b.charAt(j-1)) {
                    row[j] = Math.min(row[j], before[j-2] + 1);
                }
            }
            final int[] free = before;
            before = last;
            last = row;
            row = free;
        }
        return last[b.length()];
    }
}
