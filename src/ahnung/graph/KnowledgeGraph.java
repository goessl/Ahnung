package ahnung.graph;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;



/**
 * The result of stitching all snippets: merged entities connected by
 * references.
 */
public final class KnowledgeGraph {

    public static final KnowledgeGraph EMPTY =
            new KnowledgeGraph(Collections.<Entity>emptyList(), 0, 0,
                               Collections::<PossibleMatch>emptyList);



    private final List<Entity> entities;
    private final Map<InstanceKey, Entity> byKey = new HashMap<>();
    private final int instanceCount, evidenceCount;
    /** finds the possible matches when they are needed first, null afterwards */
    private Supplier<List<PossibleMatch>> finder;
    private List<PossibleMatch> possibleMatches = null;



    KnowledgeGraph(final List<Entity> entities,
                   final int instanceCount, final int evidenceCount,
                   final Supplier<List<PossibleMatch>> finder) {
        this.entities = Collections.unmodifiableList(entities);
        this.instanceCount = instanceCount;
        this.evidenceCount = evidenceCount;
        this.finder = finder;
        for(final Entity entity : entities) {
            for(final Member member : entity.getMembers()) {
                byKey.put(member.getKey(), entity);
            }
        }
    }



    public List<Entity> getEntities() {
        return entities;
    }

    /**
     * @param key instance key
     * @return the entity the instance was merged into, null if unknown
     */
    public Entity getEntity(final InstanceKey key) {
        return byKey.get(key);
    }

    /**
     * @return number of instances in all evidence
     */
    public int getInstanceCount() {
        return instanceCount;
    }

    public int getEvidenceCount() {
        return evidenceCount;
    }

    /**
     * @return entities that may be the same but weren't merged, for the user
     *         to decide, the closest first; found when called first
     */
    public synchronized List<PossibleMatch> getPossibleMatches() {
        if(possibleMatches == null) {
            possibleMatches = Collections.unmodifiableList(finder.get());
            finder = null;
        }
        return possibleMatches;
    }
}
