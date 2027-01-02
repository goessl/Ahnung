package ahnung.evidence;

import ahnung.ink.Bitmap;
import ahnung.ink.Ink;
import ahnung.schema.Schema;
import betterswing.blobs.ImmutableFileBlob;
import java.awt.Component;
import java.awt.Container;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import org.junit.Test;
import static org.junit.Assert.*;



public class DocumentPanelTest {

    private static final String TYPES = "type Register { Text title, Text archive }";

    private static Ink ink(final int x) {
        final Bitmap bitmap = new Bitmap(1, 1);
        bitmap.set(0, 0, true);
        return Ink.of(bitmap, x, 0);
    }

    private static Page page(final String name, final int width) throws Exception {
        final ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, 20, BufferedImage.TYPE_INT_RGB), "png", png);
        return new Page(new ImmutableFileBlob(name, png.toByteArray())).withId(name);
    }

    /** Three pages 30, 40 and 50 pixels wide, the title is on the second. */
    private static Document book() throws Exception {
        return new Document(Arrays.asList(page("cover", 30), page("title", 40), page("1", 50)))
                .withType("Register", Collections.singletonMap("title", "Taufbuch 1820"))
                .withPageInk(Collections.singletonMap("title", new PageInk("title", ink(3))));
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

    private static JButton button(final Container container, final String text) {
        return all(container, JButton.class).stream().filter(button -> button.getText().equals(text)).findFirst().get();
    }

    private static int shownWidth(final DocumentPanel panel) {
        return panel.getImagePanel().getImage().getWidth();
    }

    private static boolean shows(final Container container, final String text) {
        return all(container, JLabel.class).stream().anyMatch(
                label -> label.getText()!=null && label.getText().contains(text));
    }

    private static JTextField field(final TypePanel<Document> info, final String text) {
        return all(info, JTextField.class).stream().filter(field -> field.getText().equals(text)).findFirst().get();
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
    public void leafingShowsThePages() throws Exception {
        final Document book = book();
        onEventThread(() -> {
            final DocumentPanel panel = new DocumentPanel(Schema.parse(TYPES, ""));
            panel.set(book);
            final JList<?> list = all(panel, JList.class).get(0);
            assertEquals(30, shownWidth(panel));
            assertTrue(shows(panel, "Page 1 of 3"));
            assertTrue("on another page", panel.getAllInk().isEmpty());
            list.setSelectedIndex(1);
            assertEquals(40, shownWidth(panel));
            assertTrue(shows(panel, "Page 2 of 3"));
            assertEquals(Collections.singletonList(ink(3)), panel.getAllInk());
            list.setSelectedIndices(new int[]{0, 2});
            assertEquals("the last selected", 50, shownWidth(panel));
            list.clearSelection();
            assertEquals(50, shownWidth(panel));
            assertFalse("only looked at", panel.isDirty());
            assertEquals(book, panel.get());
        });
    }

    @Test
    public void transcriptionAppendsToTheDocumentNoteAcrossPages() throws Exception {
        final Document book = book();
        onEventThread(() -> {
            final DocumentPanel panel = new DocumentPanel(Schema.parse(TYPES, ""));
            panel.set(book);
            panel.getInfo().appendTranscription("Cover");
            panel.turnTo("title");
            panel.getInfo().appendTranscription("Taufbuch\n1820");
            assertTrue(panel.isDirty());
            assertEquals(book.withNote("Cover\n\nTaufbuch\n1820"), panel.get());
            panel.setEditable(false);
            panel.turnTo("1");
            assertFalse(button(panel, "Transcribe handwriting…").isVisible());
            panel.setEditable(true);
            assertTrue(button(panel, "Transcribe handwriting…").isVisible());
        });
    }

    @Test
    public void thePageOfAValuesInkIsShown() throws Exception {
        final Document book = book();
        onEventThread(() -> {
            final DocumentPanel panel = new DocumentPanel(Schema.parse(TYPES, ""));
            panel.set(book);
            final JList<?> list = all(panel, JList.class).get(0);
            panel.getInfo().selectAttribute("title");
            assertEquals(40, shownWidth(panel));
            assertEquals(1, list.getSelectedIndex());
            assertEquals(new PageInk("title", ink(3)), panel.getInfo().getSelectedInk());
            list.setSelectedIndex(2);
            assertEquals("leafing on isn't turned back", 50, shownWidth(panel));
            assertNull(panel.getInfo().getSelectedInk());
        });
    }

    /** Clicking into a value turns to the page with its ink, also if nothing can be changed. */
    @Test
    public void thePageOfAValuesInkIsShownWhileOnlyLooking() throws Exception {
        final Document book = book();
        onEventThread(() -> {
            final DocumentPanel panel = new DocumentPanel(Schema.parse(TYPES, ""));
            panel.set(book);
            panel.setEditable(false);
            final javax.swing.JTextField title = all(panel.getInfo(), javax.swing.JTextField.class).stream()
                    .filter(field -> field.getText().equals(book.getValues().get("title"))).findFirst().get();
            for(final java.awt.event.FocusListener listener : title.getFocusListeners()) {
                listener.focusGained(new java.awt.event.FocusEvent(title, java.awt.event.FocusEvent.FOCUS_GAINED));
            }
            assertEquals(40, shownWidth(panel));
            assertEquals(new PageInk("title", ink(3)), panel.getInfo().getSelectedInk());
            assertFalse(panel.isDirty());
        });
    }

    @Test
    public void inkIsMarkedOnThePageShown() throws Exception {
        final Document book = book().withType("Register", new java.util.LinkedHashMap<String, String>() {{
            put("title", "Taufbuch 1820");
            put("archive", "Graz");
        }});
        onEventThread(() -> {
            final DocumentPanel panel = new DocumentPanel(Schema.parse(TYPES, ""));
            panel.set(book);
            final TypePanel<Document> info = panel.getInfo();
            all(panel, JList.class).get(0).setSelectedIndex(2);
            final List<InkButton> buttons = all(info, InkButton.class); //title, archive
            final List<Integer> widths = new ArrayList<>();
            final List<Ink> before = new ArrayList<>();
            final InkEditing editing = (what, ink, confirmation, text, done) -> {
                assertTrue(what, what.endsWith(" of this document"));
                widths.add(shownWidth(panel));
                before.add(ink);
                done.accept(ink(7));
            };
            info.setInkEditing(editing);
            buttons.get(1).doClick();
            assertEquals(new PageInk("1", ink(7)), info.getPageInk().get("archive"));
            assertTrue(panel.isDirty());
            panel.turnTo("title"); //sets the window's own editing
            info.setInkEditing(editing);
            buttons.get(0).doClick();
            assertEquals(new PageInk("title", ink(7)), info.getPageInk().get("title"));
            assertEquals(Arrays.asList(50, 40), widths);
            assertEquals(Arrays.asList(null, ink(3)), before);
            final Map<String, PageInk> marked = panel.get().getPageInk();
            assertEquals(new PageInk("1", ink(7)), marked.get("archive"));
            assertEquals(new PageInk("title", ink(7)), marked.get("title"));
            assertEquals(Collections.singletonList(ink(7)), panel.getAllInk());
        });
    }

    @Test
    public void theOrderCanBeChanged() throws Exception {
        final Document book = book();
        onEventThread(() -> {
            final DocumentPanel panel = new DocumentPanel(Schema.parse(TYPES, ""));
            panel.setEditable(true);
            panel.set(book);
            final JList<?> list = all(panel, JList.class).get(0);
            list.setSelectedIndices(new int[]{1, 2});
            button(panel, "˄").doClick();
            assertArrayEquals(new int[]{0, 1}, list.getSelectedIndices());
            assertEquals("still the same page", 50, shownWidth(panel));
            assertTrue(shows(panel, "Page 2 of 3"));
            assertTrue(panel.isDirty());
            final List<Page> pages = book.getPages();
            assertEquals(book.withPages(Arrays.asList(pages.get(1), pages.get(2), pages.get(0))), panel.get());
            button(panel, "˅").doClick();
            assertFalse("as it was", panel.isDirty());
            panel.setEditable(false);
            assertFalse(button(panel, "˄").isEnabled());
        });
    }

    @Test
    public void pagesAreDragged() throws Exception {
        final Document book = book();
        final DocumentPanel[] panel = new DocumentPanel[1];
        final JList<?>[] list = new JList<?>[1];
        onEventThread(() -> {
            panel[0] = new DocumentPanel(Schema.parse(TYPES, ""));
            panel[0].setEditable(true);
            panel[0].set(book);
            list[0] = all(panel[0], JList.class).get(0);
            list[0].setSelectedIndex(1);
            assertEquals("0 ABOVE 0", Dragging.drag(list[0], 2, 0, 50, 0.3).toString());
        });
        final List<Page> pages = book.getPages();
        onEventThread(() -> { //dropped then
            assertEquals(book.withPages(Arrays.asList(pages.get(2), pages.get(0), pages.get(1))), panel[0].get());
            assertArrayEquals(new int[]{0}, list[0].getSelectedIndices());
            assertEquals("the one dragged", 50, shownWidth(panel[0]));
            assertTrue(shows(panel[0], "Page 1 of 3"));
            assertTrue(panel[0].isDirty());
            assertEquals("3 BELOW 2", Dragging.drag(list[0], 0, 3, 50, 0.5).toString());
        });
        onEventThread(() -> {
            assertFalse("as it was", panel[0].isDirty());
            assertTrue(shows(panel[0], "Page 3 of 3"));
            assertEquals("1 BELOW 0", Dragging.drag(list[0], 0, 0, 50, 0.9).toString());
        });
        onEventThread(() -> {
            assertFalse("dropped where it was", panel[0].isDirty());
            panel[0].setEditable(false);
            assertFalse(list[0].getDragEnabled());
        });
    }

    @Test
    public void aNewDocumentNeedsNothing() throws Exception {
        final Document added = new Document(book().getPages());
        onEventThread(() -> {
            final DocumentPanel panel = DocumentPanel.ofNew(Schema.parse(TYPES, ""), added);
            panel.setEditable(true);
            final TypePanel<Document> info = panel.getInfo();
            assertTrue("a document has no image of its own", all(info, JButton.class).stream()
                    .noneMatch(button -> button.getText().equals("📂") || button.getText().equals("💾")));
            assertFalse(button(panel, "✎").isVisible());
            assertEquals(added, panel.get());
            info.set(added.withType("Register", Collections.<String, String>emptyMap()));
            assertEquals("Register", panel.get().getType());
            info.set(Titles.named(added, "Taufbuch"));
            assertEquals(Titles.named(added, "Taufbuch"), panel.get());
            assertEquals("Taufbuch", field(info, "Taufbuch").getText());
        });
    }

    @Test
    public void pagesWithoutImagesAndNoPagesAreShownToo() throws Exception {
        final Page lost = new Page("lost", Image.NONE, null, Collections.<String, String>emptyMap(), Snippet.EMPTY);
        onEventThread(() -> {
            final DocumentPanel panel = new DocumentPanel(Schema.EMPTY);
            final Document book = new Document(Collections.singletonList(lost));
            panel.set(book);
            assertTrue(shows(panel, "Not a readable image"));
            assertEquals(book, panel.get());
            panel.set(book.withPages(Collections.<Page>emptyList()));
            assertTrue(shows(panel, "No pages"));
            assertFalse(panel.isDirty());
        });
    }
}
