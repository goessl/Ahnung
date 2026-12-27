package ahnung.evidence;

import ahnung.schema.Schema;
import betterswing.editor.InvalidInputException;
import java.awt.Component;
import java.awt.Container;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;



public class NumberFieldTest {

    private static Long get(final String text) throws InvalidInputException {
        final NumberField field = new NumberField(null);
        field.setText(text);
        return field.get("age");
    }

    /** @return the message */
    private static String refused(final String text) {
        try {
            fail(text + " was read as " + get(text));
            return null;
        } catch(final InvalidInputException ex) {
            assertTrue(ex.getComponent() instanceof NumberField);
            assertTrue(ex.getMessage(), ex.getMessage().contains("number for age"));
            return ex.getMessage();
        }
    }

    private static NumberField find(final Container container) {
        for(final Component component : container.getComponents()) {
            final NumberField found = component instanceof NumberField ? (NumberField)component
                    : component instanceof Container ? find((Container)component) : null;
            if(found != null) {
                return found;
            }
        }
        return null;
    }



    @Test
    public void readsWholeNumbers() throws InvalidInputException {
        assertEquals(Long.valueOf(12), get("12"));
        assertEquals(Long.valueOf(-3), get(" -3 "));
        assertEquals(Long.valueOf(3), get("+3"));
        assertEquals(Long.valueOf(7), get("007"));
        assertNull("unknown", get(""));
        assertNull(get("  "));
        for(final long number : new long[]{Long.MIN_VALUE, -1, 0, Long.MAX_VALUE}) {
            assertEquals(Long.valueOf(number), new NumberField(number).get("age"));
        }
        assertNull(new NumberField(null).get("age"));
    }

    @Test
    public void refusesWhatIsOutOfRange() {
        for(final String text : new String[]{"9223372036854775808", "-9223372036854775809",
            "100000000000000000000000000000"}) {
            final String message = refused(text);
            assertTrue(message, message.contains("from -9223372036854775808 to 9223372036854775807"));
        }
    }

    @Test
    public void refusesWhatIsNoWholeNumber() {
        for(final String text : new String[]{"x", "12a", "1.5", "1,5", "1.200", "1 200", "-", "+", "--1", "1e3", "0x1F"}) {
            assertFalse(text, refused(text).contains("out of range"));
        }
    }

    /** In both forms: what was there before isn't kept silently. */
    @Test
    public void formsRefuseWhatIsOutOfRange() throws Exception {
        final Schema schema = Schema.parse("type Census { Number! page }", "type Person { Number age }");
        final Snippet snippet = new Snippet(Collections.singletonList(new Instance(1, "Person",
                Collections.singletonMap("age", 30L))));
        final SnippetPanel objects = new SnippetPanel(schema);
        objects.set(snippet);
        check(objects, "age", () -> objects.get().getInstance(1).get("age"));
        assertTrue(objects.isDirty());

        final NameAndTypePanel evidence = new NameAndTypePanel(schema);
        evidence.set(new Evidence("1", "census", Image.NONE, "Census", Collections.singletonMap("page", 30L), snippet));
        check(evidence, "the evidence's page", () -> evidence.get().getValues().get("page"));
    }

    @FunctionalInterface
    private interface Reading {
        Object read() throws InvalidInputException;
    }

    private static void check(final Container form, final String what, final Reading reading) throws Exception {
        assertEquals(30L, reading.read());
        final NumberField field = find(form);
        field.setText("9223372036854775807");
        assertEquals(Long.MAX_VALUE, reading.read());
        field.setText("9223372036854775808");
        try {
            fail("read as " + reading.read());
        } catch(final InvalidInputException ex) {
            assertTrue(ex.getMessage(), ex.getMessage().startsWith("The number for " + what + " is out of range"));
            assertSame(field, ex.getComponent());
        }
        field.setText("31");
        assertEquals(31L, reading.read());
    }
}
