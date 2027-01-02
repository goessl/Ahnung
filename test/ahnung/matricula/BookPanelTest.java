package ahnung.matricula;

import ahnung.evidence.Document;
import ahnung.evidence.Page;
import betterswing.blobs.ImmutableFileBlob;
import java.awt.Component;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import javax.swing.JLabel;
import javax.swing.JRadioButton;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import org.junit.Test;
import static org.junit.Assert.*;



public class BookPanelTest {

    private static final MatriculaBook BOOK = MatriculaBookTest.book("Taufbuch", "Graz-Hl. Erloeser", "935");

    private static <T extends Component> List<T> all(final BookPanel panel, final Class<T> type) {
        return Arrays.stream(panel.getComponents()).filter(type::isInstance).map(type::cast).collect(Collectors.toList());
    }

    /** @return the choices, the one chosen in brackets */
    private static List<String> choices(final BookPanel panel) {
        return all(panel, JRadioButton.class).stream().map(button -> button.isSelected()
                ? "[" + button.getText() + "]" : button.getText()).collect(Collectors.toList());
    }

    private static void choose(final BookPanel panel, final int index) {
        all(panel, JRadioButton.class).get(index).setSelected(true);
    }

    /** @return the attributes: those that can be edited with *, then the remark */
    private static List<String> attributes(final BookPanel panel) {
        final List<String> shown = new ArrayList<>();
        final List<Component> components = Arrays.asList(panel.getComponents());
        for(final JTextField field : all(panel, JTextField.class)) {
            shown.add((field.getText() + (field.isEditable() ? "* " : " ")
                    + ((JLabel)components.get(components.indexOf(field) + 1)).getText()).trim());
        }
        return shown;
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
    public void aNewDocumentGetsTheAttributes() throws Exception {
        onEventThread(() -> {
            final BookPanel panel = new BookPanel(BOOK, Collections.<Document>emptyList(), null);
            assertEquals(Arrays.asList("[Create a document]", "Add the scan on its own"), choices(panel));
            assertEquals(Arrays.asList("Taufbuch*", "Graz-Hl. Erloeser*", "935*"), attributes(panel));
            all(panel, JTextField.class).get(1).setText(" Graz-Hl. Erlöser ");
            all(panel, JTextField.class).get(2).setText(" ");
            choose(panel, 1);
            assertNull(panel.getDocument());
            assertEquals(Arrays.asList("", "", ""), attributes(panel));
            choose(panel, 0);
            assertEquals("what was typed stays", " Graz-Hl. Erlöser *", " " + attributes(panel).get(1));
            final Document made = panel.getDocument();
            assertEquals("MatriculaOnlineBook", made.getType());
            assertEquals(MatriculaBookTest.document("Taufbuch", "Graz-Hl. Erlöser").getValues(), made.getValues());
            assertTrue(made.getPages().isEmpty());
        });
    }

    @Test
    public void aDocumentKeepsItsOwnAttributes() throws Exception {
        final Document book = MatriculaBookTest.document("Baptisms", "Graz-Hl. Erlöser").withNote("mine");
        final Document same = MatriculaBookTest.document("Taufbuch", "Graz-Hl. Erloeser", "935");
        onEventThread(() -> {
            final BookPanel panel = new BookPanel(BOOK, Arrays.asList(book, same), null);
            assertEquals(Arrays.asList("[Add to “Baptisms”, 0 pages]", "Add to “Taufbuch”, 0 pages",
                    "Create a document", "Add the scan on its own"), choices(panel));
            assertEquals(Arrays.asList("Baptisms stays, “Taufbuch” on Matricula Online", "Graz-Hl. Erlöser",
                    "935* is added"), attributes(panel));
            final Map<String, String> values = MatriculaBookTest.document("Baptisms", "Graz-Hl. Erlöser", "935").getValues();
            assertEquals("the rest stays", book.withType(null, values), panel.getDocument());

            choose(panel, 1);
            assertEquals(Arrays.asList("Taufbuch", "Graz-Hl. Erloeser", "935"), attributes(panel));
            assertEquals(same, panel.getDocument());
            choose(panel, 2);
            assertEquals(Arrays.asList("Taufbuch*", "Graz-Hl. Erloeser*", "935*"), attributes(panel));
            assertEquals("Add to “Taufbuch”, 0 pages", all(new BookPanel(BOOK, Arrays.asList(book, same), same),
                    JRadioButton.class).stream().filter(JRadioButton::isSelected).findFirst().get().getText());
        });
    }

    @Test
    public void severalDocumentsOfAnUnknownBook() throws Exception {
        final Document a = MatriculaBookTest.document("a"), b = MatriculaBookTest.document("b");
        onEventThread(() -> {
            assertEquals(Arrays.asList("[Add to the document of 1 page]", "Add the scan on its own"), choices(new BookPanel(
                    MatriculaBook.UNKNOWN, Arrays.asList(new Document(Arrays.asList(new Page(new ImmutableFileBlob())))), null)));
            final BookPanel panel = new BookPanel(MatriculaBook.UNKNOWN, Arrays.asList(a, b), b);
            assertEquals(Arrays.asList("Add to “a”, 0 pages", "[Add to “b”, 0 pages]", "Add the scan on its own"),
                    choices(panel));
            assertTrue(attributes(panel).isEmpty());
            assertSame("unchanged", b.getId(), panel.getDocument().getId());
            assertEquals(b, panel.getDocument());
        });
    }
}
