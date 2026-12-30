// Draws doc/sitemap.png: opens every window, dialog and menu of Ahnung on a copy
// of examples/Huber family, captures them and lays them out. Beside it goes what
// README.md shows: main.png, evidence.png, ink.png and icon.png. Not part of the
// build.
//
// Build Ahnung, then from the project folder (screen unlocked, mouse still):
//   mkdir build\doc
//   javac -encoding UTF-8 -d build\doc -cp "dist\Ahnung.jar;dist\lib\*" doc\*.java
//   java -cp "build\doc;dist\Ahnung.jar;dist\lib\*" Sitemap build\doc doc\sitemap.png
import ahnung.AhnungFrame;
import ahnung.AppIcon;
import ahnung.Help;
import ahnung.LookAndFeels;
import ahnung.ModalFrame;
import ahnung.Project;
import ahnung.db.DatabaseDialog;
import ahnung.db.DatabaseFiles;
import ahnung.evidence.Page;
import ahnung.evidence.*;
import ahnung.graph.Entity;
import ahnung.graph.GraphPanel;
import ahnung.graph.GraphPreview;
import ahnung.graph.InstanceKey;
import ahnung.graph.KnowledgeGraph;
import ahnung.ink.Selection;
import ahnung.ink.ShapeSelector;
import ahnung.matricula.BookPanel;
import ahnung.matricula.MatriculaBook;
import java.awt.*;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.awt.image.RenderedImage;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.*;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.*;

/**
 * Opens every frame, dialog and menu of Ahnung, captures them and lays
 * them out as one sitemap image: sections by where they are reached from.
 */
public class Sitemap {

    static File dir, out, scans;
    static AhnungFrame frame;

    // ---- what was captured

    static final class Shot {
        final String section, id, title, how;
        final File file;
        Shot(String section, String id, String title, String how, File file) {
            this.section = section; this.id = id; this.title = title; this.how = how; this.file = file;
        }
    }

    static final List<Shot> shots = new ArrayList<>();
    static final List<String> failures = new ArrayList<>();
    static String section = "";
    static char sectionLetter = '@';
    static int number = 0;

    static void section(String name) {
        section = name;
        ++sectionLetter;
        number = 0;
        System.out.println("== " + name);
    }

    /** captures the screen there as the next shot of the section */
    static void capture(Rectangle bounds, String title, String how) throws Exception {
        Thread.sleep(700);
        String id = "" + sectionLetter + (++number);
        File file = new File(dir, id + ".png");
        ImageIO.write(new Robot().createScreenCapture(bounds), "png", file);
        shots.add(new Shot(section, id, title, how, file));
        System.out.println("  " + id + " " + title + " " + bounds.width + "x" + bounds.height);
    }

    /** saves the last captured window for README.md, without what's around it */
    static void readme(String name) throws Exception {
        BufferedImage img = ImageIO.read(shots.get(shots.size() - 1).file);
        ImageIO.write(img.getSubimage(9, 1, img.getWidth() - 17, img.getHeight() - 10), "png",
                new File(out.getAbsoluteFile().getParentFile(), name));
    }

    static Rectangle screen(Component c) throws Exception {
        final Rectangle[] r = new Rectangle[1];
        edt(() -> r[0] = new Rectangle(c.getLocationOnScreen(), c.getSize()));
        return r[0];
    }

    static Rectangle union(Component... cs) throws Exception {
        Rectangle r = null;
        for (Component c : cs) r = r == null ? screen(c) : r.union(screen(c));
        r.grow(6, 6);
        return r.intersection(new Rectangle(Toolkit.getDefaultToolkit().getScreenSize()));
    }

    interface Step { void run() throws Exception; }

    /** dialogs that stay open for the next steps */
    static final Set<Window> kept = Collections.newSetFromMap(new IdentityHashMap<>());

    /** runs a step, noting a failure instead of stopping, and closes what it opened */
    static void step(String what, Step step) {
        Set<Window> before = Collections.emptySet();
        try {
            before = showing();
            step.run();
        } catch (Throwable t) {
            failures.add(what + ": " + t);
            System.out.println("  FAILED " + what + ": " + t);
            t.printStackTrace(System.out);
        }
        try {
            edt(() -> MenuSelectionManager.defaultManager().clearSelectedPath());
            closeDialogs(before);
        } catch (Exception ex) {
            System.out.println("  cleanup: " + ex);
        }
    }

    /** closes the kept dialogs too */
    static void release() {
        kept.clear();
        try {
            closeDialogs(Collections.emptySet());
        } catch (Exception ex) {
            System.out.println("  cleanup: " + ex);
        }
    }

    // ---- Swing helpers

    static Object field(Object o, Class<?> type, String name) throws Exception {
        Field f = type.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(o);
    }

    interface ThrowingRunnable { void run() throws Exception; }

    static void edt(ThrowingRunnable r) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try { r.run(); } catch (Exception ex) { throw new RuntimeException(ex); }
        });
    }

    static void later(Object target, Class<?> type, String method, Class<?>[] types, Object... args) throws Exception {
        Method m = type.getDeclaredMethod(method, types);
        m.setAccessible(true);
        SwingUtilities.invokeLater(() -> {
            try { m.invoke(target, args); } catch (Exception ex) { ex.printStackTrace(); }
        });
    }

    static void later(String method, Class<?>[] types, Object... args) throws Exception {
        later(frame, AhnungFrame.class, method, types, args);
    }

    static <T extends Component> List<T> all(Container root, Class<T> type) {
        List<T> found = new ArrayList<>();
        for (Component c : root.getComponents()) {
            if (type.isInstance(c)) found.add(type.cast(c));
            if (c instanceof Container) found.addAll(all((Container) c, type));
        }
        return found;
    }

    /** a dialog, or a frame that behaves like one */
    static boolean isDialog(Window w) {
        return w instanceof JDialog || w instanceof ModalFrame;
    }

    static String title(Window w) {
        return w instanceof Frame ? ((Frame) w).getTitle() : ((Dialog) w).getTitle();
    }

    static JRootPane root(Window w) {
        return ((RootPaneContainer) w).getRootPane();
    }

    static Container content(Window w) {
        return ((RootPaneContainer) w).getContentPane();
    }

    static Set<Window> showing() throws Exception {
        Set<Window> result = Collections.newSetFromMap(new IdentityHashMap<>());
        edt(() -> { for (Window w : Window.getWindows()) if (w.isShowing() && isDialog(w)) result.add(w); });
        return result;
    }

    /** waits for a dialog that wasn't showing before */
    static Window newDialog(Set<Window> before) throws Exception {
        for (int i = 0; i < 80; ++i) {
            final Window[] found = new Window[1];
            edt(() -> {
                for (Window w : Window.getWindows())
                    if (isDialog(w) && w.isShowing() && !before.contains(w)) found[0] = w;
            });
            if (found[0] != null) { Thread.sleep(500); return found[0]; }
            Thread.sleep(100);
        }
        throw new IllegalStateException("no new dialog");
    }

    /** opens a dialog later on the event thread and waits for it */
    static Window open(ThrowingRunnable opener) throws Exception {
        Set<Window> before = showing();
        SwingUtilities.invokeLater(() -> { try { opener.run(); } catch (Exception ex) { ex.printStackTrace(); } });
        return newDialog(before);
    }

    static Window click(Container root, String text) throws Exception {
        return open(button(root, text)::doClick);
    }

    static AbstractButton button(Container root, String text) throws Exception {
        final AbstractButton[] found = new AbstractButton[1];
        edt(() -> { for (AbstractButton b : all(root, AbstractButton.class)) if (text.equals(b.getText()) && b.isShowing()) found[0] = b; });
        if (found[0] == null) throw new IllegalStateException("no button " + text);
        return found[0];
    }

    static boolean hasButton(Container root, String text) throws Exception {
        try { button(root, text); return true; } catch (IllegalStateException none) { return false; }
    }

    /** closes the dialog with Cancel or Close, else disposes it */
    static void close(Window d) throws Exception {
        for (String text : new String[]{"Cancel", "Close"}) {
            if (hasButton(root(d), text)) {
                AbstractButton b = button(root(d), text);
                SwingUtilities.invokeLater(b::doClick);
                waitGone(d);
                return;
            }
        }
        edt(d::dispose);
        waitGone(d);
    }

    /** closes the dialogs opened since, but the kept, the newest first; "discard?" questions are answered with Discard */
    static void closeDialogs(Set<Window> before) throws Exception {
        for (int round = 0; round < 12; ++round) {
            final List<Window> open = new ArrayList<>();
            edt(() -> { for (Window w : Window.getWindows()) if (isDialog(w) && w.isShowing() && !before.contains(w)) open.add(w); });
            Window top = open.isEmpty() ? null : open.get(open.size() - 1);
            if (top == null || (kept.contains(top) && open.stream().allMatch(kept::contains))) return;
            if (kept.contains(top)) { for (Window d : open) if (!kept.contains(d)) top = d; }
            if (hasButton(root(top), "Discard")) {
                AbstractButton discard = button(root(top), "Discard");
                SwingUtilities.invokeLater(discard::doClick);
                Thread.sleep(400);
            } else {
                close(top);
            }
        }
    }

    static void waitGone(Window d) throws Exception {
        for (int i = 0; i < 50; ++i) {
            final boolean[] showing = new boolean[1];
            edt(() -> showing[0] = d.isShowing());
            if (!showing[0]) return;
            Thread.sleep(100);
        }
        throw new IllegalStateException("still showing: " + title(d));
    }

    static JPopupMenu popup() throws Exception {
        for (int i = 0; i < 30; ++i) {
            final JPopupMenu[] found = new JPopupMenu[1];
            edt(() -> {
                for (Window w : Window.getWindows()) {
                    if (w.isShowing() && w instanceof RootPaneContainer)
                        for (JPopupMenu p : all(((RootPaneContainer) w).getLayeredPane(), JPopupMenu.class)) if (p.isShowing()) found[0] = p;
                    if (w.isShowing() && w instanceof JWindow)
                        for (JPopupMenu p : all(((JWindow) w).getContentPane(), JPopupMenu.class)) if (p.isShowing()) found[0] = p;
                }
            });
            if (found[0] != null) { Thread.sleep(300); return found[0]; }
            Thread.sleep(100);
        }
        throw new IllegalStateException("no popup");
    }

    static void choose(JPopupMenu menu, String text) throws Exception {
        final JMenuItem[] item = new JMenuItem[1];
        edt(() -> { for (MenuElement e : menu.getSubElements()) if (e instanceof JMenuItem && ((JMenuItem) e).getText().equals(text)) item[0] = (JMenuItem) e; });
        if (item[0] == null) throw new IllegalStateException("no item " + text);
        SwingUtilities.invokeLater(() -> { MenuSelectionManager.defaultManager().clearSelectedPath(); item[0].doClick(); });
        Thread.sleep(400);
    }

    static void rightClick(JComponent c, int x, int y) throws Exception {
        edt(() -> {
            long now = System.currentTimeMillis();
            c.dispatchEvent(new MouseEvent(c, MouseEvent.MOUSE_PRESSED, now, InputEvent.BUTTON3_DOWN_MASK, x, y, 1, true, MouseEvent.BUTTON3));
            c.dispatchEvent(new MouseEvent(c, MouseEvent.MOUSE_RELEASED, now + 50, 0, x, y, 1, true, MouseEvent.BUTTON3));
        });
    }

    static AbstractButton startButton(Window start, String title) throws Exception {
        for (AbstractButton b : all(content(start), AbstractButton.class)) if (b.getText().contains(title)) return b;
        throw new IllegalStateException("no button " + title);
    }

    /** shows the demo files in a file chooser instead of the user's */
    static void showScans(Window d) throws Exception {
        showFolder(d, scans);
    }

    static void showFolder(Window d, File folder) throws Exception {
        edt(() -> all(content(d), JFileChooser.class).get(0).setCurrentDirectory(folder));
    }

    // ---- demo data

    /** @return an image that isn't in the example yet, named like those */
    static Page scan(String name, String... lines) throws Exception {
        return new Page(Example.register(lines).file(name));
    }

    /** @return the person stated most often, Paul Huber */
    static Entity paul(GraphPanel graph) throws Exception {
        KnowledgeGraph g = (KnowledgeGraph) field(graph, GraphPanel.class, "graph");
        return g.getEntities().stream().filter(e -> e.getType().equals("Person"))
                .max(Comparator.comparingInt(e -> e.getMembers().size())).get();
    }

    /** @return the row of the page or document in the evidence list */
    static int rowOf(Evidence evidence) throws Exception {
        return ((EvidenceRows) field(frame, AhnungFrame.class, "evidenceRows")).indexOf(evidence.getId());
    }

    // ---- the tour

    public static void main(String[] args) {
        try {
            tour(args);
        } catch (Throwable ex) { //else its windows would stay
            ex.printStackTrace();
            System.exit(1);
        }
    }

    static void tour(String[] args) throws Exception {
        Thread watchdog = new Thread(() -> { try { Thread.sleep(400000); } catch (InterruptedException e) { } System.out.println("WATCHDOG"); System.exit(2); });
        watchdog.setDaemon(true);
        watchdog.start();
        dir = new File(args[0], "run-" + System.currentTimeMillis());
        out = new File(args[1]);
        scans = new File(dir, "Scans");
        scans.mkdirs();
        for (int year = 1828; year <= 1834; year += 2)
            Files.write(new File(scans, "Taufe " + year + ".jpg").toPath(),
                    Example.register("Taufen " + year).file("Taufe " + year + ".jpg").getData());
        File databases = new File(dir, "Databases"), database = new File(databases, Example.FOLDER.getName());
        database.mkdirs();
        for (File file : Example.FOLDER.listFiles()) //editing it changes its files
            Files.copy(file.toPath(), new File(database, file.getName()).toPath());

        LookAndFeels.install(LookAndFeels.DEFAULT); //not the user's
        ToolTipManager.sharedInstance().setEnabled(false);
        edt(() -> {
            JFrame backdrop = new JFrame(); //hides the desktop, dialogs are captured with what's around them
            backdrop.setUndecorated(true);
            backdrop.getContentPane().setBackground(new Color(0xd8d8d6));
            backdrop.setBounds(new Rectangle(Toolkit.getDefaultToolkit().getScreenSize()));
            backdrop.setVisible(true);
            frame = new AhnungFrame();
            frame.setSize(1300, 820);
            frame.setLocation(10, 10);
            frame.setVisible(true);
            Method open = AhnungFrame.class.getDeclaredMethod("open", Component.class, DatabaseFiles.class, DatabaseDialog.Mode.class);
            open.setAccessible(true);
            open.invoke(frame, frame, DatabaseFiles.find(database), DatabaseDialog.Mode.EDIT);
        });
        Project project = (Project) field(frame, AhnungFrame.class, "project");
        final Document baptisms = (Document) project.getEvidence().get(0), marriages = (Document) project.getEvidence().get(1);
        final Page baptism = baptisms.getPages().get(1), alone = (Page) project.getEvidence().get(5);
        Thread.sleep(2500);
        GraphPanel graph = (GraphPanel) field(frame, AhnungFrame.class, "pGraph");
        JComponent canvas = (JComponent) field(graph, GraphPanel.class, "canvas");
        JList<?> list = (JList<?>) field(frame, AhnungFrame.class, "lEvidenceList");
        edt(() -> {
            EvidenceRows rows = (EvidenceRows) field(frame, AhnungFrame.class, "evidenceRows");
            rows.setExpanded(baptisms.getId(), true);
            rows.setExpanded(marriages.getId(), true);
        });

        // ---------------------------------------------------------------
        section("Startup");
        step("database", () -> {
            Window d = open(() -> DatabaseDialog.show((parent, files, mode) -> false));
            capture(screen(d), "Start", "At startup, before the main window");
            Window chooser = open(startButton(d, "Open existing")::doClick);
            showFolder(chooser, databases);
            capture(screen(chooser), title(chooser), "Open existing… at startup, or File › Open database…");
            showFolder(chooser, database);
            capture(screen(chooser), title(chooser) + ": its folder", "Opening the folder of the database");
            close(chooser);
            chooser = open(startButton(d, "Create new")::doClick);
            showFolder(chooser, databases);
            JTextField name = all(content(chooser), JTextField.class).get(0);
            edt(() -> name.setText("Moser family"));
            capture(screen(chooser), title(chooser), "Create new… at startup, or File › New database…");
            close(chooser);
            edt(d::dispose);
        });

        // ---------------------------------------------------------------
        section("Main window");
        step("main", () -> {
            edt(() -> {
                Method select = canvas.getClass().getDeclaredMethod("reveal", Entity.class);
                select.setAccessible(true);
                select.invoke(canvas, paul(graph));
                list.setSelectedIndex(rowOf(baptism));
            });
            edt(button(graph, "Fit")::doClick);
            Thread.sleep(800);
            capture(screen(frame), "Main window",
                    "Evidence list with documents and their pages, ＋ ✎ － ˄ ˅ below, graph with Fit · Re-layout · Show… · Merge selected… · Separate… "
                    + "and how many entities have conflicts; details of the selected entity below.");
            readme("main.png");
            List<java.awt.Image> icons = AppIcon.images();
            ImageIO.write((RenderedImage) icons.get(icons.size() - 1), "png",
                    new File(out.getAbsoluteFile().getParentFile(), "icon.png"));
        });
        step("search", () -> {
            JTextField search = (JTextField) field(frame, AhnungFrame.class, "tfSearch");
            edt(() -> {
                search.requestFocusInWindow();
                search.setText("Person Huber");
            });
            Thread.sleep(600);
            later("revealMatch", new Class<?>[]{int.class}, 1);
            Thread.sleep(800);
            capture(screen(frame), "Search",
                    "Ctrl+F: the evidence list shows only what's found, the graph fades the rest; "
                    + "Enter / Shift+Enter: next / previous entity found, Esc: clear");
            edt(() -> search.setText(""));
            Thread.sleep(600);
        });
        JMenuBar bar = frame.getJMenuBar();
        for (int i = 0; i < 4; ++i) { //File, Edit, Review, Help
            final int m = i;
            step("menu " + i, () -> {
                JMenu menu = bar.getMenu(m);
                edt(menu::doClick);
                Thread.sleep(400);
                capture(union(menu, menu.getPopupMenu()), menu.getText() + " menu", "Menu bar");
            });
        }
        step("menu look", () -> {
            JMenu file = (JMenu) field(frame, AhnungFrame.class, "mFile");
            JMenu menu = (JMenu) field(frame, AhnungFrame.class, "mLook");
            edt(() -> MenuSelectionManager.defaultManager().setSelectedPath(new MenuElement[]{
                bar, file, file.getPopupMenu(), menu, menu.getPopupMenu()}));
            Thread.sleep(400);
            capture(union(file, file.getPopupMenu(), menu.getPopupMenu()), menu.getText(),
                    "File › " + menu.getText() + ": changes at once, kept for the next start");
            edt(MenuSelectionManager.defaultManager()::clearSelectedPath);
        });
        step("evidence menu", () -> {
            edt(() -> list.setSelectedIndex(rowOf(marriages.getPages().get(0))));
            Rectangle row = list.getCellBounds(list.getSelectedIndex(), list.getSelectedIndex());
            rightClick(list, 90, row.y + row.height / 2);
            Rectangle r = union(popup());
            r.grow(80, 60);
            capture(r, "Evidence menu", "Right click evidence in the list");
        });
        step("dragging", () -> {
            EvidenceRows rows = (EvidenceRows) field(frame, AhnungFrame.class, "evidenceRows");
            EvidenceCellRenderer renderer = (EvidenceCellRenderer) field(frame, AhnungFrame.class, "evidenceRenderer");
            Method mark = EvidenceCellRenderer.class.getDeclaredMethod("setDropPlace", DropPlace.class);
            mark.setAccessible(true);
            edt(() -> {
                list.setSelectedIndex(rowOf(alone));
                mark.invoke(renderer, rows.getDropPlace(alone, rowOf(baptism), 0.9, false, true));
                list.repaint();
            });
            capture(screen(list.getParent()), "Dragging evidence",
                    "Drag evidence in the list, pages also into and out of documents: a line shows where it gets");
            edt(() -> {
                mark.invoke(renderer, new Object[]{null});
                list.repaint();
            });
        });
        step("filter", () -> {
            JComboBox<?> filter = (JComboBox<?>) field(frame, AhnungFrame.class, "cbEvidenceFilter");
            edt(filter::showPopup);
            JPopupMenu p = popup();
            capture(union(filter, p), "Evidence filter", "Combo box above the evidence list");
            edt(filter::hidePopup);
        });
        step("conflicts", () -> {
            JMenuItem conflicts = (JMenuItem) field(frame, AhnungFrame.class, "miConflicts");
            edt(conflicts::doClick);
            Thread.sleep(600);
            capture(screen(graph), "Conflicts", "Review › " + conflicts.getText() + ": lists entities whose evidence conflicts, at the left of the graph");
        });
        step("possible matches", () -> {
            JMenuItem matches = (JMenuItem) field(frame, AhnungFrame.class, "miMatches");
            edt(matches::doClick);
            JList<?> pairs = (JList<?>) field(graph, GraphPanel.class, "lMatches");
            edt(() -> {
                pairs.setSelectedIndex(0);
                ((NoteArea) field(graph, GraphPanel.class, "matchNoteArea")).set("Same trade, same village");
            });
            Thread.sleep(800);
            capture(screen(graph), "Possible matches", "Review › " + matches.getText()
                    + ": lists what may be the same but wasn't merged, at the right of the graph, to decide on it, with a note");
            edt(() -> ((NoteArea) field(graph, GraphPanel.class, "matchNoteArea")).set(null));
            edt(matches::doClick);
            for (AbstractButton hide : all(graph, AbstractButton.class)) //of the conflicts
                if ("×".equals(hide.getText()) && hide.isShowing()) edt(hide::doClick);
            JMenuItem conflicts = (JMenuItem) field(frame, AhnungFrame.class, "miConflicts");
            if (conflicts.isSelected() || matches.isSelected()) throw new IllegalStateException("still shown");
        });
        step("why merged", () -> {
            JSplitPane found = null; //the graph above the details
            for (JSplitPane s : all(graph, JSplitPane.class)) if (s.getOrientation() == JSplitPane.VERTICAL_SPLIT) found = s;
            final JSplitPane split = found;
            final int before = split.getDividerLocation();
            edt(() -> {
                Method select = canvas.getClass().getDeclaredMethod("reveal", Entity.class);
                select.setAccessible(true);
                select.invoke(canvas, paul(graph));
                split.setDividerLocation(120);
            });
            Thread.sleep(600);
            capture(screen(graph), "Details of a box", "Below the graph: values with their evidence, notes, and why its objects were merged");
            edt(() -> split.setDividerLocation(before));
            Thread.sleep(400);
        });
        step("note", () -> {
            Page last = marriages.getPages().get(1);
            Set<Window> before = showing();
            later(graph, GraphPanel.class, "editNote", new Class<?>[]{InstanceKey.class}, new InstanceKey(last.getId(), 8));
            Window d = newDialog(before);
            capture(screen(d), "Note", "Box menu › Note…, or below the attributes of an object");
            close(d);
        });
        step("double click", () -> {
            later(graph, GraphPanel.class, "openEvidence", new Class<?>[]{Entity.class, Component.class, int.class, int.class},
                    paul(graph), canvas, 320, 220);
            JPopupMenu choice = popup();
            Rectangle r = union(choice);
            r.grow(80, 60);
            capture(r, "Which evidence?", "Double-click an entity of several evidence (of one evidence: opens it directly)");
        });
        step("types", () -> {
            AbstractButton types = button(graph, "Show…");
            edt(types::doClick);
            capture(union(types, popup()), "Show…", "Show… above the graph: which types are shown");
        });
        step("only persons", () -> {
            later(graph, GraphPanel.class, "showOnly", new Class<?>[]{String.class}, "Person");
            Thread.sleep(4000);
            capture(screen(graph), "Only persons", "Right click a box › Only Person, or Show… above the graph");
            later(graph, GraphPanel.class, "hideTypes", new Class<?>[]{Set.class}, Collections.emptySet());
            Thread.sleep(4000);
        });
        step("box menu", () -> {
            later(graph, GraphPanel.class, "showMenu", new Class<?>[]{Entity.class, int.class, int.class}, paul(graph), 320, 220);
            JPopupMenu menu = popup();
            Rectangle r = union(menu);
            r.grow(80, 60);
            capture(r, "Box menu", "Right click a box in the graph");
            Set<Window> before = showing();
            choose(menu, "Colour of Person…");
            Window d = newDialog(before);
            capture(screen(d), title(d), "Box menu › Colour of Person…, or the colour in Edit › Edit schema…: for all boxes of the type");
        });
        step("merge", () -> {
            edt(() -> {
                KnowledgeGraph g = (KnowledgeGraph) field(graph, GraphPanel.class, "graph");
                List<Entity> two = new ArrayList<>();
                for (Entity e : g.getEntities()) if (e.getType().equals("Person") && e.toString().contains("Paul")) two.add(e);
                Method select = canvas.getClass().getDeclaredMethod("reveal", Collection.class);
                select.setAccessible(true);
                select.invoke(canvas, two);
            });
            Thread.sleep(500);
            Window d = click(graph, "Merge selected…");
            capture(screen(d), title(d), "Select entities of one type with Ctrl+click, Merge selected… above the graph or in the menu Edit");
        });
        step("separate", () -> {
            edt(() -> {
                Method select = canvas.getClass().getDeclaredMethod("reveal", Entity.class);
                select.setAccessible(true);
                select.invoke(canvas, paul(graph));
            });
            Thread.sleep(500);
            System.out.println("  separate enabled: " + button(graph, "Separate…").isEnabled());
            Window d = click(graph, "Separate…");
            capture(screen(d), title(d), "Select an entity, Separate… above the graph or in the menu Edit");
        });
        step("remove", () -> {
            edt(() -> list.setSelectedIndex(rowOf(alone)));
            AbstractButton remove = button(frame.getContentPane(), "－");
            Window d = open(remove::doClick);
            capture(screen(d), title(d), "－ below the evidence list, or Delete: Enter removes nothing");
            close(d);
        });
        step("help", () -> {
            Window d = open(() -> Help.show(frame, Help.Topic.CONTENTS));
            capture(screen(d), "Help", "Help › Help, F1, or ? in windows (opens at their topic)");
            edt(d::dispose);
        });
        step("about", () -> {
            JMenuItem item = (JMenuItem) field(frame, AhnungFrame.class, "miAbout");
            Window d = open(item::doClick);
            capture(screen(d), title(d), "Help › About: version, author and the page on GitHub");
            close(d);
        });

        // ---------------------------------------------------------------
        section("File menu");
        step("matricula", () -> {
            JMenuItem item = (JMenuItem) field(frame, AhnungFrame.class, "miMatricula");
            Window d = open(item::doClick);
            capture(screen(d), title(d), "File › Add from Matricula Online…: downloads the scan the page shows");
            close(d);
            Method of = MatriculaBook.class.getDeclaredMethod("of", String.class);
            of.setAccessible(true);
            MatriculaBook book = (MatriculaBook) of.invoke(null,
                    "<ol class=\"breadcrumb\"><li>Leibnitz</li><li>St. Andrä</li><li>Sterbebuch | 8430</li></ol>");
            Window ask = open(() -> BookPanel.ask(frame, book, Collections.<Document>emptyList(), null));
            capture(screen(ask), title(ask), "When it's downloaded, if there is no document of its book yet or it isn't certain which; "
                    + "then its page opens to describe it");
            close(ask);
        });
        step("report", () -> {
            JMenuItem item = (JMenuItem) field(frame, AhnungFrame.class, "miReport");
            Window d = open(item::doClick);
            showFolder(d, databases);
            JFileChooser chooser = all(content(d), JFileChooser.class).get(0);
            edt(() -> chooser.setSelectedFile(new File(databases, "Huber family report")));
            capture(screen(d), title(d), "File › Export report…: writes everything to a new folder");
            edt(() -> all(content(d), JTextField.class).get(0).setText("Huber family report"));
            SwingUtilities.invokeLater(chooser::approveSelection);
            waitGone(d);
            Window done = null;
            for (int i = 0; i < 100 && done == null; ++i) { //the progress goes by itself
                Thread.sleep(100);
                for (Window w : showing()) if (isDialog(w) && hasButton(root(w), "Open report")) done = w;
            }
            if (done == null) throw new IllegalStateException("no report");
            Window told = done;
            edt(() -> { //not the folder of whoever runs this
                for (JLabel l : all(content(told), JLabel.class))
                    if (l.getText() != null && l.getText().endsWith("Huber family report")) l.setText("D:\\Genealogy\\Huber family report");
                told.pack();
            });
            capture(screen(done), title(done) + ": done", "When it's written");
            close(done);
            if (!new File(databases, "Huber family report/report.html").isFile()) throw new IllegalStateException("no page");
        });

        // ---------------------------------------------------------------
        section("＋ Add evidence");
        step("file chooser", () -> {
            AbstractButton add = button(frame.getContentPane(), "＋");
            Window d = open(add::doClick);
            showScans(d);
            capture(screen(d), "Choose images", "File › Add images…, or ＋ below the evidence list (system file chooser; 📂 of new evidence opens it too)");
        });
        step("several images", () -> {
            edt(() -> list.setSelectedIndex(rowOf(baptisms)));
            List<Page> two = Arrays.asList(scan("Taufe 1828.jpg", "Taufen 1828"),
                    scan("Taufe 1830.jpg", "Taufen 1830"));
            Set<Window> before = showing();
            later("addPages", new Class<?>[]{List.class}, two);
            Window ask = newDialog(before);
            capture(screen(ask), title(ask), "Several images chosen, or a document selected: how to add them");
            before = showing();
            SwingUtilities.invokeLater(button(root(ask), "New document")::doClick);
            waitGone(ask);
            Window d = newDialog(before);
            capture(screen(d), "New document", "New document chosen, or Edit › Combine into document… with pages of the list: enter what it is");
        });
        final Window[] adding = new Window[1];
        step("new evidence", () -> {
            Set<Window> before = showing();
            later("addEvidence", new Class<?>[]{List.class}, Collections.singletonList(
                    scan("Taufe 1828.jpg", "Seite 37", "Franz", "Sohn des Josef Huber, Weber,", "und der Anna geb. Steiner",
                            "geb. 5. April 1828")));
            Window big = newDialog(before);
            adding[0] = big;
            kept.add(big);
            capture(screen(big), "New evidence", "Chosen images one after another; enter first at the left what it is");
            @SuppressWarnings("unchecked")
            TypePanel<Page> nt = all(content(big), TypePanel.class).get(0);
            Page shown = (Page) field(nt, TypePanel.class, "initial");
            Map<String, String> values = new LinkedHashMap<>(Collections.singletonMap("page", "37"));
            values.putAll(shown.getValues()); //the file's name
            edt(() -> nt.set(shown.withType("BookPage", values)));
            Thread.sleep(500);
            capture(screen(nt), "What it is", "Type BookPage chosen: its attributes appear");
        });
        if (adding[0] != null) {
            Window big = adding[0];
            PagePanel ep = all(content(big), PagePanel.class).get(0);
            SnippetPanel sp = (SnippetPanel) field(ep, PagePanel.class, "pSnippet");
            step("type menu", () -> {
                AbstractButton add = button(sp, "＋");
                SwingUtilities.invokeLater(add::doClick);
                JPopupMenu types = popup();
                capture(union(big, types), "Object types", "＋ beside the objects of the evidence");
                Set<Window> before = showing();
                choose(types, "Other type…");
                Window d = newDialog(before);
                capture(screen(d), title(d) + ": other type", "Object types › Other type…");
                close(d);
            });
            step("object", () -> {
                AbstractButton add = button(sp, "＋");
                SwingUtilities.invokeLater(add::doClick);
                choose(popup(), "Person");
                Thread.sleep(500);
                edt(() -> {
                    JPanel pForm = (JPanel) field(sp, SnippetPanel.class, "pForm");
                    all(pForm, JTextField.class).get(0).setText("Franz");
                });
                Thread.sleep(500);
                capture(screen(big), "New evidence: objects", "Type, attributes and note, the image, the objects, their form and a preview of what they say");
            });
            step("add attribute", () -> {
                Window d = click(sp, "＋ Attribute…");
                capture(screen(d), title(d), "＋ Attribute… below an object's form");
                close(d);
            });
            step("change type", () -> {
                JPanel pForm = (JPanel) field(sp, SnippetPanel.class, "pForm");
                AbstractButton pen = null;
                for (AbstractButton b : all(pForm, AbstractButton.class)) if ("✎".equals(b.getText()) && b.isShowing()) { pen = b; break; }
                SwingUtilities.invokeLater(pen::doClick);
                capture(union(big, popup()), "Change type", "✎ beside an object's type");
            });
            step("reference", () -> {
                JPanel pForm = (JPanel) field(sp, SnippetPanel.class, "pForm");
                JComboBox<?> combo = null;
                for (JComboBox<?> c : all(pForm, JComboBox.class)) if (combo == null || c.getItemCount() > combo.getItemCount()) combo = c;
                final JComboBox<?> cb = combo;
                edt(() -> cb.scrollRectToVisible(new Rectangle(cb.getSize())));
                Thread.sleep(300);
                edt(cb::showPopup);
                JPopupMenu p = popup();
                Rectangle r = union(cb, p);
                r.grow(120, 40);
                capture(r, "Reference", "Combo of a → attribute: objects of the type; ＋ beside it adds a new one, → goes to it");
                edt(cb::hidePopup);
            });
            step("preview menu", () -> {
                GraphPreview preview = all(content(big), GraphPreview.class).get(0);
                JComponent pc = (JComponent) field(preview, GraphPreview.class, "canvas");
                rightClick(pc, 30, 30);
                JPopupMenu p = popup();
                Rectangle r = union(p);
                r.grow(120, 60);
                capture(r, "Preview menu", "Right click into the preview of the evidence window");
            });
            step("maximise", () -> {
                edt(() -> ((ModalFrame) big).setMaximised(true));
                Thread.sleep(700);
                //its borders are outside
                capture(screen(big).intersection(GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds()),
                        "Maximised", "The window's maximise button, or F11");
                edt(() -> ((ModalFrame) big).setMaximised(false));
                Thread.sleep(500);
            });
            step("discard", () -> {
                Window d = click(root(big), "Cancel");
                capture(screen(d), title(d), "Cancel in an evidence window with changes");
            });
        }
        release();

        // ---------------------------------------------------------------
        section("✎ Edit evidence");
        final Window[] editing = new Window[1];
        step("edit", () -> {
            Window d = open(() -> {
                Method m = AhnungFrame.class.getDeclaredMethod("editPage", Page.class, int.class);
                m.setAccessible(true);
                m.invoke(frame, baptism, -1);
            });
            editing[0] = d;
            kept.add(d);
            edt(() -> d.setSize(1300, 860));
            Thread.sleep(500);
            JPanel form = (JPanel) field(all(content(d), SnippetPanel.class).get(0), SnippetPanel.class, "pForm");
            edt(all(form, JTextField.class).get(0)::requestFocusInWindow); //its ink gets red
            capture(screen(d), "Edit evidence", "✎ below the evidence list, or double-click evidence; "
                    + "the ink of the field with the focus is red, that of the other values blue");
            readme("evidence.png");
        });
        if (editing[0] != null) {
            Window edit = editing[0];
            PagePanel ep = all(content(edit), PagePanel.class).get(0);
            step("correct", () -> {
                AbstractButton info = (AbstractButton) field(ep, PagePanel.class.getSuperclass(), "btCorrect");
                Window d = open(info::doClick);
                capture(screen(d), "Correct type and attributes", "✎ above them in the window: they are locked");
                JTextField number = all(content(d), JTextField.class).get(0);
                edt(() -> number.setText("12a"));
                Window confirm = click(root(d), "OK");
                capture(screen(confirm), "Confirm correction", "OK with changes: what they are");
            });
            step("save", () -> {
                AbstractButton save = (AbstractButton) field(field(ep, PagePanel.class.getSuperclass(), "pInfo"), TypePanel.class, "btSave");
                Window d = open(save::doClick);
                showScans(d);
                capture(screen(d), "Save image", "💾 above the type (system file chooser)");
                close(d);
            });
            step("hidden", () -> {
                edt(button(ep, "«")::doClick);
                Thread.sleep(500);
                capture(screen(edit), "Edit evidence: more room for the image", "« above type and attributes hides them, » shows them again");
                edt(button(ep, "»")::doClick);
            });

            step("document", () -> {
                Set<Window> before = showing();
                later("editDocument", new Class<?>[]{Document.class}, baptisms);
                Window d = newDialog(before);
                edt(() -> d.setSize(1300, 860));
                capture(screen(d), "Edit document", "✎ below the evidence list with a document selected, or double-click it: "
                        + "what it is, and its pages");
            });

            // -----------------------------------------------------------
            section("✒ Ink editor");
            step("ink", () -> {
                SnippetPanel sp = all(ep, SnippetPanel.class).get(0);
                AbstractButton ink = (AbstractButton) ((Map<?, ?>) field(sp, SnippetPanel.class, "inkButtons")).get("forename");
                Window editor = open(ink::doClick);
                Selection selection = (Selection) field(editor, editor.getClass(), "selection");
                Rectangle word = baptism.getSnippet().getInstances().get(0).getInk().get("forename").getBounds();
                word.grow(4, 5);
                edt(() -> selection.select(ShapeSelector.mask(word, false,
                        selection.getArea().getWidth(), selection.getArea().getHeight()), Selection.Mode.REPLACE));
                Window detect = click(root(editor), "Detect ink");
                edt(() -> {
                    detect.setSize(1240, 600);
                    detect.setLocationRelativeTo(editor);
                    all(content(detect), JComboBox.class).get(0).setSelectedIndex(1); //two cutoffs keep the hairlines
                });
                Thread.sleep(500);
                edt(button(root(detect), "Fit")::doClick);
                capture(screen(detect), "Detect ink", "Select the writing in the ink editor, then Detect ink");
                readme("ink.png");
                SwingUtilities.invokeLater(button(root(detect), "OK")::doClick);
                waitGone(detect);
                capture(screen(editor), "Ink editor", "✒ beside a value in an evidence window: its ink is red");
                Window verify = click(root(editor), "Verify");
                capture(screen(verify), title(verify), "Verify in the ink editor");
                close(verify);
                edt(button(root(editor), "Undo")::doClick); //nothing to discard then
                close(editor);
            });
        }
        release();

        // ---------------------------------------------------------------
        section("Edit › Edit schema");
        final Window[] schema = new Window[1];
        step("schema", () -> {
            JMenuItem item = (JMenuItem) field(frame, AhnungFrame.class, "miSchema");
            Window d = open(item::doClick);
            schema[0] = d;
            kept.add(d);
            JList<?> types = all(content(d), JList.class).get(0);
            edt(() -> types.setSelectedIndex(0)); //Person
            Thread.sleep(300);
            capture(screen(d), "Edit schema: object types", "Edit › Edit schema…; what many share, e.g. a religion, doesn't identify");
        });
        if (schema[0] != null) {
            Window d = schema[0];
            JTabbedPane tabs = all(content(d), JTabbedPane.class).get(0);
            step("new type", () -> {
                Window ask = click(tabs.getSelectedComponent() instanceof Container ? (Container) tabs.getSelectedComponent() : d, "＋");
                capture(screen(ask), title(ask), "＋ below the types");
                close(ask);
            });
            step("colour presets", () -> {
                AbstractButton presets = button(root(d), "Colour presets");
                edt(presets::doClick);
                capture(union(d, popup()), "Colour presets", "Colour presets below the types: colours all of them at once");
                edt(MenuSelectionManager.defaultManager()::clearSelectedPath);
            });
            step("from usage", () -> {
                Window ask = click(root(d), "Add what objects use");
                capture(screen(ask), title(ask), "Add what objects use: the types and attributes evidence uses that the schema lacks");
                close(ask);
            });
            step("evidence types", () -> {
                edt(() -> tabs.setSelectedIndex(1));
                Thread.sleep(500);
                capture(screen(d), "Edit schema: evidence types", "Tab Evidence types");
            });
        }
        release();

        // ---------------------------------------------------------------
        section("Review › Manual decisions");
        step("decisions", () -> {
            JMenuItem item = (JMenuItem) field(frame, AhnungFrame.class, "miDecisions");
            Window d = open(item::doClick);
            capture(screen(d), title(d), "Review › Manual decisions…: merges and separations with their notes, to change them or take them back");
        });

        // ---------------------------------------------------------------
        section("Only looking at a database");
        step("viewing", () -> {
            edt(((JMenuItem) field(frame, AhnungFrame.class, "miMode"))::doClick);
            if (!project.isViewing()) throw new IllegalStateException("still editing");
            edt(() -> list.setSelectedIndex(rowOf(baptism)));
            Thread.sleep(1500);
            capture(screen(frame), "Main window: view only", "Look at existing… at startup, File › Look at database… "
                    + "or File › Only look at this database: all that changes something is gone");
            JMenu file = bar.getMenu(0);
            edt(file::doClick);
            Thread.sleep(400);
            capture(union(file, file.getPopupMenu()), file.getText() + " menu: view only", "Edit this database goes back to editing");
        });
        step("viewing evidence", () -> {
            Window d = open(() -> {
                Method m = AhnungFrame.class.getDeclaredMethod("editPage", Page.class, int.class);
                m.setAccessible(true);
                m.invoke(frame, project.getPage(baptism.getId()), -1);
            });
            edt(() -> d.setSize(1300, 860));
            capture(screen(d), title(d), "Double-click evidence: only what it has, and Close instead of OK and Cancel");
        });

        edt(project::close);
        System.out.println("failures: " + failures.size());
        for (String f : failures) System.out.println("  " + f);
        compose();
        System.exit(0);
    }

    // ---- the sitemap image

    static final int WIDTH = 3400, MARGIN = 40, GAP = 34, MAX_H = 520, MAX_W = 1000;
    static final Color[] SECTION_COLORS = {
        new Color(0x3b6ea8), new Color(0x6b7f2a), new Color(0x2a7f6f), new Color(0x8a5a2b),
        new Color(0x6a4c93), new Color(0x9b3d5a), new Color(0x4a5560)
    };

    static void compose() throws Exception {
        Font titleFont = new Font(Font.SANS_SERIF, Font.BOLD, 40);
        Font sectionFont = new Font(Font.SANS_SERIF, Font.BOLD, 28);
        Font captionFont = new Font(Font.SANS_SERIF, Font.BOLD, 18);
        Font howFont = new Font(Font.SANS_SERIF, Font.PLAIN, 16);
        BufferedImage scratch = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
        Graphics2D sg = scratch.createGraphics();
        FontMetrics cm = sg.getFontMetrics(captionFont), hm = sg.getFontMetrics(howFont);

        // layout: sections of tiles in rows
        final class Tile { Shot shot; BufferedImage img; int x, y, w, h; List<String> how; }
        List<Object[]> sections = new ArrayList<>(); //name, y, tiles
        List<Tile> tiles = new ArrayList<>();
        int y = MARGIN + 110;
        String current = null;
        int x = MARGIN, rowHeight = 0;
        for (Shot shot : shots) {
            if (!shot.section.equals(current)) {
                if (current != null) y += rowHeight + GAP;
                current = shot.section;
                sections.add(new Object[]{current, y});
                y += 56;
                x = MARGIN;
                rowHeight = 0;
            }
            Tile t = new Tile();
            t.shot = shot;
            t.img = ImageIO.read(shot.file);
            double s = Math.min(1, Math.min((double) MAX_H / t.img.getHeight(), (double) MAX_W / t.img.getWidth()));
            t.w = (int) Math.round(t.img.getWidth() * s);
            t.h = (int) Math.round(t.img.getHeight() * s);
            t.how = wrap(shot.how, hm, Math.max(t.w, 300));
            int tileW = Math.max(t.w, 300);
            int tileH = t.h + 12 + cm.getHeight() + t.how.size() * hm.getHeight();
            if (x + tileW > WIDTH - MARGIN && x > MARGIN) {
                y += rowHeight + GAP;
                x = MARGIN;
                rowHeight = 0;
            }
            t.x = x;
            t.y = y;
            x += tileW + GAP;
            rowHeight = Math.max(rowHeight, tileH);
            tiles.add(t);
        }
        int height = y + rowHeight + MARGIN;

        BufferedImage img = new BufferedImage(WIDTH, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setColor(new Color(0xf4f4f2));
        g.fillRect(0, 0, WIDTH, height);
        g.setColor(new Color(0x222222));
        g.setFont(titleFont);
        g.drawString("Ahnung — every window and menu", MARGIN, MARGIN + 40);
        g.setFont(howFont.deriveFont(20f));
        g.setColor(new Color(0x555555));
        g.drawString("Grouped by where they are reached from; under each: how to get there. "
                + "Error messages and the warnings of schema changes are left out. Ids (A1, B2, …) to refer to them.", MARGIN, MARGIN + 80);

        Map<String, Color> colors = new HashMap<>();
        for (int i = 0; i < sections.size(); ++i) {
            String name = (String) sections.get(i)[0];
            int sy = (Integer) sections.get(i)[1];
            Color color = SECTION_COLORS[i % SECTION_COLORS.length];
            colors.put(name, color);
            g.setColor(color);
            g.fillRoundRect(MARGIN - 14, sy, WIDTH - 2 * MARGIN + 28, 44, 12, 12);
            g.setColor(Color.WHITE);
            g.setFont(sectionFont);
            g.drawString(name, MARGIN, sy + 32);
        }
        for (Tile t : tiles) {
            Color color = colors.get(t.shot.section);
            g.setColor(new Color(0, 0, 0, 40));
            g.fillRect(t.x + 4, t.y + 4, t.w, t.h);
            g.drawImage(t.img, t.x, t.y, t.w, t.h, null);
            g.setColor(new Color(0x999999));
            g.drawRect(t.x, t.y, t.w - 1, t.h - 1);
            // id badge
            g.setFont(captionFont);
            int bw = g.getFontMetrics().stringWidth(t.shot.id) + 14;
            g.setColor(color);
            g.fillRoundRect(t.x - 8, t.y - 10, bw, 26, 10, 10);
            g.setColor(Color.WHITE);
            g.drawString(t.shot.id, t.x - 1, t.y + 9);
            int ty = t.y + t.h + 10 + cm.getAscent();
            g.setColor(new Color(0x222222));
            g.drawString(t.shot.title, t.x, ty);
            g.setFont(howFont);
            g.setColor(new Color(0x555555));
            ty += cm.getDescent();
            for (String line : t.how) {
                ty += hm.getHeight();
                g.drawString(line, t.x, ty - hm.getDescent());
            }
        }
        g.dispose();
        out.getParentFile().mkdirs();
        ImageIO.write(img, "png", out);
        System.out.println("sitemap " + WIDTH + "x" + height + " with " + tiles.size() + " shots: " + out);
    }

    static List<String> wrap(String text, FontMetrics fm, int width) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            if (line.length() > 0 && fm.stringWidth(line + " " + word) > width) {
                lines.add(line.toString());
                line.setLength(0);
            }
            if (line.length() > 0) line.append(' ');
            line.append(word);
        }
        if (line.length() > 0) lines.add(line.toString());
        return lines;
    }
}
