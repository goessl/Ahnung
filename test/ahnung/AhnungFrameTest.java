package ahnung;

import ahnung.db.AhnungDatabase;
import ahnung.db.DatabaseDialog.Mode;
import ahnung.db.DatabaseFiles;
import ahnung.evidence.Document;
import ahnung.evidence.Dragging;
import ahnung.evidence.Instance;
import ahnung.evidence.Page;
import ahnung.evidence.PageInk;
import ahnung.evidence.Snippet;
import ahnung.graph.GraphPanel;
import ahnung.ink.Bitmap;
import ahnung.ink.Ink;
import ahnung.matricula.MatriculaBook;
import ahnung.matricula.MatriculaBookTest;
import ahnung.matricula.MatriculaOnline;
import ahnung.schema.Schema;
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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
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
import static ahnung.evidence.Titles.document;
import static ahnung.evidence.Titles.named;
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
                database.insert(new Page(new ImmutableFileBlob(forenames[i], new byte[]{1}))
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
                assertTrue(frame.open(frame, moser, Mode.EDIT));
                assertEquals("Moser – Ahnung", frame.getTitle());
                project.removeEvidence(Collections.singleton(project.getEvidence().get(0).getId())); //can be changed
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
            assertTrue(opened[0].open(opened[0], huber, Mode.EDIT));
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

                assertTrue(frame.open(frame, moser, Mode.EDIT));
                assertTrue("the same ids mean others", graph.getSelectedEntities().isEmpty());
            });
            SwingUtilities.invokeAndWait(() -> {
                assertEquals("Moser – Ahnung", frame.getTitle());
                assertEquals(1, list.getModel().getSize());
                assertEquals("Theresia", ((Page)list.getModel().getElementAt(0)).getTitle());
                assertEquals(1, graph.getMatchCount());
                assertTrue("the one before is closed", !new File(huber.getFolder(), "Huber.lck").exists());

                assertTrue("again", frame.open(frame, moser, Mode.EDIT));
                assertEquals(1, list.getModel().getSize());
                assertTrue("back", frame.open(frame, huber, Mode.EDIT));
                assertTrue("a new one", frame.open(frame,
                        DatabaseFiles.inNewFolder(new File(temporary.getRoot(), "Gruber")), Mode.CREATE));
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

    private static Object field(final Object object, final String name) throws ReflectiveOperationException {
        final Field field = object.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(object);
    }

    private static List<String> names(final JList<?> list, final boolean selected) {
        final List<String> names = new ArrayList<>();
        for(int i=0; i<list.getModel().getSize(); ++i) {
            if(!selected || list.isSelectedIndex(i)) {
                names.add(list.getModel().getElementAt(i).toString());
            }
        }
        return names;
    }

    private static void press(final JList<?> list, final int key) {
        list.getActionMap().get(list.getInputMap().get(KeyStroke.getKeyStroke(key, 0))).actionPerformed(null);
    }

    @Test
    public void documentsAreExpandedAndTheirPagesTakenOut() throws Exception {
        final DatabaseFiles files = database("Huber", "Paul", "Anna", "Maria", "Theresia");
        SwingUtilities.invokeAndWait(() -> {
            final AhnungFrame frame = new AhnungFrame();
            try {
                assertTrue(frame.open(frame, files, Mode.EDIT));
                final Project project = (Project)field(frame, "project");
                final JList<?> list = find(frame.getContentPane(), JList.class);
                final JMenuItem combine = item(frame, "Edit", "Combine into document…"),
                        takeOut = item(frame, "Edit", "Take out of document");
                assertFalse(combine.isEnabled());
                list.setSelectedIndices(new int[]{1, 2});
                assertTrue(combine.isEnabled());
                assertFalse(takeOut.isEnabled());
                final List<Page> pages = new ArrayList<>();
                list.getSelectedValuesList().forEach(page -> pages.add((Page)page));
                project.combine(document("book", pages));
                assertEquals(Arrays.asList("Paul", "book", "Theresia"), names(list, false));

                //→ and ← like in a tree; what is selected stays, also below
                list.setSelectedIndices(new int[]{1, 2});
                list.getSelectionModel().setLeadSelectionIndex(1);
                list.setSelectedIndices(new int[]{2, 1});
                assertEquals("Combine with “book”", combine.getText());
                combine.doClick();
                assertEquals(Arrays.asList("Paul", "book", "Anna", "Maria", "Theresia"), names(list, false));
                assertEquals(Arrays.asList("Theresia"), names(list, true));
                assertEquals("Combine into document…", combine.getText());
                press(list, java.awt.event.KeyEvent.VK_LEFT);
                assertEquals(Arrays.asList("book"), names(list, true));
                press(list, java.awt.event.KeyEvent.VK_LEFT);
                assertEquals(Arrays.asList("Paul", "book"), names(list, false));
                assertEquals("Split into single pages…", takeOut.getText());
                press(list, java.awt.event.KeyEvent.VK_RIGHT);
                assertEquals(5, list.getModel().getSize());
                assertEquals(Arrays.asList("book"), names(list, true));

                //pages move in their document
                list.setSelectedIndex(4);
                ((javax.swing.JButton)field(frame, "btEvidenceListUp")).doClick();
                assertEquals(Arrays.asList("Paul", "book", "Anna", "Theresia", "Maria"), names(list, false));
                assertEquals(Arrays.asList("Theresia"), names(list, true));
                list.setSelectedIndices(new int[]{2, 3});
                assertTrue(takeOut.isEnabled());
                takeOut.doClick();
                assertEquals(Arrays.asList("Paul", "book", "Maria", "Anna", "Theresia"), names(list, false));
                assertEquals(Arrays.asList("Anna", "Theresia"), names(list, true));

                //a search shows the pages found
                press(list, java.awt.event.KeyEvent.VK_LEFT); //nothing to collapse
                list.setSelectedIndex(1);
                press(list, java.awt.event.KeyEvent.VK_LEFT);
                final javax.swing.JTextField search = (javax.swing.JTextField)field(frame, "tfSearch");
                search.setText("book maria");
                search.getActionMap().get("nextMatch").actionPerformed(null);
                assertEquals(Arrays.asList("book", "Maria"), names(list, false));
                search.getActionMap().get("clearSearch").actionPerformed(null);
                assertEquals(Arrays.asList("Paul", "book", "Anna", "Theresia"), names(list, false));
                assertEquals(project.getEvidence(), project.getDatabase().load().getEvidence());
            } catch(final ReflectiveOperationException | SQLException ex) {
                throw new AssertionError(ex);
            } finally {
                frame.close();
                frame.dispose();
            }
        });
    }

    @FunctionalInterface
    private interface Step {
        void run() throws Exception;
    }

    private static void onEventThread(final Step step) throws Exception {
        final Throwable[] thrown = {null};
        SwingUtilities.invokeAndWait(() -> {
            try {
                step.run();
            } catch(final Throwable ex) {
                thrown[0] = ex;
            }
        });
        if(thrown[0] != null) {
            throw new AssertionError(thrown[0].getMessage(), thrown[0]);
        }
    }

    /**
     * Presses the button in the next question, once it's asked.
     *
     * @return released when it's pressed: while the question is open other events go on
     */
    private static CountDownLatch answering(final String text) {
        return answering(text, new ArrayList<>());
    }

    /** @param asked gets the title and the first line of the question */
    private static CountDownLatch answering(final String text, final List<String> asked) {
        final CountDownLatch answered = new CountDownLatch(1);
        final javax.swing.Timer timer = new javax.swing.Timer(20, null);
        timer.addActionListener(e -> {
            for(final Window window : Window.getWindows()) {
                if(window.isShowing() && window instanceof JDialog) {
                    timer.stop();
                    asked.add(((JDialog)window).getTitle() + ": " + String.valueOf(find(((JDialog)window).getContentPane(),
                            javax.swing.JOptionPane.class).getMessage()).split("\n")[0]);
                    button(((JDialog)window).getContentPane(), text).doClick();
                    answered.countDown();
                    return;
                }
            }
        });
        timer.start();
        return answered;
    }

    /** They are only stored with a decision. */
    @Test
    public void undecidedNotesArentLostWithoutAsking() throws Exception {
        final DatabaseFiles huber = database("Huber"), moser = database("Moser", "Anna");
        final AhnungFrame[] frame = new AhnungFrame[1];
        final GraphPanel[] graph = new GraphPanel[1];
        final List<String> asked = new ArrayList<>();
        onEventThread(() -> {
            frame[0] = new AhnungFrame();
            assertTrue(frame[0].open(frame[0], huber, Mode.EDIT));
            for(final String surname : new String[]{"Huber", "Hueber"}) {
                final java.util.Map<String, Object> paul = new java.util.HashMap<>();
                paul.put("forename", "Paul");
                paul.put("surname", surname);
                ((Project)field(frame[0], "project")).addEvidence(new Page(new ImmutableFileBlob(surname, new byte[]{1}))
                        .withSnippet(new Snippet(Collections.singletonList(new Instance(1, "Person", paul)))));
            }
            graph[0] = (GraphPanel)field(frame[0], "pGraph");
        });
        try {
            final int[] matches = {-1};
            for(int i=0; i<200 && matches[0]<1; ++i) {
                Thread.sleep(20);
                onEventThread(() -> matches[0] = graph[0].getPossibleMatchCount());
            }
            assertEquals(1, matches[0]);
            onEventThread(() -> {
                ((JList<?>)field(graph[0], "lMatches")).setSelectedIndex(0);
                ((ahnung.evidence.NoteArea)field(graph[0], "matchNoteArea")).set("look at the index");
                answering("Cancel", asked);
                assertFalse(frame[0].open(frame[0], moser, Mode.EDIT));
                assertEquals("Huber", ((Project)field(frame[0], "project")).getDatabase().getName());
                assertEquals(1, graph[0].getUndecidedNotes().size());
                assertTrue("the same again keeps them", frame[0].open(frame[0], huber, Mode.VIEW));
                answering("Discard", asked);
                assertTrue(frame[0].open(frame[0], moser, Mode.EDIT));
                assertEquals("Moser", ((Project)field(frame[0], "project")).getDatabase().getName());
                assertEquals(2, asked.size());
            });
        } finally {
            onEventThread(() -> {
                frame[0].close();
                frame[0].dispose();
            });
        }
    }

    /** Drags in the list and waits until what was dropped is moved. */
    private static String drag(final JList<?> list, final int row, final int to, final int x, final double y)
            throws Exception {
        final String[] shown = new String[1];
        onEventThread(() -> shown[0] = String.valueOf(Dragging.drag(list, row, to, x, y)).replaceAll("^\\d+ (?=\\d+ [A-Z])", ""));
        onEventThread(() -> { });
        return shown[0];
    }

    @Test
    public void evidenceIsDragged() throws Exception {
        final DatabaseFiles files = database("Huber", "Paul", "Anna", "Maria", "Theresia");
        final AhnungFrame[] frame = new AhnungFrame[1];
        final JList<?>[] lists = new JList<?>[1];
        onEventThread(() -> {
            frame[0] = new AhnungFrame();
            assertTrue(frame[0].open(frame[0], files, Mode.EDIT));
            lists[0] = find(frame[0].getContentPane(), JList.class);
            final Project project = (Project)field(frame[0], "project");
            final Bitmap dot = new Bitmap(1, 1);
            dot.set(0, 0, true);
            final List<Page> pages = Arrays.asList((Page)project.getEvidence().get(1), (Page)project.getEvidence().get(2));
            project.combine(named(new Document(pages).withType(null, Collections.singletonMap("title", "I")), "book")
                    .withPageInk(Collections.singletonMap("title", new PageInk(pages.get(0).getId(), Ink.of(dot, 0, 0)))));
        });
        final JList<?> list = lists[0];
        final Project project = (Project)field(frame[0], "project");
        try {
            //only the one grabbed, though all are selected; on a collapsed document it's its last page
            onEventThread(() -> list.setSelectionInterval(0, 2));
            assertEquals("2 AROUND 1", drag(list, 2, 1, 100, 0.5));
            assertEquals(Arrays.asList("Paul", "book"), names(list, false));
            assertEquals("where it is", Arrays.asList("book"), names(list, true));
            onEventThread(() -> press(list, java.awt.event.KeyEvent.VK_RIGHT));
            assertEquals(Arrays.asList("Paul", "book", "Anna", "Maria", "Theresia"), names(list, false));

            //in the document
            drag(list, 4, 2, 100, 0.9);
            assertEquals(Arrays.asList("Paul", "book", "Anna", "Theresia", "Maria"), names(list, false));
            assertEquals(Arrays.asList("Theresia"), names(list, true));
            //into it at a place, then out of it
            drag(list, 0, 2, 100, 0.9);
            assertEquals(Arrays.asList("book", "Anna", "Paul", "Theresia", "Maria"), names(list, false));
            drag(list, 2, 0, 100, 0.1);
            assertEquals(Arrays.asList("Paul", "book", "Anna", "Theresia", "Maria"), names(list, false));
            drag(list, 3, 4, 10, 0.9); //left of the pages: after the document
            assertEquals(Arrays.asList("Paul", "book", "Anna", "Maria", "Theresia"), names(list, false));
            assertEquals(3, project.getEvidence().size());
            //the document with its pages
            drag(list, 1, 5, 100, 0.5);
            assertEquals(Arrays.asList("Paul", "Theresia", "book", "Anna", "Maria"), names(list, false));
            assertEquals(Arrays.asList("book"), names(list, true));

            //the ink of the title is on Anna
            CountDownLatch answered = answering("Cancel");
            drag(list, 3, 0, 100, 0.1);
            assertTrue("asked", answered.await(15, TimeUnit.SECONDS));
            onEventThread(() -> { });
            assertEquals(Arrays.asList("Paul", "Theresia", "book", "Anna", "Maria"), names(list, false));
            assertFalse(project.getEvidence().get(2).getPageInk().isEmpty());
            answered = answering("Move");
            drag(list, 3, 0, 100, 0.1);
            assertTrue("asked", answered.await(15, TimeUnit.SECONDS));
            onEventThread(() -> { });
            assertEquals(Arrays.asList("Anna", "Paul", "Theresia", "book", "Maria"), names(list, false));
            assertTrue(project.getEvidence().get(3).getPageInk().isEmpty());

            //between others only if all are shown, on documents always
            onEventThread(() -> {
                final javax.swing.JTextField search = (javax.swing.JTextField)field(frame[0], "tfSearch");
                search.setText("a");
                search.getActionMap().get("nextMatch").actionPerformed(null);
            });
            assertEquals(Arrays.asList("Anna", "Paul", "Theresia", "book", "Maria"), names(list, false));
            assertEquals("null", drag(list, 0, 2, 100, 0.9));
            assertEquals("1 AROUND 3", drag(list, 0, 3, 100, 0.9));
            assertEquals(Arrays.asList("Paul", "Theresia", "book", "Maria", "Anna"), names(list, false));
            assertEquals(Arrays.asList("Anna"), names(list, true));
            assertEquals(project.getEvidence(), project.getDatabase().load().getEvidence());
        } finally {
            onEventThread(() -> {
                frame[0].close();
                frame[0].dispose();
            });
        }
    }

    /** Presses OK in the next window with this title, or gives up after a while. */
    private static javax.swing.Timer confirming(final String title, final List<String> seen) {
        return confirming(title, "OK", seen);
    }

    private static javax.swing.Timer confirming(final String title, final String answer, final List<String> seen) {
        final long end = System.currentTimeMillis() + 15_000;
        final javax.swing.Timer timer = new javax.swing.Timer(50, null);
        timer.addActionListener(e -> {
            for(final java.awt.Window window : java.awt.Window.getWindows()) {
                if(window.isShowing() && window instanceof javax.swing.JFrame
                        && !(window instanceof AhnungFrame)) {
                    final javax.swing.JFrame shown = (javax.swing.JFrame)window;
                    final boolean late = System.currentTimeMillis() > end;
                    if(shown.getTitle().equals(title) || late) {
                        timer.stop();
                        seen.add(late ? "late: " + shown.getTitle() : title);
                        button(shown.getContentPane(), late ? "Cancel" : answer).doClick();
                    }
                }
            }
        });
        timer.start();
        return timer;
    }

    private static javax.swing.JButton button(final java.awt.Container container, final String text) {
        for(final java.awt.Component component : container.getComponents()) {
            if(component instanceof javax.swing.JButton && text.equals(((javax.swing.JButton)component).getText())) {
                return (javax.swing.JButton)component;
            }
            final javax.swing.JButton found = component instanceof java.awt.Container
                    ? button((java.awt.Container)component, text) : null;
            if(found != null) {
                return found;
            }
        }
        return null;
    }

    @Test
    public void matriculaScansJoinTheirRegister() throws Exception {
        final DatabaseFiles files = database("Huber", "Paul");
        SwingUtilities.invokeAndWait(() -> {
            final AhnungFrame frame = new AhnungFrame();
            try {
                assertTrue(frame.open(frame, files, Mode.EDIT));
                final Project project = (Project)field(frame, "project");
                final List<String> seen = new ArrayList<>();
                for(final int pg : new int[]{3, 9, 5}) {
                    final java.net.URI page = java.net.URI.create(
                            "https://data.matricula-online.eu/de/oesterreich/wien/01-st-stephan/01-001/?pg=" + pg);
                    final Page scan = MatriculaOnline.evidence(new ImmutableFileBlob("scan" + pg, new byte[]{1}), page);
                    confirming(pg==5 ? "New page of register: scan5" : "New evidence: scan" + pg, seen);
                    frame.addMatricula(scan, page, MatriculaBook.UNKNOWN);
                    if(pg == 9) {
                        project.combine(document("register", Arrays.asList(
                                (Page)project.getEvidence().get(1), (Page)project.getEvidence().get(2))));
                    }
                }
                assertEquals(Arrays.asList("New evidence: scan3", "New evidence: scan9", "New page of register: scan5"), seen);
                assertNotNull(project.getSchema().getEvidenceType("MatriculaOnlinePage"));
                final JList<?> list = find(frame.getContentPane(), JList.class);
                assertEquals(Arrays.asList("Paul", "register", "scan3", "scan5", "scan9"), names(list, false));
                assertEquals(Arrays.asList("scan5"), names(list, true));
                assertEquals(project.getEvidence(), project.getDatabase().load().getEvidence());
            } catch(final ReflectiveOperationException | SQLException ex) {
                throw new AssertionError(ex);
            } finally {
                frame.close();
                frame.dispose();
            }
        });
    }

    /** The book is made with its first scan and found again, also by its attributes only. */
    @Test
    public void matriculaScansMakeTheirBook() throws Exception {
        final DatabaseFiles files = database("Huber", "Paul");
        onEventThread(() -> {
            final AhnungFrame frame = new AhnungFrame();
            try {
                assertTrue(frame.open(frame, files, Mode.EDIT));
                final Project project = (Project)field(frame, "project");
                final Schema before = project.getSchema();
                final JList<?> list = find(frame.getContentPane(), JList.class);
                final List<String> seen = new ArrayList<>();

                //cancelled in the question and in the window of the page: nothing is made
                CountDownLatch answered = answering("Cancel");
                addMatricula(frame, 3);
                assertEquals("asked", 0, answered.getCount());
                answered = answering("OK");
                confirming("New page of Taufindex 1786-1938: scan3", "Cancel", seen);
                addMatricula(frame, 3);
                assertEquals("asked", 0, answered.getCount());
                assertEquals(Arrays.asList("Paul"), names(list, false));
                assertEquals("without the types too", before, project.getSchema());

                answered = answering("OK");
                confirming("New page of Taufindex 1786-1938: scan3", seen);
                addMatricula(frame, 3);
                assertEquals("asked", 0, answered.getCount());
                assertEquals(Arrays.asList("Paul", "Taufindex 1786-1938", "scan3"), names(list, false));
                assertEquals(Arrays.asList("scan3"), names(list, true));
                Document book = (Document)project.getEvidence().get(1);
                assertEquals("MatriculaOnlineBook", book.getType());
                assertEquals("Graz-Karlau", book.getValues().get("parish"));
                assertEquals("935", book.getValues().get("signature"));
                assertNotNull(project.getSchema().getEvidenceType("MatriculaOnlineBook"));
                assertNotNull(project.getSchema().getEvidenceType("MatriculaOnlinePage"));

                //known by now: nothing is asked, the window of the page opens at once
                confirming("New page of Taufindex 1786-1938: scan1", seen);
                addMatricula(frame, 1);
                assertEquals(Arrays.asList("Paul", "Taufindex 1786-1938", "scan1", "scan3"), names(list, false));

                //what the document hasn't got is added
                final java.util.Map<String, String> values = new java.util.LinkedHashMap<>(book.getValues());
                values.remove("signature");
                values.put("name", "Index");
                book = (Document)project.getEvidence().get(1);
                project.setDocument(book.withType(book.getType(), values).withNote("mine"));
                answered = answering("OK");
                confirming("New page of Index: scan2", seen);
                addMatricula(frame, 2);
                assertEquals("asked", 0, answered.getCount());
                assertEquals(Arrays.asList("Paul", "Index", "scan1", "scan2", "scan3"), names(list, false));
                book = (Document)project.getEvidence().get(1);
                assertEquals("935", book.getValues().get("signature"));
                assertEquals("mine", book.getNote());

                //without the address of a page its attributes tell it, that's asked
                project.takeOut(Collections.singleton(book.getId()));
                project.removeEvidence(Arrays.asList(project.getEvidence().get(2).getId(), project.getEvidence().get(3).getId()));
                project.combine(new Document(Collections.singletonList((Page)project.getEvidence().get(0)))
                        .withType(book.getType(), book.getValues()));
                project.setPage(((Page)project.getEvidence().get(1)).withNote("alone"), null);
                answered = answering("OK");
                confirming("New page of Index: scan5", seen);
                addMatricula(frame, 5);
                assertEquals("asked", 0, answered.getCount());
                assertEquals(Arrays.asList("Paul", "scan5"), project.getEvidence().get(0).getPages().stream()
                        .map(Page::toString).collect(java.util.stream.Collectors.toList()));
                assertEquals(Arrays.asList("New page of Taufindex 1786-1938: scan3", "New page of Taufindex 1786-1938: scan3",
                        "New page of Taufindex 1786-1938: scan1", "New page of Index: scan2", "New page of Index: scan5"), seen);
                assertEquals(project.getEvidence(), project.getDatabase().load().getEvidence());
            } finally {
                frame.close();
                frame.dispose();
            }
        });
    }

    /** Adds the scan of the page of a book as if it was downloaded. */
    private static void addMatricula(final AhnungFrame frame, final int pg) {
        final java.net.URI page = java.net.URI.create(
                "https://data.matricula-online.eu/de/oesterreich/graz-seckau/graz-karlau/935/?pg=" + pg);
        frame.addMatricula(MatriculaOnline.evidence(new ImmutableFileBlob("scan" + pg, new byte[]{1}), page), page,
                MatriculaBookTest.book("Taufindex 1786-1938", "Graz-Karlau", "935"));
    }

    /** Nothing has to have a name: windows, menus and questions do without. */
    @Test
    public void evidenceWithoutNamesIsShown() throws Exception {
        final DatabaseFiles files = database("Huber", "Paul");
        onEventThread(() -> {
            final AhnungFrame frame = new AhnungFrame();
            try {
                assertTrue(frame.open(frame, files, Mode.EDIT));
                final Project project = (Project)field(frame, "project");
                project.addEvidence(new Page(new ImmutableFileBlob()));
                project.addEvidence(new Document(Arrays.asList(new Page(new ImmutableFileBlob()), new Page(new ImmutableFileBlob()))));
                final JList<?> list = find(frame.getContentPane(), JList.class);
                list.setSelectedIndex(2);
                press(list, java.awt.event.KeyEvent.VK_RIGHT);
                assertEquals(Arrays.asList("Paul", "a page", "a document", "a page", "a page"), names(list, false));

                final String[] titles = {"Edit evidence", "Edit document", null, "Edit evidence: page 2 of a document"};
                final String[] questions = {"the page", "the document with all 2 pages", null, "page 2 of a document"};
                final List<String> seen = new ArrayList<>(), asked = new ArrayList<>();
                for(int i=0; i<titles.length; ++i) {
                    list.setSelectedIndex(i + 1);
                    if(titles[i] != null) {
                        confirming(titles[i], "Cancel", seen);
                        press(list, java.awt.event.KeyEvent.VK_ENTER);
                        assertEquals(titles[i], seen.get(seen.size() - 1));
                        answering("Cancel", asked);
                        press(list, java.awt.event.KeyEvent.VK_DELETE);
                        assertEquals("Remove evidence: Remove " + questions[i] + " from the database? This can't be undone.",
                                asked.get(asked.size() - 1));
                    }
                }
                assertEquals(3, asked.size());

                list.setSelectedIndices(new int[]{1, 2});
                assertEquals("Combine with the document", ((JMenuItem)field(frame, "miCombine")).getText());
                for(int i=0; i<list.getModel().getSize(); ++i) {
                    final javax.swing.JComponent row = (javax.swing.JComponent)rendered(list, i);
                    assertFalse(row.getToolTipText(), String.valueOf(row.getToolTipText()).contains("unnamed"));
                    assertEquals(i == 0, find(row, javax.swing.JLabel.class) != null && shown(row).contains("Paul"));
                }
                assertTrue(((javax.swing.JComponent)rendered(list, 4)).getToolTipText().contains("Page 2 of 2 in a document"));
            } finally {
                frame.close();
                frame.dispose();
            }
        });
    }

    private static <E> Component rendered(final JList<E> list, final int row) {
        return list.getCellRenderer().getListCellRendererComponent(list, list.getModel().getElementAt(row), row, false, false);
    }

    /** @return the texts of all visible labels */
    private static List<String> shown(final Container container) {
        final List<String> texts = new ArrayList<>();
        for(final Component component : container.getComponents()) {
            if(component instanceof javax.swing.JLabel && component.isVisible()) {
                texts.add(((javax.swing.JLabel)component).getText());
            } else if(component instanceof Container) {
                texts.addAll(shown((Container)component));
            }
        }
        return texts;
    }

    /** @return the texts of the visible menu items, each with a letter */
    private static List<String> items(final AhnungFrame frame, final String menu) {
        final List<String> texts = new ArrayList<>();
        for(final Component component : menu(frame, menu).getMenuComponents()) {
            if(component instanceof JMenuItem) {
                final JMenuItem item = (JMenuItem)component;
                if(item.isVisible()) {
                    assertTrue(item.getText(), item.getDisplayedMnemonicIndex() >= 0);
                    texts.add(item.getText());
                } else {
                    assertFalse("its keys would work: " + item.getText(), item.isEnabled());
                }
            }
        }
        return texts;
    }

    /** @return the texts of the buttons that can be seen */
    private static List<String> buttons(final Container container) {
        final List<String> texts = new ArrayList<>();
        for(final Component component : container.getComponents()) {
            if(component.isVisible() && component instanceof javax.swing.JButton) {
                texts.add(((javax.swing.JButton)component).getText());
            } else if(component.isVisible() && component instanceof Container) {
                texts.addAll(buttons((Container)component));
            }
        }
        return texts;
    }

    /** Checks the window opened next, and closes it. */
    private static void whenShown(final Class<? extends Window> type, final java.util.function.Consumer<Container> check) {
        SwingUtilities.invokeLater(() -> {
            for(final Window window : Window.getWindows()) {
                if(type.isInstance(window) && window.isShowing() && !(window instanceof AhnungFrame)) {
                    try {
                        check.accept(((javax.swing.RootPaneContainer)window).getContentPane());
                    } finally {
                        window.dispose();
                    }
                    return;
                }
            }
            throw new AssertionError("no window");
        });
    }

    @Test
    public void switchesBetweenLookingAndEditing() throws Exception {
        final DatabaseFiles files = database("Huber", "Paul", "Anna");
        final AhnungFrame[] frames = new AhnungFrame[1];
        onEventThread(() -> {
            frames[0] = new AhnungFrame();
            assertTrue(frames[0].open(frames[0], files, Mode.EDIT));
        });
        final AhnungFrame frame = frames[0];
        final Project project = (Project)field(frame, "project");
        final JList<?> list = find(frame.getContentPane(), JList.class);
        final GraphPanel graph = find(frame.getContentPane(), GraphPanel.class);
        final javax.swing.JEditorPane details = find(graph, javax.swing.JEditorPane.class);
        final List<String> changing = Arrays.asList("＋", "✎", "－", "˄", "˅", "Merge selected…", "Separate…", "Same", "Different");
        try {
            onEventThread(() -> {
                graph.setPossibleMatchesShown(true);
                graph.setSearch(Search.of("anna"));
                graph.revealMatch(1);
                list.setSelectedIndices(new int[]{0, 1});
                assertTrue(buttons(frame.getContentPane()).containsAll(changing));
                assertTrue(details.getText().contains("\"note:"));
                assertTrue(item(frame, "Edit", "Combine into document…").isEnabled());
                item(frame, "File", "Only look at this database").doClick();
            });
            onEventThread(() -> {
                assertTrue(project.isViewing());
                assertEquals("Huber (view only) – Ahnung", frame.getTitle());
                assertEquals("still selected", Arrays.asList("Paul", "Anna"), names(list, true));
                assertEquals("still selected", "[Person: Anna]", graph.getSelectedEntities().toString());
                assertTrue("still shown", graph.isPossibleMatchesShown());
                assertEquals(1, graph.getMatchCount());

                assertEquals(Arrays.asList("New database…", "Open database…", "Look at database…", "Edit this database",
                        "Export report…", "Look and feel", "Settings…", "Exit"), items(frame, "File"));
                assertEquals(Arrays.asList("Find"), items(frame, "Edit"));
                assertEquals(3, items(frame, "Review").size());
                assertTrue(Collections.disjoint(buttons(frame.getContentPane()), changing));
                assertFalse(details.getText().contains("\"note:"));
                assertFalse(list.getDragEnabled());
                press(list, java.awt.event.KeyEvent.VK_DELETE); //would ask

                list.setSelectedIndex(0);
                final List<String> seen = new ArrayList<>();
                whenShown(ModalFrame.class, content -> {
                    seen.add(((ModalFrame)SwingUtilities.getRoot(content)).getTitle());
                    seen.addAll(buttons(content));
                });
                press(list, java.awt.event.KeyEvent.VK_ENTER);
                assertEquals("Evidence: Paul", seen.get(0));
                assertEquals("Close", seen.get(seen.size() - 1));
                assertTrue(seen.toString(), Collections.disjoint(seen, Arrays.asList("✒", "✎", "＋", "－", "＋ Attribute…", "OK", "Cancel")));
                seen.clear();
                whenShown(JDialog.class, content -> seen.addAll(buttons(content)));
                item(frame, "Review", "Manual decisions…").doClick();
                assertEquals(Arrays.asList("?", "Close"), seen);

                try {
                    project.removeEvidence(Collections.singleton(project.getEvidence().get(0).getId()));
                    fail("changed");
                } catch(final SQLException ex) {
                    assertEquals(2, project.getEvidence().size());
                }
                item(frame, "File", "Edit this database").doClick();
            });
            onEventThread(() -> {
                assertFalse(project.isViewing());
                assertEquals("Huber – Ahnung", frame.getTitle());
                assertEquals(Arrays.asList("Paul"), names(list, true));
                assertTrue(buttons(frame.getContentPane()).containsAll(changing));
                assertTrue(details.getText().contains("\"note:"));
                assertTrue(list.getDragEnabled());
                assertEquals(10, items(frame, "File").size());
                assertTrue(item(frame, "File", "Settings…").isEnabled());
                assertEquals(6, items(frame, "Edit").size());
                assertTrue(item(frame, "File", "Add images…").isEnabled());
                project.removeEvidence(Collections.singleton(project.getEvidence().get(0).getId()));
                assertTrue("another one", frame.open(frame, database("Moser"), Mode.VIEW));
                assertEquals("Moser (view only) – Ahnung", frame.getTitle());
                assertTrue(frame.open(frame, files, Mode.EDIT));
                assertEquals(Arrays.asList("Anna"), names(list, false));
                assertTrue(item(frame, "Edit", "Edit schema…").isVisible());
            });
        } finally {
            onEventThread(() -> {
                frame.close();
                frame.dispose();
            });
        }
    }
}
