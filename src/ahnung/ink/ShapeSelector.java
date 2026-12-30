package ahnung.ink;

import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Point2D;



/**
 * Selects a rectangle of whole pixels, or the oval in it, from corner to
 * corner. Drags shorter than {@link #MIN_DRAG} screen pixels count as clicks
 * and select nothing.
 *
 * <p>Shift makes it a square or a circle. As Shift also adds to the
 * selection, it's as usual: if something is selected and Shift was held when
 * the mouse button was pressed, it adds; released and pressed again while
 * dragging, it makes the sides equal too.</p>
 */
public class ShapeSelector extends SelectionTool {

    /** Screen pixels the mouse has to move for a selection (else it's a click). */
    public static final int MIN_DRAG = 4;

    private final boolean oval;
    /** Where the button was pressed, in view coordinates. */
    private Point pressed;
    /** The image pixels in the corners, both included; may be outside the image. */
    private Point anchor, corner;
    /** If the mouse was moved far enough. */
    private boolean moved;
    /** If Shift is held since the button was pressed, to add to the selection. */
    private boolean shiftAdds;
    /** If width and height are kept the same. */
    private boolean square;



    /** @param oval If ovals are selected, else rectangles. */
    public ShapeSelector(final LayeredImagePanel viewer, final Selection selection, final boolean oval) {
        super(viewer, selection);
        this.oval = oval;
        viewer.getView().addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(final KeyEvent e) {
                shiftChanged(e);
            }

            @Override
            public void keyReleased(final KeyEvent e) {
                shiftChanged(e);
            }

            private void shiftChanged(final KeyEvent e) {
                if(isDragging() && e.getKeyCode() == KeyEvent.VK_SHIFT) {
                    setShift(e.isShiftDown());
                    repaint();
                }
            }
        });
    }

    private void setShift(final boolean down) {
        shiftAdds &= down;
        square = down && !shiftAdds;
    }

    private Point pixel(final Point viewPoint) {
        final Point2D.Double p = viewer.viewToImage(viewPoint);
        return new Point((int)Math.floor(p.x), (int)Math.floor(p.y));
    }

    @Override
    protected void start(final MouseEvent e) {
        pressed = e.getPoint();
        anchor = pixel(pressed);
        corner = anchor;
        moved = false;
        shiftAdds = !selection.isEmpty();
        setShift(e.isShiftDown());
    }

    @Override
    protected void drag(final MouseEvent e) {
        moved |= pressed.distance(e.getPoint()) >= MIN_DRAG;
        corner = pixel(e.getPoint());
        setShift(e.isShiftDown());
    }

    @Override
    protected Bitmap finish() {
        return moved ? mask(bounds(anchor, corner, square), oval,
                viewer.getImage().getWidth(), viewer.getImage().getHeight()) : null;
    }

    /**
     * @param square If the shorter side is made as long as the longer one.
     * @return The rectangle from the anchor towards the corner, both pixels included.
     */
    static Rectangle bounds(final Point anchor, final Point corner, final boolean square) {
        int width = Math.abs(corner.x - anchor.x) + 1;
        int height = Math.abs(corner.y - anchor.y) + 1;
        if(square) {
            width = Math.max(width, height);
            height = width;
        }
        return new Rectangle(corner.x < anchor.x ? anchor.x - width + 1 : anchor.x,
                corner.y < anchor.y ? anchor.y - height + 1 : anchor.y, width, height);
    }

    /**
     * Rasterises a shape: the pixels whose centres lie inside.
     *
     * @param bounds May reach out of the image.
     * @param oval If the oval in the bounds, else all of them.
     */
    public static Bitmap mask(final Rectangle bounds, final boolean oval, final int width, final int height) {
        final Bitmap mask = new Bitmap(width, height);
        final int y1 = Math.min(height, bounds.y + bounds.height);
        for(int y=Math.max(0, bounds.y); y<y1; y++) {
            double half = bounds.width / 2.0;
            if(oval) {
                final double dy = (y + 0.5 - bounds.getCenterY()) / (bounds.height / 2.0);
                half *= Math.sqrt(1 - dy * dy);
            }
            final int x0 = (int)Math.max(0, Math.ceil(bounds.getCenterX() - half - 0.5));
            final int x1 = (int)Math.min(width - 1, Math.floor(bounds.getCenterX() + half - 0.5));
            if(x0 <= x1) {
                mask.setSpan(y, x0, x1, true);
            }
        }
        return mask;
    }

    @Override
    protected void paint(final Graphics2D g, final Rectangle region, final double zoom) {
        if(!moved) {
            return;
        }
        final Rectangle r = bounds(anchor, corner, square);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                oval ? RenderingHints.VALUE_ANTIALIAS_ON : RenderingHints.VALUE_ANTIALIAS_OFF);
        Layer.drawOutline(g, oval ? new Ellipse2D.Double(r.x, r.y, r.width, r.height) : r, zoom);
    }
}
