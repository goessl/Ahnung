package ahnung.evidence;

import ahnung.ink.Bitmap;
import ahnung.ink.Ink;
import ahnung.schema.Schema;
import ahnung.schema.SchemaException;
import betterswing.blobs.ImmutableFileBlob;
import betterswing.editor.InvalidInputException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JComboBox;
import javax.swing.JTextField;
import org.junit.Test;
import static org.junit.Assert.*;



public class TypePanelTest {

    private static Map<String, String> values(final String... pairs) {
        final Map<String, String> values = new LinkedHashMap<>();
        for(int i=0; i<pairs.length; i+=2) {
            values.put(pairs[i], pairs[i+1]);
        }
        return values;
    }

    private static Page evidence(final String name, final byte content) {
        return new Page(new ImmutableFileBlob(name, new byte[]{content})).withId("1");
    }



    @Test
    public void changesListEveryDifference() {
        final Page before = evidence("a.jpg", (byte)1).withType("ChurchRecord",
                values("parish", "St. Andrä", "page", "12", "filename", "a.jpg"));
        assertEquals(Collections.<String>emptyList(), TypePanel.changes(before, before));

        final Page after = evidence("b.jpg", (byte)2).withType("ChurchRecord",
                values("parish", "St. Andrä", "page", "13", "filename", "b.jpg", "date", "1820"));
        assertEquals(Arrays.asList(
                "Image: replaced by another one",
                "page: \"12\" → \"13\"",
                "filename: \"a.jpg\" → \"b.jpg\"",
                "date: — → \"1820\""),
                TypePanel.changes(before, after));
    }

    @Test
    public void changesOfTheType() {
        final Page without = evidence(null, (byte)1);
        final Page with = without.withType("MatriculaOnline", values("url", "u"));
        assertEquals(Arrays.asList("Type: — → MatriculaOnline", "url: — → \"u\""),
                TypePanel.changes(without, with));
        assertEquals(Arrays.asList("Type: MatriculaOnline → —", "url: \"u\" → —"),
                TypePanel.changes(with, without));
    }

    @Test
    public void editsTypeAndValues() throws InvalidInputException, SchemaException {
        final Schema schema = Schema.parse("type Letter { Text sender, Text written }", "");
        final Page letter = evidence("l.jpg", (byte)1).withType("Letter",
                values("written", "1890", "sender", "Maria", "unknown", "x"));
        final TypePanel<Page> panel = new TypePanel<>(schema);
        panel.set(letter);
        //the type's in its order, then the evidence's own
        assertEquals(letter.getValues(), panel.get().getValues());
        assertEquals(Arrays.asList("sender", "written", "unknown"),
                new ArrayList<>(panel.get().getValues().keySet()));
        assertFalse(panel.isDirty());
        assertSame("the objects stay", letter.getSnippet(), panel.get().getSnippet());

        final Page untyped = evidence("u.jpg", (byte)1);
        panel.set(untyped);
        assertFalse(panel.isDirty());
        assertEquals(untyped, panel.get());
    }

    @Test
    public void ownAttributesStayWhenTheTypeChanges() throws Exception {
        final Schema schema = Schema.parse("type Letter { Text sender, Text note }", "");
        final TypePanel<Page> panel = new TypePanel<>(schema);
        final Page untyped = evidence("n.jpg", (byte)1).withType(null,
                values("note", "torn", "seen", "2020"));
        panel.set(untyped);
        assertFalse(panel.isDirty());
        assertEquals(untyped, panel.get());

        //the type's note is the own one's now, seen stays the evidence's own
        final JComboBox<?> cbType = (JComboBox<?>)field(panel, "cbType");
        cbType.setSelectedItem(schema.getEvidenceType("Letter"));
        assertEquals("Letter", panel.get().getType());
        assertEquals(untyped.getValues(), panel.get().getValues());
        assertTrue(panel.isDirty());

        final Method remove = TypePanel.class.getDeclaredMethod("onRemoveAttribute", String.class);
        remove.setAccessible(true);
        remove.invoke(panel, "seen");
        assertEquals(values("note", "torn"), panel.get().getValues());
        cbType.setSelectedIndex(0);
        assertNull(panel.get().getType());
        assertTrue("note went with the type", panel.get().getValues().isEmpty());
    }

    @Test
    public void anotherImageBringsItsFileName() throws Exception {
        final Method setFileName = TypePanel.class.getDeclaredMethod("setFileName", String.class);
        setFileName.setAccessible(true);
        final Schema schema = Schema.parse("type Letter { Text sender, Text filename }\ntype Card { Text sender }", "");
        final TypePanel<Page> panel = new TypePanel<>(schema, true);
        panel.set(evidence(null, (byte)1).withType("Card", values("sender", "Maria")));
        setFileName.invoke(panel, "a.jpg");
        assertEquals("its own", values("sender", "Maria", "filename", "a.jpg"), panel.get().getValues());
        assertNotNull(inkButton(panel, "sender"));
        assertNull("it isn't written on the image", inkButton(panel, "filename"));

        final JComboBox<?> cbType = (JComboBox<?>)field(panel, "cbType");
        cbType.setSelectedItem(schema.getEvidenceType("Letter"));
        setFileName.invoke(panel, "b.jpg");
        assertEquals("the type's", values("filename", "b.jpg"), panel.get().getValues());
        assertEquals("b.jpg", panel.get().toString());
    }

    private static Object field(final Object object, final String name) throws ReflectiveOperationException {
        final Field field = object.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(object);
    }

    @Test
    public void onlyTheNoteOfStoredEvidenceIsEdited() throws Exception {
        final Schema schema = Schema.parse("type Letter { Text sender }", "");
        final Page letter = evidence("l.jpg", (byte)1).withType("Letter",
                values("seen", "2020")).withNote("torn");
        final TypePanel<Page> panel = new TypePanel<>(schema, true);
        panel.setLocked(true);
        panel.set(letter);
        assertEquals(letter, panel.get());
        assertFalse(panel.isDirty());
        assertFalse(field(panel, "seen", JTextField.class).isEditable());

        ((NoteArea)field(panel, "taNote")).set("mended");
        assertTrue(panel.isDirty());
        assertEquals(letter.withNote("mended"), panel.get());
        panel.setEditable(false);
        assertEquals("viewing changes nothing", letter.withNote("mended"), panel.getShown());
        panel.setEditable(true);

        panel.setLocked(false); //as new evidence
        assertTrue(field(panel, "seen", JTextField.class).isEditable());
        assertEquals(letter.withNote("mended"), panel.getShown());
        assertEquals("nothing is required", letter.withNote("mended"), panel.get());
    }

    private static Ink ink(final int x) {
        final Bitmap bitmap = new Bitmap(4, 4);
        bitmap.set(1, 1, true);
        return Ink.of(bitmap, x, 0);
    }

    private static InkButton inkButton(final TypePanel<Page> panel, final String attribute)
            throws ReflectiveOperationException {
        return (InkButton)((Map<?, ?>)field(panel, "inkButtons")).get(attribute);
    }

    @Test
    public void inkWithoutValueIsLeftOut() {
        final Map<String, Ink> ink = new LinkedHashMap<>();
        ink.put("page", ink(1));
        ink.put("book", ink(2)); //no value
        ink.put("entry", null);
        final Page plain = evidence("a.jpg", (byte)1).withType("ChurchRecord", values("page", "12", "entry", "3"));
        final Page marked = plain.withInk(ink);
        assertEquals(Collections.singletonMap("page", ink(1)), marked.getInk());
        assertNotEquals(plain, marked);
        assertEquals("another value keeps it", marked.getInk(),
                marked.withType("Other", values("page", "13")).getInk());
        assertTrue(marked.withType("ChurchRecord", values("entry", "3")).getInk().isEmpty());
        assertEquals(marked, marked.withNote("n").withNote(null));

        assertEquals(Collections.singletonList("page: ink marked"), TypePanel.changes(plain, marked));
        assertEquals(Collections.singletonList("page: ink erased"), TypePanel.changes(marked, plain));
        assertEquals(Arrays.asList("page: \"12\" → \"13\"", "page: ink changed"), TypePanel.changes(marked,
                plain.withType("ChurchRecord", values("page", "13", "entry", "3"))
                     .withInk(Collections.singletonMap("page", ink(2)))));
        assertEquals(Collections.singletonList("page: \"12\" → —, its marked ink is lost"),
                TypePanel.changes(marked, marked.withType("ChurchRecord", values("entry", "3"))));
    }

    @Test
    public void inkOfLockedValuesIsMarked() throws Exception {
        final Schema schema = Schema.parse("type Letter { Text sender, Text written, Text place }", "");
        final Page letter = evidence("l.jpg", (byte)1).withType("Letter",
                values("written", "1890", "place", " ", "seen", "2020"))
                .withInk(Collections.singletonMap("place", ink(9)));
        final TypePanel<Page> panel = new TypePanel<>(schema, true);
        panel.setLocked(true);
        panel.set(letter);
        assertEquals("also that of a value not shown", letter, panel.get());
        assertFalse(panel.isDirty());
        assertNull("no value, no ink", inkButton(panel, "sender"));
        assertFalse("no image yet", inkButton(panel, "written").isEnabled());

        final AtomicReference<Ink> next = new AtomicReference<>(ink(1));
        final AtomicReference<String> asked = new AtomicReference<>();
        panel.setInkEditing((what, ink, confirmation, text, done) -> {
            assertNull("no transcription into locked fields", text);
            asked.set(what + ", " + ink);
            done.accept(next.get());
        });
        inkButton(panel, "written").doClick();
        assertEquals("written of this evidence, null", asked.get());
        assertEquals(new PageInk(letter.getId(), ink(1)), panel.getSelectedInk());
        next.set(ink(2));
        inkButton(panel, "seen").doClick();
        assertEquals(new PageInk(letter.getId(), ink(2)), panel.getSelectedInk());
        final Map<String, Ink> all = new LinkedHashMap<>(letter.getInk());
        all.put("written", ink(1));
        all.put("seen", ink(2));
        assertEquals(letter.withInk(all), panel.get());
        assertTrue(panel.isDirty());
        assertEquals("written", panel.getAttributeAt(2, 1));
        assertNull(panel.getAttributeAt(0, 0));

        next.set(null); //erased
        inkButton(panel, "written").doClick();
        all.remove("written");
        assertEquals(letter.withInk(all), panel.get());
        panel.setEditable(false);
        assertNull("viewing marks nothing", inkButton(panel, "seen"));
        assertEquals(letter.withInk(all), panel.getShown());
    }

    @Test
    public void transcriptionCanSupplyANewValueAndItsInk() throws Exception {
        final TypePanel<Page> panel = new TypePanel<>(Schema.parse("type Letter { Text place }", ""), true);
        panel.set(evidence("l.jpg", (byte)1).withType("Letter", values()));
        panel.setInkEditing((what, ink, confirmation, text, done) -> {
            text.accept("Graz");
            done.accept(ink(3));
        });
        inkButton(panel, "place").doClick();
        assertEquals("Graz", panel.get().getValues().get("place"));
        assertEquals(ink(3), panel.get().getInk().get("place"));
    }

    @Test
    public void inkOfNewEvidenceNeedsItsValue() throws Exception {
        final Schema schema = Schema.parse("type Letter { Text page }\ntype Page { Text page }", "");
        final TypePanel<Page> panel = new TypePanel<>(schema, true);
        panel.setInkEditing((what, ink, confirmation, text, done) -> {
            assertTrue("nothing stored is changed", confirmation.test(null, ink(1)));
            done.accept(ink(1));
        });
        panel.set(evidence("l.jpg", (byte)1).withType("Letter", values()));
        inkButton(panel, "page").doClick(); //before the value is typed
        try {
            panel.get();
            fail("ink without value");
        } catch(final InvalidInputException expected) {
            assertTrue(expected.getMessage(), expected.getMessage().contains("ink of the evidence's page"));
        }
        field(panel, "page", JTextField.class).setText("12");
        final Page entered = panel.get();
        assertEquals("12", entered.getValues().get("page"));
        assertEquals(Collections.singletonMap("page", ink(1)), entered.getInk());

        //each type has its own values and ink, switching back keeps them
        final JComboBox<?> cbType = (JComboBox<?>)field(panel, "cbType");
        cbType.setSelectedItem(schema.getEvidenceType("Page"));
        assertTrue(panel.get().getInk().isEmpty());
        assertNull(panel.getSelectedInk());
        cbType.setSelectedItem(schema.getEvidenceType("Letter"));
        assertEquals(entered, panel.get());

        //the own attribute becomes the type's, with its ink
        final Page own = evidence("o.jpg", (byte)1).withType(null, values("page", "7"))
                .withInk(Collections.singletonMap("page", ink(3)));
        panel.set(own);
        assertEquals(own, panel.get());
        cbType.setSelectedItem(schema.getEvidenceType("Page"));
        assertEquals(own.withType("Page", own.getValues()), panel.get());
        panel.set(own);
        final Method remove = TypePanel.class.getDeclaredMethod("onRemoveAttribute", String.class);
        remove.setAccessible(true);
        remove.invoke(panel, "page");
        assertTrue(panel.getInk().isEmpty());
    }

    /** @return the shown attribute's field */
    private static <T> T field(final TypePanel<Page> panel, final String attribute, final Class<T> type)
            throws ReflectiveOperationException {
        for(final Object row : (List<?>)field(panel, "rows")) {
            if(attribute.equals(field(row, "name"))) {
                return type.cast(field(row, "field"));
            }
        }
        throw new AssertionError(attribute + " isn't shown");
    }

    @Test
    public void ofADialogKeepsTheNote() throws InvalidInputException {
        final Page noted = evidence("a.jpg", (byte)1).withNote("torn");
        final TypePanel<Page> panel = new TypePanel<>(Schema.EMPTY);
        panel.set(noted);
        assertEquals(noted, panel.get());
    }
}
