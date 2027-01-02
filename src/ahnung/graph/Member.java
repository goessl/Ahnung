package ahnung.graph;

import ahnung.evidence.Describer;
import ahnung.evidence.Evidence;
import ahnung.evidence.Instance;
import ahnung.evidence.Page;
import ahnung.evidence.Reference;
import ahnung.schema.Schema;



/**
 * An instance of one page that went into an {@link Entity}.
 */
public final class Member {

    private final Evidence evidence;
    private final Page page;
    private final Instance instance;
    private final InstanceKey key;



    /** @param evidence the page itself or the document it's in */
    Member(final Evidence evidence, final Page page, final Instance instance) {
        this.evidence = evidence;
        this.page = page;
        this.instance = instance;
        this.key = new InstanceKey(page.getId(), instance.getId());
    }



    /** @return the evidence as listed: the page, or the document it's in */
    public Evidence getEvidence() {
        return evidence;
    }

    /** @return the page stating the object */
    public Page getPage() {
        return page;
    }

    /** @return the page's name for the user, with that of its document */
    public String getPageName() {
        return evidence.nameOf(page);
    }

    public Instance getInstance() {
        return instance;
    }

    public InstanceKey getKey() {
        return key;
    }

    /** @return the object for the user, e.g. "#1 Person: Paul Huber", see {@link Describer#summary} */
    public String describe(final Schema schema) {
        return Describer.summary(schema, instance, page.getSnippet()::getInstance);
    }

    /** @return the object with its page, for the text of a menu item or box */
    String describeWithPage(final Schema schema) {
        return Describer.plain(getPageName() + ":  " + describe(schema));
    }

    /** @return the object that the attribute refers to, null if it's no reference */
    public InstanceKey getTarget(final String attribute) {
        final Object value = instance.get(attribute);
        return value instanceof Reference
                ? new InstanceKey(page.getId(), ((Reference)value).getTarget()) : null;
    }



    @Override
    public String toString() {
        return getPageName() + " #" + instance.getId();
    }
}
