package ahnung.ink;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.BoundedRangeModel;



/**
 * Selects pixels of a similar shade (magic wand), e.g. a faint stroke the
 * detection missed: the pixels connected to the clicked one whose values
 * differ from its by at most the tolerance. They are shown while the button
 * is down; dragging right raises the tolerance, left lowers it.
 */
public class WandTool extends SelectionTool {

    public static final int DEFAULT_TOLERANCE = 12;
    public static final int MAX_TOLERANCE = 255;
    /** Screen pixels to drag per tolerance step. */
    public static final int PIXELS_PER_STEP = 2;

    private static final Color COLOR = new Color(0, 190, 255, 200);

    private final Supplier<byte[]> values;
    private final BoundedRangeModel tolerance;
    private final Consumer<String> status;

    /** The clicked pixel, {@code null} if outside the image. */
    private Point seed;
    private int pressedX;
    private int startTolerance;
    /** The pixels found, {@code null} if none, and how they are shown. */
    private Bitmap area;
    private BufferedImage areaImage;



    /**
     * @param values Value per pixel of the image (row by row), as binarised;
     *        asked at every press (should be cached).
     * @param tolerance In [0, {@link #MAX_TOLERANCE}], e.g. a slider's; changed by dragging.
     * @param status Gets the tolerance and size while dragging.
     */
    public WandTool(final LayeredImagePanel viewer, final Selection selection, final Supplier<byte[]> values,
            final BoundedRangeModel tolerance, final Consumer<String> status) {
        super(viewer, selection);
        this.values = Objects.requireNonNull(values);
        this.tolerance = Objects.requireNonNull(tolerance);
        this.status = Objects.requireNonNull(status);
        tolerance.addChangeListener(e -> {
            if(isDragging()) {
                grow();
            }
        });
    }



    @Override
    protected void start(final MouseEvent e) {
        seed = viewer.viewToPixel(e.getPoint());
        pressedX = e.getX();
        startTolerance = tolerance.getValue();
        grow();
    }

    @Override
    protected void drag(final MouseEvent e) {
        tolerance.setValue(startTolerance + (e.getX() - pressedX) / PIXELS_PER_STEP);
    }

    private void grow() {
        area = null;
        if(seed == null) {
            return;
        }
        final int width = viewer.getImage().getWidth();
        final int height = viewer.getImage().getHeight();
        final byte[] v = values.get();
        final int value = v[seed.y * width + seed.x] & 0xFF;
        final int t = tolerance.getValue();
        final Flood flood = Flood.of(seed.x, seed.y, new Rectangle(width, height),
                (x, y) -> Math.abs((v[y * width + x] & 0xFF) - value) <= t);
        area = new Bitmap(width, height);
        flood.paint(area, true);
        areaImage = area.createImage(COLOR);
        status.accept(String.format(Locale.ROOT, "Tolerance %d: %,d px · drag → for more, ← for less · Esc cancels",
                t, flood.getSize()));
    }

    @Override
    protected Bitmap finish() {
        return area;
    }

    @Override
    protected void paint(final Graphics2D g, final Rectangle region, final double zoom) {
        if(area != null) {
            Layer.drawPart(g, areaImage, 0, 0, region, zoom);
        }
    }
}
