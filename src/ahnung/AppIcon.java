package ahnung;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Area;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import javax.swing.Icon;



/**
 * The program's icon: a piece of the graph as the main window shows it, a big
 * person with arrows to an event and a location. Drawn instead of loaded, so
 * it's sharp in every size.
 */
public final class AppIcon {

    /** From the title bar to the task switcher, at any scale of the screen. */
    private static final int[] SIZES = {16, 20, 24, 32, 40, 48, 64, 128, 256};
    /** Below it there is no room for what is inside the boxes and for arrow heads. */
    private static final int DETAILED_SIZE = 32;

    /** The graph's colours, stronger: its pale ones get lost in a small icon. */
    private static final Color PERSON = new Color(247, 110, 240);
    private static final Color EVENT = new Color(255, 214, 64);
    private static final Color LOCATION = new Color(88, 178, 255);
    private static final Color BACKGROUND = Color.WHITE;
    private static final Color LINE = new Color(105, 105, 116);
    private static final Color TEXT = new Color(90, 90, 90);



    private AppIcon() {}



    /** @return The icon in all sizes, for a window without an owner: others take their owner's. */
    public static List<Image> images() {
        final List<Image> images = new ArrayList<>();
        for(final int size : SIZES) {
            images.add(draw(size));
        }
        return images;
    }

    /** @return The icon for a label, drawn as large as the screen's scale needs it. */
    static Icon icon(final int size) {
        return new Icon() {
            @Override
            public int getIconWidth() {
                return size;
            }

            @Override
            public int getIconHeight() {
                return size;
            }

            @Override
            public void paintIcon(final Component c, final Graphics g, final int x, final int y) {
                final double scale = ((Graphics2D)g).getTransform().getScaleX();
                g.drawImage(draw(Math.max(1, (int)Math.round(size * scale))), x, y, size, size, null);
            }
        };
    }

    /** @return The icon, square, transparent around its rounded corners. */
    static BufferedImage draw(final int size) {
        final BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        final Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setColor(BACKGROUND);
        g.fill(new RoundRectangle2D.Double(0, 0, size, size, size * 0.3, size * 0.3));

        final Rectangle person = box(size, 0.04, 0.05, 0.70, 0.49);
        final Rectangle event = box(size, 0.57, 0.69, 0.97, 0.92);
        final Rectangle location = box(size, 0.09, 0.74, 0.42, 0.95);
        paintArrow(g, size, person, event);
        paintArrow(g, size, person, location);
        paintBox(g, size, event, EVENT);
        paintBox(g, size, location, LOCATION);
        paintBox(g, size, person, PERSON);
        if(size >= DETAILED_SIZE) {
            paintText(g, size, person);
        }
        g.dispose();
        return image;
    }

    /** @return the box between these fractions of the size, in whole pixels: else its edges blur */
    private static Rectangle box(final int size, final double left, final double top,
            final double right, final double bottom) {
        final int x = (int)Math.round(left * size), y = (int)Math.round(top * size);
        return new Rectangle(x, y, (int)Math.round(right * size) - x, (int)Math.round(bottom * size) - y);
    }

    /** @return the height of the box's coloured header, as in the graph; more of it where it's small */
    private static int header(final int size, final Rectangle box) {
        return (int)Math.round(box.height * (size >= DETAILED_SIZE ? 0.45 : 0.65));
    }

    private static int frame(final int size) {
        return Math.max(1, (int)Math.round(size * 0.024));
    }

    private static void paintBox(final Graphics2D g, final int size, final Rectangle box, final Color color) {
        final int frame = frame(size);
        final double arc = size * 0.09, innerArc = Math.max(0, arc - 2*frame);
        g.setColor(LINE);
        g.fill(new RoundRectangle2D.Double(box.x, box.y, box.width, box.height, arc, arc));
        final Shape inside = new RoundRectangle2D.Double(box.x + frame, box.y + frame,
                box.width - 2*frame, box.height - 2*frame, innerArc, innerArc);
        g.setColor(Color.WHITE);
        g.fill(inside);
        final Area header = new Area(inside);
        header.intersect(new Area(new Rectangle(box.x, box.y, box.width, header(size, box))));
        g.setColor(color);
        g.fill(header);
    }

    /** Two lines below the box's header, standing for its attributes. */
    private static void paintText(final Graphics2D g, final int size, final Rectangle box) {
        final int height = Math.max(1, (int)Math.round(size * 0.035));
        final int x = box.x + frame(size) + (int)Math.round(size * 0.06);
        final int top = box.y + header(size, box), space = box.y + box.height - frame(size) - top;
        g.setColor(TEXT);
        g.fillRect(x, top + (int)Math.round(space/3.0 - height/2.0), (int)Math.round(size * 0.38), height);
        g.fillRect(x, top + (int)Math.round(space*2/3.0 - height/2.0), (int)Math.round(size * 0.27), height);
    }

    /** From border to border, on the line between the centres. */
    private static void paintArrow(final Graphics2D g, final int size, final Rectangle from, final Rectangle to) {
        final double dx = to.getCenterX() - from.getCenterX(), dy = to.getCenterY() - from.getCenterY();
        final double angle = Math.atan2(dy, dx);
        //the boxes are below each other: the line crosses their lower and upper border
        final double startX = from.getCenterX() + dx * from.height/2.0/dy, startY = from.getMaxY();
        final double endX = to.getCenterX() - dx * to.height/2.0/dy, endY = to.getMinY();
        final double head = size >= DETAILED_SIZE ? size * 0.12 : 0;

        g.setColor(LINE);
        g.setStroke(new BasicStroke(Math.max(1.2f, size * 0.03f), BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
        g.draw(new Line2D.Double(startX, startY,
                endX - head*0.7*Math.cos(angle), endY - head*0.7*Math.sin(angle)));
        if(head > 0) {
            final Path2D.Double triangle = new Path2D.Double();
            triangle.moveTo(endX, endY);
            triangle.lineTo(endX - head*Math.cos(angle - 0.4), endY - head*Math.sin(angle - 0.4));
            triangle.lineTo(endX - head*Math.cos(angle + 0.4), endY - head*Math.sin(angle + 0.4));
            triangle.closePath();
            g.fill(triangle);
        }
    }

}
