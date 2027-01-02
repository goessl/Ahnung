package ahnung.graph;

import java.util.Objects;



/**
 * Globally unique, stable address of an instance: the id of the page stating
 * it and the instance id within that page.
 */
public final class InstanceKey implements Comparable<InstanceKey> {

    private final String pageId;
    private final int instanceId;



    public InstanceKey(final String pageId, final int instanceId)
            throws NullPointerException {
        this.pageId = Objects.requireNonNull(pageId);
        this.instanceId = instanceId;
    }



    public String getPageId() {
        return pageId;
    }

    public int getInstanceId() {
        return instanceId;
    }



    @Override
    public int compareTo(final InstanceKey other) {
        final int c = pageId.compareTo(other.pageId);
        return c!=0 ? c : Integer.compare(instanceId, other.instanceId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(pageId, instanceId);
    }

    @Override
    public boolean equals(final Object obj) {
        if(this == obj) {
            return true;
        }
        if(obj==null || getClass()!=obj.getClass()) {
            return false;
        }
        final InstanceKey other = (InstanceKey)obj;
        return instanceId == other.instanceId
                && pageId.equals(other.pageId);
    }

    @Override
    public String toString() {
        return pageId + "#" + instanceId;
    }
}
