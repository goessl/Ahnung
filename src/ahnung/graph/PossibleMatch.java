package ahnung.graph;

import java.util.Collections;
import java.util.List;



/**
 * Two entities that may be the same, but weren't merged: they differ only a
 * little, or fit others contradicting each other as well. The user decides.
 * <p>
 * Immutable.
 */
public final class PossibleMatch {

    private final Entity first, second;
    private final List<String> agreeing, differing;
    private final int score;

    /**
     * @param agreeing what both state, e.g. "forename Paul"
     * @param differing where they differ, e.g. "surname: Huber / Hueber"
     * @param score how much speaks for it
     */
    PossibleMatch(final Entity first, final Entity second, final List<String> agreeing,
                  final List<String> differing, final int score) {
        this.first = first;
        this.second = second;
        this.agreeing = Collections.unmodifiableList(agreeing);
        this.differing = Collections.unmodifiableList(differing);
        this.score = score;
    }



    public Entity getFirst() {
        return first;
    }

    public Entity getSecond() {
        return second;
    }

    /** @return what both state, also of what they refer to, e.g. "forename Paul" */
    public List<String> getAgreeing() {
        return agreeing;
    }

    /**
     * @return where they differ, also in what they refer to, e.g. "surname:
     *         Huber / Hueber"; empty if they fit, but others do too
     */
    public List<String> getDiffering() {
        return differing;
    }

    int getScore() {
        return score;
    }

    /** @return e.g. "Person: Paul Huber ~ Person: Paul Hueber [surname: Huber / Hueber]" */
    @Override
    public String toString() {
        return first + " ~ " + second + " " + differing;
    }
}
