package ahnung.graph;

import ahnung.evidence.Evidence;
import ahnung.evidence.Instance;
import ahnung.evidence.Reference;



/**
 * An instance of one evidence that went into an {@link Entity}.
 */
public final class Member {

    private final Evidence evidence;
    private final Instance instance;
    private final InstanceKey key;



    Member(final Evidence evidence, final Instance instance) {
        this.evidence = evidence;
        this.instance = instance;
        this.key = new InstanceKey(evidence.getId(), instance.getId());
    }



    public Evidence getEvidence() {
        return evidence;
    }

    public Instance getInstance() {
        return instance;
    }

    public InstanceKey getKey() {
        return key;
    }

    /** @return the object that the attribute refers to, null if it's no reference */
    public InstanceKey getTarget(final String attribute) {
        final Object value = instance.get(attribute);
        return value instanceof Reference
                ? new InstanceKey(evidence.getId(), ((Reference)value).getTarget()) : null;
    }



    @Override
    public String toString() {
        return evidence + " #" + instance.getId();
    }
}
