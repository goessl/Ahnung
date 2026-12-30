package ahnung.ink;

import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.InputEvent;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.Objects;
import java.util.function.Consumer;
import javax.swing.undo.UndoableEdit;



/**
 * The part of the image selected, as in other image editors: a
 * {@link SelectionTool} selects, the tools changing the ink keep to it. If
 * nothing is selected, they work everywhere.
 *
 * <p>Its outline is shown in the viewer. Every change is undoable.</p>
 */
public final class Selection {

    /** What becomes of the selection when an area is selected. */
    public enum Mode {
        REPLACE, ADD, SUBTRACT, INTERSECT;

        /** @return By the keys held, as usual: Shift adds, Alt subtracts, both intersect. */
        public static Mode of(final InputEvent e) {
            if(e.isShiftDown()) {
                return e.isAltDown() ? INTERSECT : ADD;
            }
            return e.isAltDown() ? SUBTRACT : REPLACE;
        }
    }

    /** Of the image's size. */
    private final Bitmap bitmap;
    /** Makes every change an undoable edit. */
    private final BitmapRecorder recorder;
    private final Runnable changed;
    private final OutlineLayer layer = new OutlineLayer();
    private boolean empty = true;



    /**
     * Nothing is selected at first.
     *
     * @param viewer Showing the image, gets the outline as an overlay.
     * @param history Receives the edits, e.g. an undo manager's {@code addEdit}.
     * @param changed Signalled after every change, also by undo and redo.
     */
    public Selection(final LayeredImagePanel viewer, final Consumer<? super UndoableEdit> history,
            final Runnable changed) {
        this.changed = Objects.requireNonNull(changed);
        bitmap = new Bitmap(viewer.getImage().getWidth(), viewer.getImage().getHeight());
        recorder = new BitmapRecorder(bitmap, this::update, history);
        viewer.addOverlay(layer);
    }

    private void update() {
        empty = bitmap.bounds() == null;
        layer.outline = null;
        layer.contentChanged();
        changed.run();
    }

    private void change(final String name, final Runnable change) {
        recorder.begin();
        change.run();
        recorder.end(name);
        update();
    }



    /** @return If nothing is selected: then nothing limits the tools. */
    public boolean isEmpty() {
        return empty;
    }

    /** @return The number of selected pixels. */
    public long count() {
        return bitmap.count();
    }

    /** @return The pixels the ink may be changed at, {@code null}: everywhere. Not to be changed. */
    public Bitmap getLimit() {
        return empty ? null : bitmap;
    }

    /** @return The selected pixels, all of the image if nothing is selected; a copy. */
    public Bitmap getArea() {
        final Bitmap area = bitmap.copy();
        if(empty) {
            area.invert();
        }
        return area;
    }

    /** @param area Of the image's size. */
    public void select(final Bitmap area, final Mode mode) {
        change("Select", () -> {
            switch(mode) {
                case ADD:
                    bitmap.or(area);
                    break;
                case SUBTRACT:
                    bitmap.andNot(area);
                    break;
                case INTERSECT:
                    bitmap.and(area);
                    break;
                default:
                    bitmap.paste(area, 0, 0);
                    break;
            }
        });
    }

    public void selectAll() {
        change("Select all", () -> {
            bitmap.andNot(bitmap);
            bitmap.invert();
        });
    }

    public void deselect() {
        change("Deselect", () -> bitmap.andNot(bitmap));
    }

    public void invert() {
        change("Invert selection", bitmap::invert);
    }



    /**
     * The outline in black and white dashes, visible on any ground. Drawn
     * pixel by pixel of the screen, so it's one of them wide at any zoom and
     * takes the same time for any selection, however ragged.
     */
    private final class OutlineLayer extends Layer {

        private static final int DASH = 4;

        /** As drawn last, e.g. while the pen draws only the ink changes; {@code null}: to be drawn again. */
        private BufferedImage outline;
        private AffineTransform outlineToScreen;
        private Rectangle outlineScreen;

        OutlineLayer() {
            super("Selection", null);
        }

        @Override
        protected boolean hasToggleButton() {
            return false;
        }

        @Override
        protected void paint(final Graphics2D g, final Rectangle region, final double zoom) {
            if(empty) {
                return;
            }
            final AffineTransform toScreen = g.getTransform();
            final Rectangle screen = toScreen.createTransformedShape(region).getBounds();
            if(outline == null || !toScreen.equals(outlineToScreen) || !screen.equals(outlineScreen)) {
                outline = createOutline(toScreen, screen);
                outlineToScreen = toScreen;
                outlineScreen = screen;
            }
            g.setTransform(new AffineTransform());
            g.drawImage(outline, screen.x, screen.y, null);
            g.setTransform(toScreen);
        }

        private BufferedImage createOutline(final AffineTransform toScreen, final Rectangle screen) {
            // The image's columns at the centres of the screen's, one more at both sides: the neighbours
            final int[] columns = new int[screen.width + 2];
            for(int i=0; i<columns.length; i++) {
                columns[i] = (int)Math.floor(
                        (screen.x + i - 0.5 - toScreen.getTranslateX()) / toScreen.getScaleX());
            }
            boolean[] above = new boolean[columns.length];
            boolean[] here = new boolean[columns.length];
            boolean[] below = new boolean[columns.length];
            read(toScreen, screen.y - 1, columns, above);
            read(toScreen, screen.y, columns, here);
            // The dashes move with the image
            final int phase = screen.x + screen.y
                    - (int)Math.floor(toScreen.getTranslateX()) - (int)Math.floor(toScreen.getTranslateY());
            final int[] row = new int[screen.width];
            final BufferedImage result = new BufferedImage(screen.width, screen.height, BufferedImage.TYPE_INT_ARGB);
            for(int j=0; j<screen.height; j++) {
                read(toScreen, screen.y + j + 1, columns, below);
                for(int i=0; i<row.length; i++) {
                    final boolean edge = here[i + 1]
                            && !(here[i] && here[i + 2] && above[i + 1] && below[i + 1]);
                    row[i] = !edge ? 0 : Math.floorMod(phase + i + j, 2 * DASH) < DASH ? 0xFF000000 : 0xFFFFFFFF;
                }
                result.setRGB(0, j, row.length, 1, row, 0, row.length);
                final boolean[] free = above;
                above = here;
                here = below;
                below = free;
            }
            return result;
        }

        /** Reads which pixels are selected along a row of the screen; those outside the image aren't. */
        private void read(final AffineTransform toScreen, final int screenY, final int[] columns,
                final boolean[] selected) {
            final int y = (int)Math.floor((screenY + 0.5 - toScreen.getTranslateY()) / toScreen.getScaleY());
            final boolean inside = y >= 0 && y < bitmap.getHeight();
            for(int i=0; i<columns.length; i++) {
                final int x = columns[i];
                selected[i] = inside && x >= 0 && x < bitmap.getWidth() && bitmap.get(x, y);
            }
        }
    }
}
