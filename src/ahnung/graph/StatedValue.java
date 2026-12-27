package ahnung.graph;

import ahnung.evidence.Describer;
import ahnung.evidence.Evidence;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;



/**
 * A value of an attribute of an {@link Entity} with the evidence stating it.
 */
public final class StatedValue {

    private final Object value;
    private final List<Member> members = new ArrayList<>();
    private final List<Evidence> evidence = new ArrayList<>();



    StatedValue(final Object value) {
        this.value = value;
    }

    void add(final Member member) {
        members.add(member);
        final Evidence stating = member.getEvidence();
        if(!evidence.contains(stating)) {
            evidence.add(stating);
        }
    }



    /**
     * @return the value as written in the first evidence stating it
     */
    public Object getValue() {
        return value;
    }

    /** @return the objects stating it, maybe written differently, in evidence order */
    public List<Member> getMembers() {
        return Collections.unmodifiableList(members);
    }

    /** @return the evidence stating it, in evidence order */
    public List<Evidence> getEvidence() {
        return Collections.unmodifiableList(evidence);
    }

    @Override
    public String toString() {
        return Describer.formatValue(value);
    }
}
