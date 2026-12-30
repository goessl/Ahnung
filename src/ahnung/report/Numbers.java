package ahnung.report;

import ahnung.evidence.Evidence;
import ahnung.graph.Entity;
import ahnung.graph.InstanceKey;
import ahnung.graph.Member;
import ahnung.graph.StatedValue;
import ahnung.schema.Schema;
import ahnung.schema.Type;
import java.math.BigInteger;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static ahnung.report.ReportPage.text;



/**
 * Numbers evidence as in its list, E1, E2, …, the pages of a document in
 * their order, E2.1, E2.2, …, objects as on their page, E1 #2, and entities per
 * type in the order of their values, Person 1, Person 2, …; everything refers
 * to them by these numbers.
 */
final class Numbers {

    private static final Pattern NUMBER = Pattern.compile("[0-9]+");
    /** how far references are followed to compare, e.g. from a person to the birth and its date */
    private static final int MAX_DEPTH = 2;

    /** without E, by id: "2" or "2.1" */
    private final Map<String, String> evidence = new HashMap<>();
    /** by type name, in the schema's order */
    private final Map<String, List<Entity>> entities = new LinkedHashMap<>();
    private final Map<Entity, String> names = new IdentityHashMap<>();
    private final Map<Entity, Integer> ids = new IdentityHashMap<>();



    Numbers(final Schema schema, final List<Evidence> evidence, final List<Entity> entities) {
        for(int i=0; i<evidence.size(); ++i) {
            final Evidence e = evidence.get(i);
            for(int j=0; j<e.getPages().size(); ++j) {
                this.evidence.put(e.getPages().get(j).getId(), (i + 1) + "." + (j + 1));
            }
            this.evidence.put(e.getId(), "" + (i + 1)); //a page on its own is its only page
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
            Collections.sort(entry.getValue(), (a, b) -> compare(collator, a, b, MAX_DEPTH));
            int number = 0;
            for(final Entity entity : entry.getValue()) {
                ids.put(entity, ids.size() + 1);
                names.put(entity, entry.getKey() + " " + ++number);
            }
        }
    }

    /**
     * By their values in the order of the attributes, unknown ones last: texts,
     * then references by what they refer to, so events are in the order of time.
     *
     * @param depth how far to follow references
     */
    private static int compare(final Collator collator, final Entity a, final Entity b, final int depth) {
        if(a == b) {
            return 0;
        }
        for(int i=0; i<Math.max(a.getAttributes().size(), b.getAttributes().size()); ++i) {
            final Object x = first(a, i), y = first(b, i);
            int order = Integer.compare(rank(x), rank(y));
            if(order==0 && x instanceof String) {
                order = compare(collator, (String)x, (String)y);
            } else if(order==0 && x!=null && depth>0) {
                order = compare(collator, (Entity)x, (Entity)y, depth - 1);
            }
            if(order != 0) {
                return order;
            }
        }
        return 0;
    }

    /**
     * @return a text or the entity referred to, null if unknown: objects may
     *         have attributes of their own, others don't have
     */
    private static Object first(final Entity entity, final int attribute) {
        if(attribute >= entity.getAttributes().size()) {
            return null;
        }
        final List<StatedValue> values = entity.getValues(attribute);
        return values.isEmpty() ? entity.getReference(attribute) : values.get(0).getValue();
    }

    private static int rank(final Object value) {
        return value instanceof String ? 0 : value!=null ? 1 : 2;
    }

    /** Numbers by size, before other texts. */
    private static int compare(final Collator collator, final String a, final String b) {
        final boolean x = NUMBER.matcher(a).matches(), y = NUMBER.matcher(b).matches();
        return x && y ? new BigInteger(a).compareTo(new BigInteger(b)) : x!=y ? x ? -1 : 1 : collator.compare(a, b);
    }



    /** @return the entities in their order, by type name */
    Map<String, List<Entity>> getEntities() {
        return entities;
    }

    /** @return e.g. "E12", "E12.3" for a page of a document */
    String of(final Evidence evidence) {
        return "E" + this.evidence.get(evidence.getId());
    }

    /** @return the name of its place in the page */
    String anchor(final Evidence evidence) {
        return "e" + this.evidence.get(evidence.getId());
    }

    String anchor(final InstanceKey key) {
        return "e" + evidence.get(key.getPageId()) + "-" + key.getInstanceId();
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

    /** @return a link to the object on its page, e.g. "E12 #3" */
    String link(final InstanceKey key) {
        return "<a class=\"source\" href=\"#" + anchor(key) + "\">E" + evidence.get(key.getPageId())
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
