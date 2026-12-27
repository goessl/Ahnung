package ahnung.ink;

import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseEvent;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;



/**
 * Selects what is inside a freehand outline, which closes itself.
 */
public class LassoSelector extends SelectionTool {

    /** Screen pixels the mouse has to move for the next point of the outline. */
    public static final int POINT_DISTANCE = 3;

    /** The outline being drawn, in image coordinates. */
    private List<Point2D.Double> points;
    private Point lastViewPoint;



    public LassoSelector(final LayeredImagePanel viewer, final Selection selection) {
        super(viewer, selection);
    }



    @Override
    protected void start(final MouseEvent e) {
        points = new ArrayList<>();
        add(e.getPoint());
    }

    @Override
    protected void drag(final MouseEvent e) {
        if(e.getPoint().distance(lastViewPoint) >= POINT_DISTANCE) {
            add(e.getPoint());
        }
    }

    private void add(final Point viewPoint) {
        lastViewPoint = viewPoint;
        points.add(viewer.viewToImage(viewPoint));
    }

    @Override
    protected Bitmap finish() {
        return points.size() >= 3
                ? mask(points, viewer.getImage().getWidth(), viewer.getImage().getHeight()) : null;
    }

    /**
     * Rasterises an outline: the pixels whose centres lie inside (even-odd
     * rule, so a self-crossing outline leaves its loops out).
     *
     * @param outline In image coordinates, closed implicitly.
     */
    public static Bitmap mask(final List<Point2D.Double> outline, final int width, final int height) {
        final Bitmap mask = new Bitmap(width, height);
        final int n = outline.size();
        double minY = Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        for(final Point2D.Double p : outline) {
            minY = Math.min(minY, p.y);
            maxY = Math.max(maxY, p.y);
        }
        final double[] crossings = new double[n];
        final int y0 = (int)Math.max(0, Math.floor(minY));
        final int y1 = (int)Math.min(height - 1, Math.ceil(maxY));
        for(int y=y0; y<=y1; y++) {
            final double cy = y + 0.5;
            int count = 0;
            for(int i=0; i<n; i++) {
                final Point2D.Double a = outline.get(i);
                final Point2D.Double b = outline.get((i + 1) % n);
                if((a.y <= cy) != (b.y <= cy)) {
                    crossings[count++] = a.x + (cy - a.y) * (b.x - a.x) / (b.y - a.y);
                }
            }
            Arrays.sort(crossings, 0, count);
            for(int i=0; i+1<count; i+=2) {
                // Pixels whose centres lie in [from, to)
                final int x0 = (int)Math.max(0, Math.ceil(crossings[i] - 0.5));
                final int x1 = (int)Math.min(width - 1, Math.ceil(crossings[i + 1] - 0.5) - 1);
                if(x0 <= x1) {
                    mask.setSpan(y, x0, x1, true);
                }
            }
        }
        return mask;
    }

    @Override
    protected void paint(final Graphics2D g, final Rectangle region, final double zoom) {
        final Path2D.Double path = new Path2D.Double();
        path.moveTo(points.get(0).x, points.get(0).y);
        for(int i=1; i<points.size(); i++) {
            path.lineTo(points.get(i).x, points.get(i).y);
        }
        path.closePath();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        Layer.drawOutline(g, path, zoom);
    }
}
