package ahnung.evidence;

import ahnung.ink.Ink;
import ahnung.schema.Primitive;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;



/**
 * An object deduced from one evidence, e.g. {@code Person(forename: "Paul")}:
 * its number in the evidence, its type and the values of its attributes,
 * with the ink stating them on the evidence's image where it was marked, and a
 * note.
 * (Java has its Object, so objects are instances here.)
 * <p>
 * Immutable. Values are String, Long, LocalDate or {@link Reference};
 * missing values are left out, they are unknown, and so is the ink of attributes
 * without a value. The id is only unique within its {@link Snippet}. The note
 * is any text for the user, it states nothing.
 */
public final class Instance {

    private final int id;
    private final String type;
    private final Map<String, Object> values;
    private final Map<String, Ink> ink;
    private final String note;



    public Instance(final int id, final String type) throws NullPointerException {
        this(id, type, Collections.<String, Object>emptyMap());
    }

    /**
     * @param id id, unique within the snippet
     * @param type any type name, the object types only suggest
     * @param values attribute name to value, null values are left out
     * @throws IllegalArgumentException if a value is of an unsupported type
     */
    public Instance(final int id, final String type, final Map<String, ?> values)
            throws NullPointerException, IllegalArgumentException {
        this(id, type, values, Collections.<String, Ink>emptyMap());
    }

    /**
     * @param id id, unique within the snippet
     * @param type any type name, the object types only suggest
     * @param values attribute name to value, null values are left out
     * @param ink attribute name to the ink stating its value; null ink and
     *        the ink of attributes without a value are left out
     * @throws IllegalArgumentException if a value is of an unsupported type
     */
    public Instance(final int id, final String type, final Map<String, ?> values,
                    final Map<String, Ink> ink)
            throws NullPointerException, IllegalArgumentException {
        this(id, type, values, ink, null);
    }

    /**
     * @param id id, unique within the snippet
     * @param type any type name, the object types only suggest
     * @param values attribute name to value, null values are left out
     * @param ink attribute name to the ink stating its value; null ink and
     *        the ink of attributes without a value are left out
     * @param note any text of the user, null if none
     * @throws IllegalArgumentException if a value is of an unsupported type
     */
    public Instance(final int id, final String type, final Map<String, ?> values,
                    final Map<String, Ink> ink, final String note)
            throws NullPointerException, IllegalArgumentException {
        this.id = id;
        this.type = Objects.requireNonNull(type);
        final Map<String, Object> copy = new LinkedHashMap<>();
        for(final Map.Entry<String, ?> entry : values.entrySet()) {
            final Object value = entry.getValue();
            if(value == null) {
                continue;
            }
            if(Primitive.ofValue(value)==null && !(value instanceof Reference)) {
                throw new IllegalArgumentException("Unsupported value " + value);
            }
            copy.put(Objects.requireNonNull(entry.getKey()), value);
        }
        this.values = Collections.unmodifiableMap(copy);
        final Map<String, Ink> inkCopy = new LinkedHashMap<>();
        for(final Map.Entry<String, Ink> entry : ink.entrySet()) {
            if(entry.getValue()!=null && copy.containsKey(entry.getKey())) {
                inkCopy.put(entry.getKey(), entry.getValue());
            }
        }
        this.ink = Collections.unmodifiableMap(inkCopy);
        this.note = note;
    }



    public int getId() {
        return id;
    }

    /** @return the name of its type */
    public String getType() {
        return type;
    }

    /** @return attribute name to value, in their order */
    public Map<String, Object> getValues() {
        return values;
    }

    /**
     * @param attribute attribute name
     * @return the value, null if unknown
     */
    public Object get(final String attribute) {
        return values.get(attribute);
    }

    /** @return attribute name to the ink stating its value, for those marked */
    public Map<String, Ink> getInk() {
        return ink;
    }

    /** @return any text of the user, null if none */
    public String getNote() {
        return note;
    }

    /** @param note null for none */
    public Instance withNote(final String note) {
        return new Instance(id, type, values, ink, note);
    }



    @Override
    public int hashCode() {
        return Objects.hash(id, type, values, ink, note);
    }

    @Override
    public boolean equals(final Object obj) {
        if(this == obj) {
            return true;
        }
        if(obj==null || getClass()!=obj.getClass()) {
            return false;
        }
        final Instance other = (Instance)obj;
        return id==other.id && type.equals(other.type) && values.equals(other.values)
               && ink.equals(other.ink) && Objects.equals(note, other.note);
    }

    @Override
    public String toString() {
        return "#" + id + " " + type + values + (ink.isEmpty() ? "" : " with ink of " + ink.keySet())
               + (note==null ? "" : " note \"" + note + "\"");
    }
}
