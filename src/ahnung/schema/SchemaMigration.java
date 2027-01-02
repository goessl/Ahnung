package ahnung.schema;

import ahnung.evidence.Document;
import ahnung.evidence.Evidence;
import ahnung.evidence.Page;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;



/**
 * Fits evidence to (changed) evidence types. Values are never dropped:
 * evidence types are templates like object types. Values of attributes the
 * type hasn't got are the evidence's own. Evidence of a type the schema hasn't
 * got any more loses its type, its values stay as its own.
 * <p>
 * Objects are never touched.
 */
public final class SchemaMigration {
    private SchemaMigration() { }



    /**
     * @param schema target schema
     * @param evidence evidence to check
     * @return the evidence and pages of documents that would lose their type, for the user; empty if none would
     */
    public static List<String> check(final Schema schema, final List<Evidence> evidence) {
        final List<String> problems = new ArrayList<>();
        for(final Evidence e : evidence) {
            for(final Evidence part : e.getParts()) {
                if(part.getType()!=null && schema.getEvidenceType(part.getType())==null) {
                    problems.add(e.nameOf(part) + ": the type " + part.getType() + " is gone, its values stay");
                }
            }
        }
        return problems;
    }

    /**
     * @param schema target schema
     * @param evidence evidence to fit
     * @return fitted evidence, the elements that fit as they were
     */
    public static List<Evidence> apply(final Schema schema, final List<Evidence> evidence) {
        final List<Evidence> result = new ArrayList<>();
        for(final Evidence e : evidence) {
            result.add(conform(schema, e));
        }
        return result;
    }

    /**
     * @param schema target schema
     * @param evidence evidence to fit
     * @return the evidence fitted, and a document's pages too: without type if
     *         its type is unknown, the values of its type's attributes first,
     *         in their order; the evidence itself if it fits
     */
    public static Evidence conform(final Schema schema, final Evidence evidence) {
        if(evidence instanceof Page) {
            return conformType(schema, evidence);
        }
        return ((Document)conformType(schema, evidence)).withPages(page -> (Page)conformType(schema, page));
    }

    /** @return the evidence with its own type and values fitted */
    private static Evidence conformType(final Schema schema, final Evidence evidence) {
        if(evidence.getType() == null) {
            return evidence;
        }
        final Type type = schema.getEvidenceType(evidence.getType());
        if(type == null) {
            return evidence.withType(null, evidence.getValues());
        }
        final Map<String, String> values = new LinkedHashMap<>();
        for(final Attribute attribute : type.getAttributes()) {
            final String value = evidence.getValues().get(attribute.getName());
            if(value != null) {
                values.put(attribute.getName(), value);
            }
        }
        values.putAll(evidence.getValues()); //its own after them
        return new ArrayList<>(values.keySet()).equals(new ArrayList<>(evidence.getValues().keySet()))
               ? evidence : evidence.withType(type.getName(), values);
    }
}
