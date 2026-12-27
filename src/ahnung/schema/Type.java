package ahnung.schema;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.StringJoiner;



/**
 * A type of the schema: its name and attributes, e.g.
 * {@code type Person { Text forename, Text surname, Event birth }}. Object
 * types are templates for objects, evidence types say what evidence is.
 * An object type may have a colour for its boxes in the graph:
 * {@code type Person #F0B2F7 { … }}.
 * <p>
 * Immutable.
 */
public final class Type {

    private final String name;
    private final Color color;
    private final List<Attribute> attributes;



    /** A type of automatic colour. */
    public Type(final String name, final List<Attribute> attributes)
            throws NullPointerException {
        this(name, null, attributes);
    }

    /** @param color nullable, null for an automatic one */
    public Type(final String name, final Color color, final List<Attribute> attributes)
            throws NullPointerException {
        this.name = Objects.requireNonNull(name);
        this.color = TypeColors.opaque(color);
        Objects.requireNonNull(attributes).forEach(Objects::requireNonNull);
        this.attributes = Collections.unmodifiableList(new ArrayList<>(attributes));
    }



    public String getName() {
        return name;
    }

    /**
     * @return the colour chosen for its boxes in the graph, null if none
     * @see TypeColors
     */
    public Color getColor() {
        return color;
    }

    public List<Attribute> getAttributes() {
        return attributes;
    }

    /**
     * @param name nullable attribute name
     * @return the attribute, null if there is none
     */
    public Attribute getAttribute(final String name) {
        for(final Attribute attribute : attributes) {
            if(attribute.getName().equals(name)) {
                return attribute;
            }
        }
        return null;
    }

    /**
     * @param values attribute name to value
     * @return the required attributes without a value
     */
    public List<Attribute> getMissing(final Map<String, ?> values) {
        final List<Attribute> missing = new ArrayList<>();
        for(final Attribute attribute : attributes) {
            if(attribute.isRequired() && Attribute.isMissing(values.get(attribute.getName()))) {
                missing.add(attribute);
            }
        }
        return missing;
    }



    /**
     * @return for the user, e.g. "Person: forename, birth → Event", required
     *         attributes marked with *
     */
    public String describe() {
        final StringJoiner joiner = new StringJoiner(", ", name + ": ", "");
        joiner.setEmptyValue(name + ": no attributes");
        attributes.forEach(attribute -> joiner.add(attribute.describe()));
        return joiner.toString();
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, color, attributes);
    }

    @Override
    public boolean equals(final Object obj) {
        if(this == obj) {
            return true;
        }
        if(obj==null || getClass()!=obj.getClass()) {
            return false;
        }
        final Type other = (Type)obj;
        return name.equals(other.name) && Objects.equals(color, other.color)
                && attributes.equals(other.attributes);
    }

    /** @return its start as written in the schema, e.g. "type Person #F0B2F7" */
    String heading() {
        return SchemaParser.TYPE_KEYWORD + " " + name
                + (color!=null ? " " + TypeColors.toText(color) : "");
    }

    /** @return as written in the schema, on one line */
    @Override
    public String toString() {
        final StringJoiner joiner = new StringJoiner(", ", heading() + " { ", " }");
        joiner.setEmptyValue(heading() + " { }");
        attributes.forEach(attribute -> joiner.add(attribute.toString()));
        return joiner.toString();
    }
}
