package ahnung;

import ahnung.db.AhnungDatabase;
import ahnung.db.DatabaseFiles;
import ahnung.evidence.Evidence;
import ahnung.evidence.Instance;
import ahnung.evidence.Snippet;
import ahnung.graph.GraphPanel;
import betterswing.blobs.ImmutableFileBlob;
import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.awt.Window;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import javax.swing.JDialog;
import javax.swing.JList;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeFalse;



public class AhnungFrameTest {

    @Rule
    public final TemporaryFolder temporary = new TemporaryFolder();

    @Before
    public void needsScreen() {
        assumeFalse(GraphicsEnvironment.isHeadless());
    }

    private static <T extends Component> T find(final Container container, final Class<T> type) {
        for(final Component component : container.getComponents()) {
            if(type.isInstance(component)) {
                return type.cast(component);
            }
            final T found = component instanceof Container ? find((Container)component, type) : null;
            if(found != null) {
                return found;
            }
        }
        return null;
    }

    private static JMenu menu(final AhnungFrame frame, final String text) {
        for(int i=0; i<frame.getJMenuBar().getMenuCount(); ++i) {
            final JMenu menu = frame.getJMenuBar().getMenu(i);
            if(menu!=null && menu.getText().equals(text)) {
                return menu;
            }
        }
        throw new AssertionError("no menu " + text);
    }

    private static JMenuItem item(final AhnungFrame frame, final String menu, final String text) {
        for(final Component component : menu(frame, menu).getMenuComponents()) {
            if(component instanceof JMenuItem && ((JMenuItem)component).getText().equals(text)) {
                return (JMenuItem)component;
            }
        }
        throw new AssertionError("no item " + text);
    }

    /** Creates a database with one person of each name, each in an evidence of its own. */
    private DatabaseFiles database(final String name, final String... forenames) throws Exception {
        final DatabaseFiles files = DatabaseFiles.inNewFolder(new File(temporary.getRoot(), name));
        try(final AhnungDatabase database = AhnungDatabase.create(files)) {
            for(int i=0; i<forenames.length; ++i) {
                database.insert(new Evidence(new ImmutableFileBlob(forenames[i], new byte[]{1}))
                        .withSnippet(new Snippet(Collections.singletonList(new Instance(1, "Person",
                                Collections.singletonMap("forename", forenames[i]))))), i);
            }
        }
        return files;
    }



    @Test
    public void everyMenuItemHasALetterOfItsOwn() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            final AhnungFrame frame = new AhnungFrame();
            try {
                final Set<Integer> menus = new HashSet<>();
                final Set<KeyStroke> direct = new HashSet<>();
                for(final String name : new String[]{"File", "Edit", "Review", "Help"}) {
                    final JMenu menu = menu(frame, name);
                    assertTrue(name, menu.getDisplayedMnemonicIndex()>=0 && menus.add(menu.getMnemonic()));
                    final Set<Integer> items = new HashSet<>();
                    for(final Component component : menu.getMenuComponents()) {
                        if(component instanceof JMenuItem) {
                            final JMenuItem item = (JMenuItem)component;
                            assertTrue(item.getText(), item.getDisplayedMnemonicIndex() >= 0);
                            assertTrue(item.getText(), items.add(item.getMnemonic()));
                            assertTrue(item.getText(), item instanceof JMenu || item.getAccelerator()==null
                                    || direct.add(item.getAccelerator()));
                        }
                    }
                }
            } finally {
                frame.dispose();
            }
        });
    }

    /** @return the connection, but closing it fails afterwards */
    private static Connection failingToClose(final Connection connection) {
        return (Connection)Proxy.newProxyInstance(AhnungFrameTest.class.getClassLoader(),
                new Class<?>[]{Connection.class}, (proxy, method, args) -> {
                    final Object result = method.invoke(connection, args);
                    if(method.getName().equals("close")) {
                        throw new SQLException("The disk is full");
                    }
                    return result;
                });
    }

    @Test
    public void staysOpenIfClosingTheOneBeforeFails() throws Exception {
        final DatabaseFiles moser = database("Moser", "Theresia");
        final Field field = AhnungFrame.class.getDeclaredField("project");
        field.setAccessible(true);
        SwingUtilities.invokeAndWait(() -> {
            final AhnungFrame frame = new AhnungFrame();
            try {
                final Project project = (Project)field.get(frame);
                project.open(new AhnungDatabase(failingToClose(DriverManager.getConnection(
                        "jdbc:hsqldb:mem:failingtoclose;shutdown=true", "SA", "")), "before"));
                SwingUtilities.invokeLater(() -> {
                    for(final Window window : Window.getWindows()) {
                        if(window instanceof JDialog && window.isShowing()) {
                            window.dispose(); //the message
                        }
                    }
                });
                assertTrue(frame.open(frame, moser, false));
                assertEquals("Moser – Ahnung", frame.getTitle());
                project.removeEvidence(new int[]{0}); //can be changed
                assertEquals(0, project.getDatabase().load().getEvidence().size());
            } catch(final IllegalAccessException | SQLException ex) {
                throw new AssertionError(ex);
            } finally {
                frame.close();
                frame.dispose();
            }
        });
    }

    @Test
    public void goesOnWithAnotherDatabase() throws Exception {
        final DatabaseFiles huber = database("Huber", "Paul", "Anna"), moser = database("Moser", "Theresia");
        final AhnungFrame[] opened = new AhnungFrame[1];
        SwingUtilities.invokeAndWait(() -> {
            opened[0] = new AhnungFrame();
            assertEquals("Ahnung", opened[0].getTitle());
            assertTrue(opened[0].open(opened[0], huber, false));
        });
        final AhnungFrame frame = opened[0];
        final JList<?> list = find(frame.getContentPane(), JList.class);
        final GraphPanel graph = find(frame.getContentPane(), GraphPanel.class);
        try {
            SwingUtilities.invokeAndWait(() -> {
                assertEquals("Huber – Ahnung", frame.getTitle());
                assertEquals(2, list.getModel().getSize());
                graph.setSearch(Search.of("person"));
                assertEquals(2, graph.getMatchCount());
                assertEquals(1, graph.revealMatch(1));
                assertEquals(1, graph.getSelectedEntities().size());
                assertFalse(item(frame, "Edit", "Merge selected…").isEnabled());

                assertTrue(frame.open(frame, moser, false));
                assertTrue("the same ids mean others", graph.getSelectedEntities().isEmpty());
            });
            SwingUtilities.invokeAndWait(() -> {
                assertEquals("Moser – Ahnung", frame.getTitle());
                assertEquals(1, list.getModel().getSize());
                assertEquals("Theresia", ((Evidence)list.getModel().getElementAt(0)).getName());
                assertEquals(1, graph.getMatchCount());
                assertTrue("the one before is closed", !new File(huber.getFolder(), "Huber.lck").exists());

                assertTrue("again", frame.open(frame, moser, false));
                assertEquals(1, list.getModel().getSize());
                assertTrue("back", frame.open(frame, huber, false));
                assertTrue("a new one", frame.open(frame,
                        DatabaseFiles.inNewFolder(new File(temporary.getRoot(), "Gruber")), true));
                assertEquals("Gruber – Ahnung", frame.getTitle());
                assertEquals(0, list.getModel().getSize());
            });
        } finally {
            SwingUtilities.invokeAndWait(() -> {
                frame.close();
                frame.dispose();
            });
        }
        try(final AhnungDatabase database = AhnungDatabase.open(huber)) {
            assertEquals("nothing is lost", 2, database.load().getEvidence().size());
        }
    }
}
