package ahnung.ink;

import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import javax.swing.DefaultBoundedRangeModel;
import javax.swing.JComponent;
import javax.swing.undo.UndoManager;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;



/** The tools of the ink editor as they are used: with the mouse, at 100%. */
public class SelectionTest {

    private static final int SHIFT = InputEvent.SHIFT_DOWN_MASK;
    private static final int ALT = InputEvent.ALT_DOWN_MASK;

    private final UndoManager history = new UndoManager();
    private final List<String> messages = new ArrayList<>();
    private LayeredImagePanel viewer;
    private Selection selection;
    private Bitmap ink;
    private BitmapRecorder recorder;
    private Layer inkLayer;

    /** White paper with a dark stroke, a fainter one attached to it, and a faint one on its own. */
    @Before
    public void showImage() {
        final BufferedImage image = new BufferedImage(200, 100, BufferedImage.TYPE_INT_RGB);
        for(int x=0; x<200; x++) {
            for(int y=0; y<100; y++) {
                final boolean row = y>=50 && y<53;
                image.setRGB(x, y, (row && x>=20 && x<40 ? 100 : row && x>=40 && x<60 ? 120
                        : row && x>=80 && x<90 ? 120 : 240) * 0x010101);
            }
        }
        viewer = new LayeredImagePanel(image);
        viewer.getView().setSize(200, 100);
        assertEquals(1, viewer.getZoom(), 0);
        selection = new Selection(viewer, history::addEdit, () -> { });
        ink = new Bitmap(200, 100);
        inkLayer = new Layer("Ink", null);
        recorder = new BitmapRecorder(ink, () -> { }, history::addEdit);
    }

    private void mouse(final int id, final int modifiers, final int x, final int y) {
        final boolean moving = id == MouseEvent.MOUSE_DRAGGED;
        viewer.getView().dispatchEvent(new MouseEvent(viewer.getView(), id, 0,
                modifiers | (id == MouseEvent.MOUSE_RELEASED ? 0 : InputEvent.BUTTON1_DOWN_MASK), x, y, 1, false,
                moving ? MouseEvent.NOBUTTON : MouseEvent.BUTTON1));
    }

    private void key(final int code, final int modifiers, final boolean down) {
        final JComponent view = viewer.getView();
        for(final KeyListener listener : view.getKeyListeners()) {
            final KeyEvent e = new KeyEvent(view, down ? KeyEvent.KEY_PRESSED : KeyEvent.KEY_RELEASED, 0, modifiers,
                    code, KeyEvent.CHAR_UNDEFINED);
            if(down) {
                listener.keyPressed(e);
            } else {
                listener.keyReleased(e);
            }
        }
    }

    private void drag(final int modifiers, final int x0, final int y0, final int x1, final int y1) {
        mouse(MouseEvent.MOUSE_PRESSED, modifiers, x0, y0);
        mouse(MouseEvent.MOUSE_DRAGGED, modifiers, x1, y1);
        mouse(MouseEvent.MOUSE_RELEASED, modifiers, x1, y1);
    }

    private SelectionTool shape(final boolean oval) {
        final SelectionTool tool = new ShapeSelector(viewer, selection, oval);
        tool.setActive(true);
        return tool;
    }

    private boolean selected(final int x, final int y) {
        return selection.getLimit().get(x, y);
    }

    private Rectangle bounds() {
        return selection.isEmpty() ? null : selection.getLimit().bounds();
    }



    @Test
    public void draggingReplacesTheSelection() {
        shape(false);
        drag(0, 10, 20, 29, 24);
        assertEquals(new Rectangle(10, 20, 20, 5), bounds());
        assertEquals(100, selection.count());
        drag(0, 60, 60, 51, 41); //towards the top left
        assertEquals(new Rectangle(51, 41, 10, 20), bounds());
        drag(0, 190, 90, 230, 130); //out of the image
        assertEquals(new Rectangle(190, 90, 10, 10), bounds());
        drag(0, 5, 5, 6, 6); //a click
        assertTrue(selection.isEmpty());
    }

    @Test
    public void shiftAddsAndAltSubtracts() {
        shape(false);
        drag(0, 10, 10, 19, 19);
        drag(SHIFT, 30, 10, 49, 19);
        assertEquals(300, selection.count());
        assertEquals("not a square", new Rectangle(10, 10, 40, 10), bounds());
        drag(ALT, 15, 10, 34, 19);
        assertEquals(200, selection.count());
        assertFalse(selected(15, 10));
        assertTrue(selected(35, 10));
        drag(SHIFT | ALT, 0, 0, 12, 12);
        assertEquals(new Rectangle(10, 10, 3, 3), bounds());
        drag(SHIFT, 5, 5, 6, 6); //a click doesn't deselect then
        assertFalse(selection.isEmpty());
        for(int i=0; i<4; i++) {
            history.undo();
        }
        assertTrue(selection.isEmpty());
        assertNull(selection.getLimit());
        history.redo();
        assertEquals(100, selection.count());
    }

    @Test
    public void shiftKeepsTheSidesEqual() {
        shape(false);
        drag(SHIFT, 10, 10, 29, 14); //nothing to add to
        assertEquals(new Rectangle(10, 10, 20, 20), bounds());

        //something selected: held from the start it adds, pressed again it's a square too
        mouse(MouseEvent.MOUSE_PRESSED, SHIFT, 100, 60);
        mouse(MouseEvent.MOUSE_DRAGGED, SHIFT, 109, 50);
        key(KeyEvent.VK_SHIFT, 0, false);
        key(KeyEvent.VK_SHIFT, SHIFT, true);
        mouse(MouseEvent.MOUSE_RELEASED, SHIFT, 109, 50);
        assertEquals(400 + 11 * 11, selection.count());
        assertTrue(selected(110, 50));

        //without moving the mouse
        mouse(MouseEvent.MOUSE_PRESSED, 0, 50, 50);
        mouse(MouseEvent.MOUSE_DRAGGED, 0, 41, 46);
        key(KeyEvent.VK_SHIFT, SHIFT, true);
        mouse(MouseEvent.MOUSE_RELEASED, SHIFT, 41, 46);
        assertEquals("replaced", new Rectangle(41, 41, 10, 10), bounds());
    }

    @Test
    public void ovalsOfAnyRatio() {
        shape(true);
        drag(0, 10, 10, 49, 29);
        assertEquals(new Rectangle(10, 10, 40, 20), bounds());
        assertEquals(Math.PI * 20 * 10, selection.count(), 10);
        assertFalse(selected(10, 10));
        assertTrue(selected(29, 10));
        for(int x=10; x<50; x++) { //symmetric
            for(int y=10; y<30; y++) {
                assertEquals(selected(x, y), selected(59 - x, 39 - y));
            }
        }
        drag(SHIFT | ALT, 0, 0, 0, 0); //a click
        selection.deselect();
        drag(SHIFT, 10, 10, 49, 29);
        assertEquals("a circle", new Rectangle(10, 10, 40, 40), bounds());
        assertEquals(1, ShapeSelector.mask(new Rectangle(3, 4, 1, 1), true, 10, 10).count());
        assertEquals("partly outside", 25, ShapeSelector.mask(new Rectangle(-5, -5, 10, 10), true, 50, 50).count(), 6);
    }

    @Test
    public void escapeCancelsADrag() {
        final SelectionTool tool = shape(false);
        drag(0, 10, 10, 19, 19);
        mouse(MouseEvent.MOUSE_PRESSED, 0, 50, 50);
        mouse(MouseEvent.MOUSE_DRAGGED, 0, 80, 80);
        assertTrue(tool.isDragging());
        key(KeyEvent.VK_ESCAPE, 0, true);
        assertFalse(tool.isDragging());
        mouse(MouseEvent.MOUSE_RELEASED, 0, 80, 80);
        assertEquals("as before", new Rectangle(10, 10, 10, 10), bounds());
        tool.setActive(false);
        drag(0, 50, 50, 80, 80);
        assertEquals("pans", new Rectangle(10, 10, 10, 10), bounds());
    }

    @Test
    public void wandSelectsConnectedPixelsWithinTheTolerance() {
        final DefaultBoundedRangeModel tolerance = new DefaultBoundedRangeModel(10, 0, 0, 255);
        final byte[] values = Thresholder.values(viewer.getImage(), Channel.LUMINANCE);
        final SelectionTool wand = new WandTool(viewer, selection, () -> values, tolerance, messages::add);
        wand.setActive(true);
        drag(0, 50, 51, 50, 51);
        assertEquals("the fainter part", new Rectangle(40, 50, 20, 3), bounds());
        tolerance.setValue(20);
        drag(0, 50, 51, 50, 51);
        assertEquals("both, not the other stroke", new Rectangle(20, 50, 40, 3), bounds());
        drag(SHIFT, 85, 51, 85, 51);
        assertEquals(150, selection.count());
        drag(0, 50, 51, 30, 51); //dragging lowers it
        assertEquals(10, tolerance.getValue());
        assertEquals(60, selection.count());
        drag(0, 5, 5, 5, 5); //paper
        assertEquals(200 * 100 - 150, selection.count());
        assertTrue(messages.toString(), messages.get(0).contains("Tolerance 10: 60 px"));
    }

    @Test
    public void allNothingAndTheInverse() {
        assertEquals("everything if nothing is selected", 200 * 100, selection.getArea().count());
        selection.selectAll();
        assertEquals(200 * 100, selection.count());
        selection.invert();
        assertTrue(selection.isEmpty());
        selection.select(ShapeSelector.mask(new Rectangle(0, 0, 200, 40), false, 200, 100), Selection.Mode.REPLACE);
        selection.invert();
        assertEquals(new Rectangle(0, 40, 200, 60), bounds());
        assertEquals(bounds(), selection.getArea().bounds());
        selection.deselect();
        assertTrue(selection.isEmpty());
    }

    @Test
    public void penAndEraserKeepToTheSelection() {
        final BrushTool brush = new BrushTool(viewer, recorder, inkLayer, selection, messages::add);
        brush.setDiameter(20);
        brush.setMode(BrushTool.Mode.PEN);
        drag(0, 20, 50, 180, 50);
        final long everywhere = ink.count();
        assertTrue(ink.get(20, 50) && ink.get(180, 50));
        history.undo();
        assertEquals(0, ink.count());

        selection.select(ShapeSelector.mask(new Rectangle(53, 45, 50, 5), false, 200, 100), Selection.Mode.REPLACE);
        drag(0, 20, 50, 180, 50);
        assertEquals(new Rectangle(53, 45, 50, 5), ink.bounds());
        assertEquals(250, ink.count());
        assertTrue(messages.isEmpty());
        drag(0, 20, 80, 180, 80);
        assertEquals("beside it", 250, ink.count());
        assertEquals(1, messages.size());

        selection.deselect();
        drag(0, 20, 50, 180, 50);
        assertEquals(everywhere, ink.count());
        selection.select(ShapeSelector.mask(new Rectangle(53, 45, 50, 5), false, 200, 100), Selection.Mode.REPLACE);
        brush.setMode(BrushTool.Mode.ERASER);
        drag(0, 20, 50, 180, 50);
        assertEquals(everywhere - 250, ink.count());
        assertTrue(ink.get(52, 45) && !ink.get(53, 45) && !ink.get(102, 49) && ink.get(103, 49));
    }

    @Test
    public void outlineIsAtTheEdgeAtAnyZoom() {
        selection.select(ShapeSelector.mask(new Rectangle(40, 20, 60, 40), false, 200, 100), Selection.Mode.REPLACE);
        final Layer outline = viewer.getLayers().get(1);
        for(final double zoom : new double[] {0.5, 1, 3}) {
            final int width = (int)(200 * zoom);
            final int height = (int)(100 * zoom);
            final BufferedImage screen = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            final java.awt.Graphics2D g = screen.createGraphics();
            g.scale(zoom, zoom);
            //only a part is painted, e.g. scrolled: no edge where it ends
            outline.paint(g, new Rectangle(0, 0, 80, 100), zoom);
            g.dispose();
            int drawn = 0;
            for(int x=0; x<width; x++) {
                for(int y=0; y<height; y++) {
                    drawn += screen.getRGB(x, y) != 0 ? 1 : 0;
                }
            }
            //left, top and bottom
            assertEquals("at " + zoom, (int)(40 * zoom) + 2 * (int)(40 * zoom) - 2, drawn);
            assertNotEquals(0, screen.getRGB((int)(40 * zoom), (int)(40 * zoom)));
            assertEquals(0, screen.getRGB((int)(40 * zoom) - 1, (int)(40 * zoom)));
        }
    }

    @Test
    public void toolsReadTheKeysHeld() {
        final MouseEvent e = new MouseEvent(viewer, MouseEvent.MOUSE_PRESSED, 0,
                SHIFT | InputEvent.BUTTON1_DOWN_MASK, 0, 0, 1, false, MouseEvent.BUTTON1);
        assertEquals(Selection.Mode.ADD, Selection.Mode.of(e));
        assertEquals(new Rectangle(1, 2, 5, 5), ShapeSelector.bounds(new Point(5, 6), new Point(1, 4), true));
        assertEquals(new Rectangle(1, 4, 5, 3), ShapeSelector.bounds(new Point(5, 6), new Point(1, 4), false));
    }
}
