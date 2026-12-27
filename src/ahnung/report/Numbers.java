package ahnung.report;

import ahnung.evidence.Evidence;
import ahnung.graph.Entity;
import ahnung.graph.InstanceKey;
import ahnung.graph.Member;
import ahnung.graph.StatedValue;
import ahnung.schema.Primitive;
import ahnung.schema.Schema;
import ahnung.schema.Type;
import java.text.Collator;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static ahnung.report.Page.text;



/**
 * Numbers evidence as in its list, E1, E2, …, objects as in their evidence,
 * E1 #2, and entities per type in the order of their values, Person 1,
 * Person 2, …; everything refers to them by these numbers.
 */
final class Numbers {

    private final Map<String, Integer> evidence = new HashMap<>();
    /** by type name, in the schema's order */
    private final Map<String, List<Entity>> entities = new LinkedHashMap<>();
    private final Map<Entity, String> names = new IdentityHashMap<>();
    private final Map<Entity, Integer> ids = new IdentityHashMap<>();



    Numbers(final Schema schema, final List<Evidence> evidence, final List<Entity> entities) {
        for(final Evidence e : evidence) {
            this.evidence.put(e.getId(), this.evidence.size() + 1);
        }
        for(final Type type : schema.getObjectTypes()) {
            this.entities.put(type.getName(), new ArrayList<>());
        }
        for(final Entity entity : entities) {
            this.entities.computeIfAbsent(entity.getType(), k -> new ArrayList<>()).add(entity);
        }
        this.entities.values().removeIf(List::isEmpty);
        final Collator collator = Collator.getInstance();
        for(final Map.Entry<String, List<Entity>> entry : this.entities.entrySet()) {
            Collections.sort(entry.getValue(), (a, b) -> compare(collator, a, b));
            for(final Entity entity : entry.getValue()) {
                ids.put(entity, ids.size() + 1);
                names.put(entity, entry.getKey() + " " + (entry.getValue().indexOf(entity) + 1));
            }
        }
    }

    /** By their values in the order of the attributes, dates by time and numbers by size; unknown ones last. */
    private static int compare(final Collator collator, final Entity a, final Entity b) {
        for(int i=0; i<Math.max(a.getAttributes().size(), b.getAttributes().size()); ++i) {
            final int order = compare(collator, first(a, i), first(b, i));
            if(order != 0) {
                return order;
            }
        }
        return 0;
    }

    /** @return null if unknown: objects may have attributes of their own, others don't have */
    private static Object first(final Entity entity, final int attribute) {
        if(attribute >= entity.getAttributes().size()) {
            return null;
        }
        final List<StatedValue> values = entity.getValues(attribute);
        return values.isEmpty() ? null : values.get(0).getValue();
    }

    private static int compare(final Collator collator, final Object a, final Object b) {
        if(a==null || b==null) {
            return a==b ? 0 : a==null ? 1 : -1;
        }
        if(a instanceof LocalDate && b instanceof LocalDate) {
            return ((LocalDate)a).compareTo((LocalDate)b);
        }
        if(a instanceof Long && b instanceof Long) {
            return ((Long)a).compareTo((Long)b);
        }
        final int order = Primitive.ofValue(b).compareTo(Primitive.ofValue(a)); //dates, numbers, texts
        return order!=0 ? order : collator.compare(a.toString(), b.toString());
    }



    /** @return the entities in their order, by type name */
    Map<String, List<Entity>> getEntities() {
        return entities;
    }

    /** @return e.g. "E12" */
    String of(final Evidence evidence) {
        return "E" + this.evidence.get(evidence.getId());
    }

    /** @return the name of its place in the page */
    String anchor(final Evidence evidence) {
        return "e" + this.evidence.get(evidence.getId());
    }

    String anchor(final InstanceKey key) {
        return "e" + evidence.get(key.getEvidenceId()) + "-" + key.getInstanceId();
    }

    /** @return e.g. "Person 7" */
    String of(final Entity entity) {
        return names.get(entity);
    }

    String anchor(final Entity entity) {
        return "n" + ids.get(entity);
    }



    String link(final Evidence evidence) {
        return "<a href=\"#" + anchor(evidence) + "\">" + of(evidence) + "</a>";
    }

    /** @return a link to the object in its evidence, e.g. "E12 #3" */
    String link(final InstanceKey key) {
        return "<a class=\"source\" href=\"#" + anchor(key) + "\">E" + evidence.get(key.getEvidenceId())
                + "&#160;#" + key.getInstanceId() + "</a>";
    }

    String link(final Member member) {
        return link(member.getKey());
    }

    /** @return a link with its values, e.g. "Person 7: Paul Huber" */
    String link(final Entity entity) {
        final String label = entity.getLabel();
        return "<a href=\"#" + anchor(entity) + "\">" + text(of(entity)) + "</a>"
                + (label.isEmpty() ? "" : ": " + text(label));
    }
}
