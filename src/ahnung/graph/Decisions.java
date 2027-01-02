package ahnung.graph;

import ahnung.evidence.Evidence;
import ahnung.evidence.Instance;
import ahnung.evidence.Page;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;



/**
 * What merging and separating by hand decides about the objects, and what
 * stays of the decisions when the evidence changes.
 */
public final class Decisions {
    private Decisions() { }



    /** @return the objects merged into the entities */
    static Set<InstanceKey> keysOf(final Collection<Entity> entities) {
        final Set<InstanceKey> keys = new LinkedHashSet<>();
        for(final Entity entity : entities) {
            entity.getMembers().forEach(member -> keys.add(member.getKey()));
        }
        return keys;
    }

    /** @return the decisions that some of the objects differ: declaring all the same takes them back */
    static List<Decision> overruled(final Set<InstanceKey> keys, final Collection<Decision> decisions) {
        final List<Decision> overruled = new ArrayList<>();
        for(final Decision decision : decisions) {
            if(decision.getKind()==Decision.Kind.DISTINCT
                    && keys.contains(decision.getFirst()) && keys.contains(decision.getSecond())) {
                overruled.add(decision);
            }
        }
        return overruled;
    }

    /** @return the decision, or the earlier one saying the same: it has its own note */
    private static Decision orEarlier(final Decision decision, final Collection<Decision> earlier) {
        for(final Decision other : earlier) {
            if(other.getKind()==decision.getKind() && other.isAboutSamePair(decision)) {
                return other;
            }
        }
        return decision;
    }

    /**
     * @param note on the decisions, nullable
     * @param earlier the decisions so far: those saying the same stay as they are
     * @return decisions that all the objects are the same: not only one of
     *         each entity merged, the others may fit nothing any more once
     *         the entities conflict
     */
    static List<Decision> same(final Collection<InstanceKey> keys, final String note,
                               final Collection<Decision> earlier) {
        final List<Decision> same = new ArrayList<>();
        InstanceKey first = null;
        for(final InstanceKey key : keys) {
            if(first == null) {
                first = key;
            } else {
                same.add(orEarlier(new Decision(Decision.Kind.SAME, first, key, note), earlier));
            }
        }
        return same;
    }

    /**
     * @param note on the decisions, nullable
     * @return decisions that none of the objects is the same as one of the others
     */
    static List<Decision> different(final Collection<InstanceKey> keys, final Collection<InstanceKey> others,
                                    final String note) {
        final List<Decision> different = new ArrayList<>();
        for(final InstanceKey key : keys) {
            for(final InstanceKey other : others) {
                different.add(new Decision(Decision.Kind.DISTINCT, key, other, note));
            }
        }
        return different;
    }

    /**
     * @param apart objects of the entity that aren't the same as its others,
     *        but still as each other
     * @param note on the decisions, nullable
     * @param earlier the decisions so far
     * @return the decisions to add
     */
    static List<Decision> separate(final Entity entity, final Set<InstanceKey> apart, final String note,
                                   final Collection<Decision> earlier) {
        final Set<InstanceKey> others = keysOf(Collections.singleton(entity));
        others.removeAll(apart);
        final List<Decision> result = different(apart, others, note);
        //both sides may have been declared the same only by way of the other one
        for(final Decision decision : earlier) {
            if(decision.getKind()==Decision.Kind.SAME
                    && (apart.contains(decision.getFirst()) && others.contains(decision.getSecond())
                        || others.contains(decision.getFirst()) && apart.contains(decision.getSecond()))) {
                result.addAll(same(others, decision.getNote(), earlier));
                result.addAll(same(apart, decision.getNote(), earlier));
                break;
            }
        }
        return result;
    }



    /** @return the decisions about objects of the evidence */
    public static List<Decision> about(final Collection<Evidence> evidence, final Collection<Decision> decisions) {
        if(decisions.isEmpty()) {
            return Collections.emptyList();
        }
        final Set<InstanceKey> keys = new HashSet<>();
        for(final Evidence e : evidence) {
            for(final Page page : e.getPages()) {
                for(final Instance instance : page.getSnippet().getInstances()) {
                    keys.add(new InstanceKey(page.getId(), instance.getId()));
                }
            }
        }
        final List<Decision> result = new ArrayList<>();
        for(final Decision decision : decisions) {
            if(keys.contains(decision.getFirst()) && keys.contains(decision.getSecond())) {
                result.add(decision);
            }
        }
        return result;
    }

    /**
     * @param idMapping old id to new one for the objects of the page that are still there
     * @return the decisions following the objects of the page to their new
     *         ids, without those about others of it
     */
    public static List<Decision> remap(final Collection<Decision> decisions, final String pageId,
                                       final Map<Integer, Integer> idMapping) {
        final List<Decision> result = new ArrayList<>();
        for(final Decision decision : decisions) {
            final InstanceKey first = remap(decision.getFirst(), pageId, idMapping);
            final InstanceKey second = remap(decision.getSecond(), pageId, idMapping);
            if(first!=null && second!=null && !first.equals(second)) {
                result.add(new Decision(decision.getKind(), first, second, decision.getNote()));
            }
        }
        return result;
    }

    /** @return the object's key now, null if it's gone */
    private static InstanceKey remap(final InstanceKey key, final String pageId, final Map<Integer, Integer> idMapping) {
        if(!key.getPageId().equals(pageId)) {
            return key;
        }
        final Integer id = idMapping.get(key.getInstanceId());
        return id!=null ? new InstanceKey(pageId, id) : null;
    }
}
