package ahnung.schema;

import ahnung.evidence.Describer;
import ahnung.evidence.Document;
import ahnung.evidence.Evidence;
import ahnung.evidence.Page;
import ahnung.evidence.Snippet;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;



/**
 * A new schema with what was renamed in it: renamed evidence types and their
 * attributes are renamed in the evidence, renamed object types and their
 * attributes in the objects.
 * <p>
 * Immutable.
 */
public final class SchemaChange {

    private final Schema schema;
    private final Renaming evidenceTypes, objectTypes;



    public SchemaChange(final Schema schema, final Renaming evidenceTypes, final Renaming objectTypes)
            throws NullPointerException {
        this.schema = Objects.requireNonNull(schema);
        this.evidenceTypes = Objects.requireNonNull(evidenceTypes);
        this.objectTypes = Objects.requireNonNull(objectTypes);
    }



    public Schema getSchema() {
        return schema;
    }

    /** @return what was renamed in the evidence types */
    public Renaming getEvidenceTypes() {
        return evidenceTypes;
    }

    /** @return what was renamed in the object types */
    public Renaming getObjectTypes() {
        return objectTypes;
    }

    /** @return whether it changes nothing compared to the schema */
    public boolean changesNothing(final Schema old) {
        return schema.equals(old) && evidenceTypes.isEmpty() && objectTypes.isEmpty();
    }

    /**
     * @return the evidence with the renames, before it is fitted to the
     *         schema's evidence types; unchanged evidence as it was
     * @throws IllegalArgumentException if an object or evidence would have
     *         an attribute twice
     */
    public List<Evidence> rename(final List<Evidence> evidence) throws IllegalArgumentException {
        final List<Evidence> result = new ArrayList<>();
        for(final Evidence e : evidence) {
            result.add(e instanceof Page ? rename((Page)e)
                    : evidenceTypes.applyToType((Document)e).withPages(this::rename));
        }
        return result;
    }

    private Page rename(final Page page) throws IllegalArgumentException {
        final Page renamed = evidenceTypes.applyToType(page);
        final Snippet snippet = objectTypes.apply(page.getSnippet());
        return snippet!=page.getSnippet() ? renamed.withSnippet(snippet) : renamed;
    }

    /**
     * @return what's renamed in the evidence for the user, e.g.
     *         "In 12 objects: Person.religion → confession", empty if nothing
     */
    public List<String> describe(final List<Evidence> evidence) {
        final List<String> result = new ArrayList<>();
        final int evidenceCount = evidenceTypes.countEvidence(evidence);
        if(evidenceCount > 0) {
            result.add("In " + evidenceCount + " evidence: " + String.join(", ", evidenceTypes.describe()));
        }
        final int objectCount = objectTypes.countObjects(evidence);
        if(objectCount > 0) {
            result.add("In " + Describer.count(objectCount, "object", "objects") + ": "
                    + String.join(", ", objectTypes.describe()));
        }
        return result;
    }
}
