package ahnung.schema;

import ahnung.evidence.Reference;
import java.util.Locale;
import java.util.Objects;



/**
 * An attribute of a {@link Type}: its name and what its values are, text, a
 * number, a date or a reference to an object of a type. Values may be missing;
 * only attributes of evidence types can be required ({@code Text! parish}).
 * <p>
 * An attribute of an object type identifies if agreeing on it may make two
 * objects the same. Texts, numbers and dates do, unless many share them
 * ({@code Text~ religion}). References don't, many have one father, unless
 * only one object can have it ({@code Person= groom}).
 * <p>
 * Immutable.
 */
public final class Attribute {

    private final String name;
    private final String valueType;
    private final Primitive primitive;
    private final boolean required, identifying;



    public Attribute(final String name, final String valueType)
            throws NullPointerException {
        this(name, valueType, false);
    }

    /** Identifying unless it's a reference. */
    public Attribute(final String name, final String valueType, final boolean required)
            throws NullPointerException {
        this(name, valueType, required, Primitive.of(valueType) != null);
    }

    /**
     * @param valueType as written in the schema: a primitive's name or the
     *        name of the type referenced objects have
     * @param required whether a value has to be entered
     * @param identifying whether objects agreeing on it may be the same
     */
    public Attribute(final String name, final String valueType, final boolean required,
                     final boolean identifying) throws NullPointerException {
        this.name = Objects.requireNonNull(name);
        this.valueType = Objects.requireNonNull(valueType);
        this.primitive = Primitive.of(valueType);
        this.required = required;
        this.identifying = identifying;
    }



    public String getName() {
        return name;
    }

    /** @return whether a value has to be entered, written as {@code Text!} */
    public boolean isRequired() {
        return required;
    }

    /**
     * @return whether objects agreeing on it may be the same; texts, numbers
     *         and dates that don't are written as {@code Text~}, references that
     *         do as {@code Person=}. Objects differing in it are different either way
     */
    public boolean isIdentifying() {
        return identifying;
    }

    /**
     * @param value nullable value
     * @return whether the value counts as missing: null or blank text
     */
    public static boolean isMissing(final Object value) {
        return value==null || (value instanceof String && ((String)value).trim().isEmpty());
    }

    /**
     * @return as written in the schema: a primitive's name, or for
     *         references the type of the referenced objects
     */
    public String getValueType() {
        return valueType;
    }

    /** @return the primitive values are of, null for references */
    public Primitive getPrimitive() {
        return primitive;
    }

    public boolean isReference() {
        return primitive == null;
    }

    /**
     * @param value nullable value
     * @return whether the value fits the attribute
     */
    public boolean accepts(final Object value) {
        return value==null || (primitive!=null ? primitive.accepts(value) : value instanceof Reference);
    }



    /**
     * @return for the user, e.g. "forename", "birth → Event", "date (date)"
     *         or "page*" if required, "religion (not identifying)",
     *         "groom → Person (identifying)"
     */
    public String describe() {
        return (isReference() ? name + " → " + valueType
                : primitive==Primitive.TEXT ? name
                : name + " (" + valueType.toLowerCase(Locale.ROOT) + ")") + (required ? "*" : "")
                + (identifying != isReference() ? "" : identifying ? " (identifying)" : " (not identifying)");
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, valueType, required, identifying);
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
                && required==other.required && identifying==other.identifying;
    }

    /** @return as written in the schema, e.g. "Text! page", "Text~ religion" or "Person= groom" */
    @Override
    public String toString() {
        return valueType + (required ? "!" : "")
                + (identifying != isReference() ? "" : identifying ? "=" : "~") + " " + name;
    }
}
