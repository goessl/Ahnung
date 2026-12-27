package ahnung.graph;

import java.util.Collections;
import java.util.List;
import java.util.Objects;



/**
 * Why two objects of an {@link Entity} are the same. The links of an entity
 * connect all its objects, without circles: one less than it has objects.
 * <p>
 * Immutable.
 */
public final class Link {

    public enum Reason {
        /** they agree on values or refer to the same, and nothing contradicts */
        VALUES,
        /** decided by hand */
        DECISION,
        /** the same thing refers to both, e.g. they are the birth of the same person */
        REFERENCE
    }



    private final Reason reason;
    private final Member first, second;
    private final List<String> attributes;
    private final Member referring;
    private final String note;

    /**
     * @param attributes for VALUES those agreed on, for REFERENCE the one referring
     * @param referring for REFERENCE an object referring to the first one, else null
     * @param note for DECISION its note, else null
     */
    Link(final Reason reason, final Member first, final Member second,
         final List<String> attributes, final Member referring, final String note) {
        this.reason = Objects.requireNonNull(reason);
        this.first = Objects.requireNonNull(first);
        this.second = Objects.requireNonNull(second);
        this.attributes = Collections.unmodifiableList(attributes);
        this.referring = referring;
        this.note = note;
    }



    public Reason getReason() {
        return reason;
    }

    public Member getFirst() {
        return first;
    }

    public Member getSecond() {
        return second;
    }

    /**
     * @return the attributes both agree on; if they are the same because of
     *         {@link #getReferring}, the attribute referring to them
     */
    public List<String> getAttributes() {
        return attributes;
    }

    /**
     * @return an object referring to the first one, merged with one referring
     *         to the second one; null if that's not the reason
     */
    public Member getReferring() {
        return referring;
    }

    /** @return the note on the decision, null if there is none */
    public String getNote() {
        return note;
    }

    /** @return e.g. "a #1 = b #2: VALUES [forename, surname]" */
    @Override
    public String toString() {
        return first + " = " + second + ": " + reason + (attributes.isEmpty() ? "" : " " + attributes)
                + (referring!=null ? " of " + referring : "");
    }
}
