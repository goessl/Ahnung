package ahnung.schema;

import java.util.Objects;



/**
 * An attribute of a {@link Type}: its name and what its values are, text or a
 * reference to an object of a type. Values may be missing. What has parts that
 * may be known or not, e.g. a date, is an object with an attribute for each.
 * <p>
 * An attribute of an object type identifies if agreeing on it may make two
 * objects the same. Texts do, unless many share them ({@code Text~ religion}).
 * References don't, many have one father, unless only one object can have it
 * ({@code Person= groom}).
 * <p>
 * Immutable.
 */
public final class Attribute {

    /** The value type of texts, as written in the schema; all others are references. */
    public static final String TEXT = "Text";



    private final String name;
    private final String valueType;
    private final boolean identifying;



    /** Identifying unless it's a reference. */
    public Attribute(final String name, final String valueType)
            throws NullPointerException {
        this(name, valueType, TEXT.equals(valueType));
    }

    /**
     * @param valueType as written in the schema: {@link #TEXT} or the name of
     *        the type referenced objects have
     * @param identifying whether objects agreeing on it may be the same
     */
    public Attribute(final String name, final String valueType, final boolean identifying)
            throws NullPointerException {
        this.name = Objects.requireNonNull(name);
        this.valueType = Objects.requireNonNull(valueType);
        this.identifying = identifying;
    }



    public String getName() {
        return name;
    }

    /**
     * @return whether objects agreeing on it may be the same; texts that don't
     *         are written as {@code Text~}, references that do as
     *         {@code Person=}. Objects differing in it are different either way
     */
    public boolean isIdentifying() {
        return identifying;
    }

    /**
     * @return as written in the schema: {@link #TEXT}, or for references the
     *         type of the referenced objects
     */
    public String getValueType() {
        return valueType;
    }

    public boolean isReference() {
        return !TEXT.equals(valueType);
    }



    /**
     * @return for the user, e.g. "forename", "birth → Event",
     *         "religion (not identifying)", "groom → Person (identifying)"
     */
    public String describe() {
        return (isReference() ? name + " → " + valueType : name)
                + (identifying != isReference() ? "" : identifying ? " (identifying)" : " (not identifying)");
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, valueType, identifying);
    }

    @Override
    public boolean equals(final Object obj) {
        if(this == obj) {
            return true;
        }
        if(obj==null || getClass()!=obj.getClass()) {
            return false;
        }
        final Attribute other = (Attribute)obj;
        return name.equals(other.name) && valueType.equals(other.valueType)
                && identifying==other.identifying;
    }

    /** @return as written in the schema, e.g. "Text page", "Text~ religion" or "Person= groom" */
    @Override
    public String toString() {
        return valueType + (identifying != isReference() ? "" : identifying ? "=" : "~") + " " + name;
    }
}
