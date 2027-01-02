package ahnung.graph;

import ahnung.evidence.Evidence;
import ahnung.evidence.Page;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;
import java.util.function.Function;



/**
 * A node of the knowledge graph: the objects of all evidence that describe the
 * same thing, merged.
 */
public final class Entity {

    private final String type;
    private final List<String> attributes;
    private final List<Member> members;
    private final List<List<StatedValue>> values;
    /** per attribute: the referenced entities, with the pages stating so */
    private final List<Map<Entity, List<Page>>> references = new ArrayList<>();
    private final List<Link> links;



    Entity(final String type, final List<String> attributes,
           final List<Member> members, final List<List<StatedValue>> values, final List<Link> links) {
        this.type = type;
        this.attributes = Collections.unmodifiableList(attributes);
        this.members = Collections.unmodifiableList(members);
        this.values = values;
        this.links = Collections.unmodifiableList(links);
        for(int i=0; i<attributes.size(); ++i) {
            references.add(new LinkedHashMap<>());
        }
    }

    void addReference(final int attribute, final Entity target, final Page page) {
        final List<Page> stating = references.get(attribute).computeIfAbsent(target, k -> new ArrayList<>());
        if(!stating.contains(page)) {
            stating.add(page);
        }
    }



    /** @return the type name of the objects */
    public String getType() {
        return type;
    }

    /**
     * @return the attributes of the object type, then those the members
     *         have besides, in the order they appear; the indices of the
     *         other methods
     */
    public List<String> getAttributes() {
        return attributes;
    }

    /**
     * @param attribute nullable attribute name
     * @return its index, -1 if the entity hasn't got it
     */
    public int indexOf(final String attribute) {
        return attributes.indexOf(attribute);
    }

    /**
     * @return the merged objects, in evidence order, never empty
     */
    public List<Member> getMembers() {
        return members;
    }

    /**
     * @return key of the first member, an id that is as stable as possible
     */
    public InstanceKey getKey() {
        return members.get(0).getKey();
    }

    /**
     * @param attribute attribute index
     * @return distinct texts, more than one only after manual merges, empty if unknown or a reference
     */
    public List<StatedValue> getValues(final int attribute) {
        return Collections.unmodifiableList(values.get(attribute));
    }

    /**
     * @param attribute nullable attribute name
     * @return its values, empty if the entity hasn't got it
     */
    public List<StatedValue> getValues(final String attribute) {
        final int index = indexOf(attribute);
        return index>=0 ? getValues(index) : Collections.<StatedValue>emptyList();
    }

    /**
     * @param attribute attribute index
     * @return the referenced entity, the first one if the evidence
     *         conflicts, null if unknown or not a reference
     */
    public Entity getReference(final int attribute) {
        final List<Entity> targets = getReferences(attribute);
        return targets.isEmpty() ? null : targets.get(0);
    }

    /**
     * @param attribute attribute index
     * @return the referenced entities: one, more than one only after manual
     *         merges of what refers to different things, empty if unknown
     */
    public List<Entity> getReferences(final int attribute) {
        return new ArrayList<>(references.get(attribute).keySet());
    }

    /**
     * @param attribute attribute index
     * @param target one of its {@link #getReferences}
     * @return the pages stating this reference
     */
    public List<Page> getReferencePages(final int attribute, final Entity target) {
        return Collections.unmodifiableList(references.get(attribute).get(target));
    }

    /** @return why its objects are the same, connecting all of them */
    public List<Link> getLinks() {
        return links;
    }

    /** @return whether an object has a note; notes never conflict */
    public boolean hasNote() {
        for(final Member member : members) {
            if(member.getInstance().getNote() != null) {
                return true;
            }
        }
        return false;
    }

    /** @return whether evidence states different things */
    public boolean hasConflict(final int attribute) {
        return hasConflictingValues(attribute) || references.get(attribute).size()>1;
    }

    boolean hasConflictingValues(final int attribute) {
        return values.get(attribute).size() > 1;
    }

    public boolean hasConflict() {
        for(int i=0; i<values.size(); ++i) {
            if(hasConflict(i)) {
                return true;
            }
        }
        return false;
    }

    /**
     * @return distinct evidence of the members as listed, pages or the
     *         documents they are in, in order
     */
    public List<Evidence> getEvidence() {
        return distinct(Member::getEvidence);
    }

    /** @return distinct pages of the members, in order */
    public List<Page> getPages() {
        return distinct(Member::getPage);
    }

    /** The members are in evidence order: the same is one after the other. */
    private <E extends Evidence> List<E> distinct(final Function<Member, E> of) {
        final List<E> result = new ArrayList<>();
        for(final Member member : members) {
            final E evidence = of.apply(member);
            if(result.isEmpty() || result.get(result.size() - 1)!=evidence) {
                result.add(evidence);
            }
        }
        return result;
    }

    /**
     * An entity without texts of its own is described by what it refers to: an
     * event by its date and place.
     *
     * @return its texts in attribute order, e.g. "Paul Huber", else those of
     *         the entities it refers to, e.g. "1820 1 2, St. Andrä"; several
     *         of one attribute joined by '|', maybe empty
     */
    public String getLabel() {
        return getLabel(Collections.newSetFromMap(new IdentityHashMap<>()));
    }

    /** @param described the entities described already: they may refer to each other */
    private String getLabel(final Set<Entity> described) {
        described.add(this);
        final String texts = getTexts();
        if(!texts.trim().isEmpty()) {
            return texts;
        }
        final StringJoiner joiner = new StringJoiner(", ");
        for(final Map<Entity, List<Page>> targets : references) {
            final StringJoiner alternatives = new StringJoiner("|");
            alternatives.setEmptyValue("");
            for(final Entity target : targets.keySet()) {
                final String label = described.contains(target) ? "" : target.getLabel(described);
                if(!label.isEmpty()) {
                    alternatives.add(label);
                }
            }
            if(alternatives.length() > 0) {
                joiner.add(alternatives.toString());
            }
        }
        return joiner.toString();
    }

    /** @return the values except references, several of one attribute joined by '|' */
    private String getTexts() {
        final StringJoiner joiner = new StringJoiner(" ");
        for(int i=0; i<values.size(); ++i) {
            final List<StatedValue> list = values.get(i);
            if(!list.isEmpty()) {
                final StringJoiner alternatives = new StringJoiner("|");
                for(final StatedValue value : list) {
                    alternatives.add(value.toString());
                }
                joiner.add(alternatives.toString());
            }
        }
        return joiner.toString();
    }

    @Override
    public String toString() {
        final String label = getLabel();
        return type + (label.isEmpty() ? "" : ": " + label);
    }
}
