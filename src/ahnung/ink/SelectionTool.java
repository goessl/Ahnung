package ahnung.ink;

import java.awt.Cursor;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.Objects;



/**
 * Tool for a {@link LayeredImagePanel}: while active, dragging with the left
 * mouse button selects an area. On release it becomes the {@link Selection};
 * with Shift held when the button was pressed it's added to it, with Alt
 * subtracted, with both only what is in both stays selected. A click
 * selecting nothing deselects. Escape cancels a drag.
 *
 * <p>The middle button still pans, the wheel still zooms.</p>
 */
public abstract class SelectionTool {

    protected final LayeredImagePanel viewer;
    protected final Selection selection;
    /** What is being selected, shown while dragging. */
    private final Layer layer = new Layer("Selecting", null) {
        @Override
        protected boolean hasToggleButton() {
            return false;
        }

        @Override
        protected void paint(final Graphics2D g, final Rectangle region, final double zoom) {
            SelectionTool.this.paint(g, region, zoom);
        }
    };

    private boolean active = false;
    /** While dragging: what becomes of the selection, else {@code null}. */
    private Selection.Mode mode;



    protected SelectionTool(final LayeredImagePanel viewer, final Selection selection) {
        this.viewer = Objects.requireNonNull(viewer);
        this.selection = Objects.requireNonNull(selection);

        final MouseAdapter mouseHandler = new MouseAdapter() {
            @Override
            public void mousePressed(final MouseEvent e) {
                if(active && mode == null && e.getButton() == MouseEvent.BUTTON1 && viewer.getImage() != null) {
                    start(e);
                    mode = Selection.Mode.of(e);
                    viewer.addOverlay(layer);
                }
            }

            @Override
            public void mouseDragged(final MouseEvent e) {
                if(mode != null) {
                    drag(e);
                    repaint();
                }
            }

            @Override
            public void mouseReleased(final MouseEvent e) {
                if(mode != null && e.getButton() == MouseEvent.BUTTON1) {
                    final Selection.Mode how = mode;
                    final Bitmap area = finish();
                    cancel();
                    if(area != null) {
                        selection.select(area, how);
                    } else if(how == Selection.Mode.REPLACE) {
                        selection.deselect();
                    }
                }
            }
        };
        viewer.getView().addMouseListener(mouseHandler);
        viewer.getView().addMouseMotionListener(mouseHandler);
        viewer.getView().addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(final KeyEvent e) {
                if(e.getKeyCode() == KeyEvent.VK_ESCAPE && mode != null) {
                    cancel();
                    e.consume();
                }
                consumeAlt(e);
            }

            @Override
            public void keyReleased(final KeyEvent e) {
                consumeAlt(e);
            }

            /** Else Windows opens the window's menu when it's released, swallowing the next key. */
            private void consumeAlt(final KeyEvent e) {
                if(active && e.getKeyCode() == KeyEvent.VK_ALT) {
                    e.consume();
                }
            }
        });
    }



    /** @param active If left drags select (instead of panning). */
    public void setActive(final boolean active) {
        if(this.active == active) {
            return;
        }
        this.active = active;
        if(!active) {
            cancel();
        }
        viewer.setLeftDragPans(!active);
        viewer.getView().setCursor(active ? Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR) : null);
    }

    /** @return If something is being selected (mouse button down). */
    public boolean isDragging() {
        return mode != null;
    }

    private void cancel() {
        mode = null;
        viewer.removeOverlay(layer);
    }

    /** Shows what is being selected again, after it changed. */
    protected final void repaint() {
        layer.contentChanged();
    }



    /** The left button was pressed: a new area begins. The selection is still the one before. */
    protected abstract void start(MouseEvent e);

    protected abstract void drag(MouseEvent e);

    /** @return The area selected, of the image's size; {@code null} if none, e.g. after a click. */
    protected abstract Bitmap finish();

    /** Draws what is being selected, see {@link Layer#paint}. */
    protected abstract void paint(Graphics2D g, Rectangle region, double zoom);
}
