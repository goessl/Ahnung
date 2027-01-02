package ahnung.evidence;

import ahnung.schema.Schema;
import java.util.HashSet;
import java.util.Set;
import java.util.StringJoiner;
import java.util.function.IntFunction;
import javax.swing.plaf.basic.BasicHTML;



/**
 * Human readable texts for evidence and objects.
 */
public final class Describer {
    private Describer() { }



    /** @return the text to put into HTML, e.g. of a tooltip */
    public static String escape(final String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    /**
     * Swing takes a text beginning with a tag of HTML for a page, and would
     * even load pictures from the internet for it.
     *
     * @param text nullable, beginning with what a user entered
     * @return the text for a label, menu item or tooltip, shown as it is
     */
    public static String plain(final String text) {
        return BasicHTML.isHTMLString(text) ? " " + text : text;
    }

    /** @return e.g. "1 object" or "2 objects" */
    public static String count(final int count, final String one, final String several) {
        return count + " " + (count==1 ? one : several);
    }

    /** @return the note for HTML, with its lines, cut if it's very long */
    public static String noteHtml(final String note) {
        return escape(note.length()<=1000 ? note : note.substring(0, 1000) + "…").replace("\n", "<br>");
    }

    /**
     * @return the values of the evidence's attributes besides its title, e.g.
     *         "Diözesanarchiv · St. Andrä · 12", empty without values
     */
    public static String values(final Evidence evidence) {
        final StringJoiner joiner = new StringJoiner(" · ");
        final String title = evidence.getTitleAttribute();
        evidence.getValues().forEach((attribute, value) -> {
            if(!attribute.equals(title)) {
                joiner.add(value);
            }
        });
        return joiner.toString();
    }

    /**
     * Objects without texts of their own are described by what they refer to:
     * an event by its date and place.
     *
     * @param schema its object types give the order
     * @param instances gives the objects referred to by id, null if there is none
     * @return the texts, those of its type first, e.g. "Paul Huber", else
     *         those of the objects it refers to, e.g. "1820 1 2, St. Andrä";
     *         maybe empty
     */
    public static String label(final Schema schema, final Instance instance, final IntFunction<Instance> instances) {
        return label(schema, instance, instances, new HashSet<>());
    }

    /** @param described ids of the objects described already: they may refer to each other */
    private static String label(final Schema schema, final Instance instance, final IntFunction<Instance> instances,
                                final Set<Integer> described) {
        described.add(instance.getId());
        final StringJoiner texts = new StringJoiner(" "), references = new StringJoiner(", ");
        for(final String attribute : schema.inTypeOrder(instance.getType(), instance.getValues().keySet())) {
            if(!(instance.get(attribute) instanceof Reference)) {
                texts.add(instance.get(attribute).toString());
            }
        }
        if(!texts.toString().trim().isEmpty()) {
            return texts.toString();
        }
        for(final String attribute : schema.inTypeOrder(instance.getType(), instance.getValues().keySet())) {
            if(instance.get(attribute) instanceof Reference) {
                final Instance target = instances.apply(((Reference)instance.get(attribute)).getTarget());
                final String label = target!=null && !described.contains(target.getId())
                        ? label(schema, target, instances, described) : "";
                if(!label.isEmpty()) {
                    references.add(label);
                }
            }
        }
        return references.toString();
    }

    /**
     * @param schema its object types give the order
     * @param instances gives the objects referred to by id, null if there is none
     * @return e.g. "#1 Person: Paul Huber" or "#1 Person"
     */
    public static String summary(final Schema schema, final Instance instance, final IntFunction<Instance> instances) {
        final String label = label(schema, instance, instances);
        return "#" + instance.getId() + " " + instance.getType() + (label.isEmpty() ? "" : ": " + label);
    }
}
