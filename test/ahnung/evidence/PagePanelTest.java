package ahnung.evidence;

import ahnung.ink.Bitmap;
import ahnung.ink.Ink;
import ahnung.ink.InkEditor;
import ahnung.ink.LayeredImagePanel;
import ahnung.schema.Schema;
import betterswing.blobs.ImmutableFileBlob;
import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.Window;
import java.awt.event.FocusEvent;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeFalse;



public class PagePanelTest {

    private static Ink ink(final int x) {
        final Bitmap bitmap = new Bitmap(1, 1);
        bitmap.set(0, 0, true);
        return Ink.of(bitmap, x, 0);
    }

    /** A page numbered 12 stating the name Paul, both with ink. */
    private static Page page() throws Exception {
        final ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(30, 20, BufferedImage.TYPE_INT_RGB), "png", png);
        return new Page(new ImmutableFileBlob("page.png", png.toByteArray())).withId("1")
                .withType("Page", Collections.singletonMap("number", "12"))
                .withInk(Collections.singletonMap("number", ink(3)))
                .withSnippet(new Snippet(Collections.singletonList(new Instance(1, "Person",
                        Collections.singletonMap("name", "Paul"), Collections.singletonMap("name", ink(9))))));
    }

    private static Object field(final Object object, final String name) throws ReflectiveOperationException {
        for(Class<?> type=object.getClass(); type!=null; type=type.getSuperclass()) {
            for(final Field field : type.getDeclaredFields()) {
                if(field.getName().equals(name)) {
                    field.setAccessible(true);
                    return field.get(object);
                }
            }
        }
        throw new NoSuchFieldException(name);
    }

    private static Object call(final Object object, final String name, final Object... arguments)
            throws ReflectiveOperationException {
        for(Class<?> type=object.getClass(); type!=null; type=type.getSuperclass()) {
            for(final Method method : type.getDeclaredMethods()) {
                if(method.getName().equals(name) && method.getParameterCount()==arguments.length) {
                    method.setAccessible(true);
                    return method.invoke(object, arguments);
                }
            }
        }
        throw new NoSuchMethodException(name);
    }

    private interface Check {
        void run() throws Exception;
    }

    private static void onEventThread(final Check check) throws Exception {
        final Throwable[] thrown = {null};
        SwingUtilities.invokeAndWait(() -> {
            try {
                check.run();
            } catch(final Throwable ex) {
                thrown[0] = ex;
            }
        });
        if(thrown[0] != null) {
            throw new AssertionError(thrown[0].getMessage(), thrown[0]);
        }
    }



    @Test
    public void inkOfThePageAndItsObjectsIsShown() throws Exception {
        final Page page = page();
        onEventThread(() -> {
            final PagePanel panel = new PagePanel(Schema.parse("type Page { Text number }", ""));
            panel.set(page);
            assertFalse(panel.isDirty());
            assertEquals(page, panel.get());
            final Object layer = field(panel, "inkLayer");
            assertEquals(Arrays.asList(ink(9), ink(3)), field(layer, "ink"));

            //a click on ink goes to its value: only one is selected, also after a click beside
            for(final int x : new int[]{3, 9, 3, 9}) {
                call(panel, "selectInkAt", x, 0);
                assertEquals(ink(x), field(layer, "selected"));
                call(panel, "selectInkAt", 20, 10);
                assertEquals(ink(x), field(layer, "selected"));
            }
        });
    }

    /** Clicking into a value makes its ink red, also if nothing can be changed. */
    @Test
    public void inkIsSelectedWhileOnlyLooking() throws Exception {
        final Page page = page();
        onEventThread(() -> {
            final PagePanel panel = new PagePanel(Schema.parse("type Page { Text number }", "type Person { Text name }"));
            panel.set(page);
            panel.setEditable(false);
            final Object layer = field(panel, "inkLayer");
            assertNull(field(layer, "selected"));
            final Map<String, Ink> inks = new LinkedHashMap<>();
            inks.put("Paul", ink(9));
            inks.put("12", ink(3));
            for(final Map.Entry<String, Ink> entry : inks.entrySet()) {
                final JTextField value = textField(panel, entry.getKey());
                assertFalse(value.isEditable());
                assertTrue("a click gives it the focus", value.isEnabled() && value.isFocusable() && value.isRequestFocusEnabled());
                for(final java.awt.event.FocusListener listener : value.getFocusListeners()) {
                    listener.focusGained(new FocusEvent(value, FocusEvent.FOCUS_GAINED));
                }
                assertEquals(entry.getValue(), field(layer, "selected"));
                assertEquals("the others stay blue", Arrays.asList(ink(9), ink(3)), field(layer, "ink"));
            }
            //and back: a click on ink goes to its value
            for(final int x : new int[]{9, 3}) {
                call(panel, "selectInkAt", x, 0);
                assertEquals(ink(x), field(layer, "selected"));
            }
            assertFalse(panel.isDirty());
        });
    }

    /** @return the field showing the text */
    private static JTextField textField(final Container container, final String text) {
        for(final Component component : container.getComponents()) {
            if(component instanceof JTextField && text.equals(((JTextField)component).getText())) {
                return (JTextField)component;
            }
            final JTextField found = component instanceof Container ? textField((Container)component, text) : null;
            if(found != null) {
                return found;
            }
        }
        return null;
    }

    @Test
    public void hiddenAttributesAreShownForTheirInk() throws Exception {
        final Page page = page();
        onEventThread(() -> {
            final PagePanel panel = new PagePanel(Schema.EMPTY); //number is its own there
            panel.set(page);
            final ahnung.SidePanel side = (ahnung.SidePanel)field(panel, "pInfoSide");
            side.setShown(false);
            call(panel, "selectInkAt", 9, 0);
            assertFalse(side.isShown());
            call(panel, "selectInkAt", 3, 0);
            assertTrue(side.isShown());
        });
    }

    /** OK would refuse it, so closing the window has to ask. */
    @Test
    public void inkWithoutAValueIsAChange() throws Exception {
        final Page page = page();
        onEventThread(() -> {
            final PagePanel panel = new PagePanel(Schema.parse("type Page { Text number, Text volume }", ""));
            panel.setAdding();
            panel.set(page);
            assertFalse(panel.isDirty());
            final TypePanel<?> pInfo = (TypePanel<?>)field(panel, "pInfo");
            pInfo.setInkEditing((what, ink, confirmation, text, done) -> done.accept(ink(5)));
            ((InkButton)((Map<?, ?>)field(pInfo, "inkButtons")).get("volume")).doClick();
            assertTrue(panel.isDirty());
        });
    }

    @Test
    public void changedInkIsACorrection() throws Exception {
        final Page page = page();
        onEventThread(() -> {
            final PagePanel panel = new PagePanel(Schema.parse("type Page { Text number }", ""));
            panel.set(page);
            final TypePanel<?> pInfo = (TypePanel<?>)field(panel, "pInfo");
            pInfo.setInkEditing((what, ink, confirmation, text, done) -> done.accept(ink(5)));
            ((InkButton)((Map<?, ?>)field(pInfo, "inkButtons")).get("number")).doClick();
            assertTrue(panel.isDirty());
            assertEquals(page.withInk(Collections.singletonMap("number", ink(5))), panel.get());
            final String title = ((javax.swing.JLabel)field(panel, "lInfo")).getText();
            assertTrue(title, title.contains("corrected"));
            assertEquals(Arrays.asList(ink(9), ink(5)), field(field(panel, "inkLayer"), "ink"));
        });
    }

    /** @return the window of the type shown, null if there is none */
    private static <W extends Window> W shown(final Class<W> type) {
        for(final Window window : Window.getWindows()) {
            if(type.isInstance(window) && window.isShowing()) {
                return type.cast(window);
            }
        }
        return null;
    }

    private static <T extends Component> List<T> all(final Container container, final Class<T> type) {
        final List<T> found = new ArrayList<>();
        for(final Component component : container.getComponents()) {
            if(type.isInstance(component)) {
                found.add(type.cast(component));
            }
            if(component instanceof Container) {
                found.addAll(all((Container)component, type));
            }
        }
        return found;
    }

    private static void click(final Window window, final String text) {
        for(final JButton button : all(window, JButton.class)) {
            if(text.equals(button.getText())) {
                button.doClick();
                return;
            }
        }
        throw new AssertionError("No button " + text);
    }

    /** Answers the question opened next, after noting what it lists. */
    private static void answer(final String text, final List<String> asked) {
        SwingUtilities.invokeLater(() -> {
            final JDialog question = shown(JDialog.class);
            asked.add(all(question, JTextArea.class).get(0).getText());
            assertEquals("Back", question.getRootPane().getDefaultButton().getText());
            click(question, text);
        });
    }

    @Test
    public void changedInkOfStoredValuesIsConfirmed() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        final Page page = page();
        onEventThread(() -> {
            final PagePanel panel = new PagePanel(Schema.parse("type Page { Text number }", ""));
            panel.set(page);
            final JButton btInk = (JButton)((Map<?, ?>)field(field(panel, "pInfo"), "inkButtons")).get("number");
            final List<String> asked = new ArrayList<>();

            SwingUtilities.invokeLater(() -> click(shown(InkEditor.class), "OK"));
            btInk.doClick();
            assertEquals("nothing changed", page, panel.get());

            SwingUtilities.invokeLater(() -> {
                final InkEditor editor = shown(InkEditor.class);
                click(editor, "All");
                click(editor, "Fill");
                answer("Back", asked);
                click(editor, "OK");
                assertTrue("still open", editor.isShowing());
                asked.add("back");
                answer("Change", asked);
                click(editor, "OK");
                assertFalse(editor.isShowing());
            });
            btInk.doClick();
            assertEquals(Arrays.asList("• number: ink changed", "back", "• number: ink changed"), asked);
            assertEquals(new java.awt.Rectangle(0, 0, 30, 20), panel.get().getInk().get("number").getBounds());
            assertTrue(panel.isDirty());

            //that of an object isn't: it's what is being described
            asked.clear();
            SwingUtilities.invokeLater(() -> {
                click(shown(InkEditor.class), "All");
                click(shown(InkEditor.class), "Erase");
                click(shown(InkEditor.class), "OK");
            });
            ((JButton)((Map<?, ?>)field(field(panel, "pSnippet"), "inkButtons")).get("name")).doClick();
            assertTrue(panel.get().getSnippet().getInstances().get(0).getInk().isEmpty());
        });
    }

    @Test
    public void transcriptionCanReplaceAnObjectValueWithoutLosingTheNote() throws Exception {
        final Page page = page().withNote("Source");
        onEventThread(() -> {
            final PagePanel panel = new PagePanel(Schema.parse("type Page { Text number }", "type Person { Text name }"));
            panel.set(page);
            panel.getInfo().appendTranscription("Anna Huber");
            assertEquals(page.withNote("Source\n\nAnna Huber"), panel.get());
            panel.setDetailsInkEditing((what, ink, confirmation, text, done) -> {
                text.accept("Anna");
                done.accept(ink(7));
            });
            final SnippetPanel snippet = (SnippetPanel)field(panel, "pSnippet");
            ((InkButton)((Map<?, ?>)field(snippet, "inkButtons")).get("name")).doClick();
            final Instance person = panel.get().getSnippet().getInstance(1);
            assertEquals("Anna", person.getValues().get("name"));
            assertEquals(ink(7), person.getInk().get("name"));
            assertEquals("Source\n\nAnna Huber", panel.get().getNote());
            assertTrue(panel.isDirty());
        });
    }

    @Test
    public void onlyInkOnAnImageCanBeMarked() throws Exception {
        final Map<String, String> values = new LinkedHashMap<>();
        values.put("number", "12");
        final Page page = new Page("1", Image.NONE, null, values, Snippet.EMPTY);
        onEventThread(() -> {
            final PagePanel panel = new PagePanel(Schema.EMPTY);
            panel.set(page);
            final Object button = ((Map<?, ?>)field(field(panel, "pInfo"), "inkButtons")).get("number");
            assertFalse(((InkButton)button).isEnabled());
            assertFalse(all(panel, JButton.class).stream().anyMatch(b -> "Transcribe handwriting…".equals(b.getText())));
            assertTrue(((List<?>)field(field(panel, "inkLayer"), "ink")).isEmpty());
        });
    }

    /** Clicks the pixel of the image shown in the window. */
    private static void clickPixel(final PagePanel panel, final int x, final int modifiers) throws Exception {
        final LayeredImagePanel image = (LayeredImagePanel)field(panel, "pImage");
        final Component view = image.getView();
        for(int i=0; i<view.getWidth(); ++i) {
            for(int j=0; j<view.getHeight(); ++j) {
                if(new Point(x, 0).equals(image.viewToPixel(new Point(i, j)))) {
                    view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_CLICKED, 0, modifiers, i, j, 1, false,
                            MouseEvent.BUTTON1));
                    return;
                }
            }
        }
        throw new AssertionError("Not shown: " + x);
    }

    /** Shows the object and uses the field of the attribute. */
    private static JTextField use(final PagePanel panel, final int object, final String attribute) throws Exception {
        final Object pSnippet = field(panel, "pSnippet");
        ((JList<?>)field(pSnippet, "lObjects")).setSelectedIndex(object);
        final JTextField field = (JTextField)((Map<?, ?>)field(pSnippet, "fields")).get(attribute);
        for(final java.awt.event.FocusListener listener : field.getFocusListeners()) {
            listener.focusGained(new FocusEvent(field, FocusEvent.FOCUS_GAINED));
        }
        return field;
    }

    /** @return the object and attribute whose ink is selected, e.g. "1 surname" */
    private static String selected(final PagePanel panel) throws Exception {
        final Object pSnippet = field(panel, "pSnippet"), draft = field(pSnippet, "inkDraft");
        return draft==null ? "none" : field(draft, "id") + " " + field(pSnippet, "inkAttribute");
    }

    /** Answers the question opened next. */
    private static void question(final String text, final List<String> asked) {
        SwingUtilities.invokeLater(() -> {
            final JDialog question = shown(JDialog.class);
            asked.add(String.valueOf(all(question, JOptionPane.class).get(0).getMessage()));
            click(question, text);
        });
    }

    /** Child 1 and father 2 have one surname on the page: it's marked once. */
    @Test
    public void markedInkIsTakenForAnotherValue() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        final Map<String, Object> child = new LinkedHashMap<>();
        child.put("forename", "Paul");
        child.put("surname", "Huber");
        final Map<String, Ink> ink = new LinkedHashMap<>();
        ink.put("forename", ink(6));
        ink.put("surname", ink(9));
        final Page page = page().withSnippet(new Snippet(Arrays.asList(new Instance(1, "Person", child, ink),
                new Instance(2, "Person"), new Instance(3, "Person", Collections.singletonMap("surname", "Hueber")))));
        final int ctrl = InputEvent.CTRL_DOWN_MASK;
        onEventThread(() -> {
            final PagePanel panel = new PagePanel(Schema.parse("type Page { Text number }",
                    "type Person { Text forename, Text surname, Person father }"));
            panel.set(page);
            final JFrame window = new JFrame();
            try {
                window.add(panel);
                window.pack();

                //nothing to take, or nothing to take it for
                use(panel, 1, "surname");
                clickPixel(panel, 20, ctrl);
                assertEquals(page, panel.get());

                final JTextField surname = use(panel, 1, "surname");
                clickPixel(panel, 9, ctrl);
                assertEquals("Huber", surname.getText());
                assertEquals("still there", "2 surname", selected(panel));
                Instance father = panel.get().getSnippet().getInstance(2);
                assertEquals(Collections.singletonMap("surname", "Huber"), father.getValues());
                assertEquals(Collections.singletonMap("surname", ink(9)), father.getInk());
                assertEquals("drawn once", Arrays.asList(ink(6), ink(9), ink(3)), field(field(panel, "inkLayer"), "ink"));

                //each click goes to the next value sharing it
                final List<String> gone = new ArrayList<>();
                for(int i=0; i<4; ++i) {
                    clickPixel(panel, 9, 0);
                    gone.add(selected(panel));
                }
                assertEquals(Arrays.asList("1 surname", "2 surname", "1 surname", "2 surname"), gone);

                //what is written stays
                final JTextField hueber = use(panel, 2, "surname");
                clickPixel(panel, 9, ctrl);
                assertEquals("Hueber", hueber.getText());
                assertEquals(Collections.singletonMap("surname", ink(9)), panel.get().getSnippet().getInstance(3).getInk());

                //other ink is only replaced if wanted
                final List<String> asked = new ArrayList<>();
                question("Cancel", asked);
                clickPixel(panel, 6, ctrl);
                assertEquals(ink(9), panel.get().getSnippet().getInstance(3).getInk().get("surname"));
                question("Replace", asked);
                clickPixel(panel, 6, ctrl);
                assertEquals(ink(6), panel.get().getSnippet().getInstance(3).getInk().get("surname"));
                assertEquals(2, asked.size());
                assertTrue(asked.get(0), asked.get(0).contains("surname of #3 Person"));
                clickPixel(panel, 6, ctrl);
                assertEquals("the same isn't asked", 2, asked.size());
                assertEquals("each has its own", ink(9), panel.get().getSnippet().getInstance(2).getInk().get("surname"));

                //that of the page itself can be taken too, the page's own takes none
                final JTextField forename = use(panel, 1, "forename");
                clickPixel(panel, 3, ctrl);
                assertEquals("12", forename.getText());
                clickPixel(panel, 3, 0);
                assertEquals("then the page's", "none", selected(panel));
                clickPixel(panel, 9, ctrl);
                assertEquals(page.getInk(), panel.get().getInk());
                clickPixel(panel, 3, 0);
                assertEquals("2 forename", selected(panel));
            } finally {
                window.dispose();
            }
        });
    }
}
