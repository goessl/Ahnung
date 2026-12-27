package ahnung.evidence;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import javax.swing.Icon;



/** A small yellow sheet: there is a note. */
public final class NoteIcon implements Icon {

    private static final Color PAPER = new Color(255, 238, 150);
    private static final Color LINES = new Color(130, 105, 20);

    private final int size;

    public NoteIcon(final int size) {
        this.size = size;
    }



    /** Draws it with its top left corner at x, y. */
    public static void paint(final Graphics2D g, final double x, final double y, final double size) {
        final double fold = size * 0.35;
        final Path2D sheet = new Path2D.Double();
        sheet.moveTo(x, y);
        sheet.lineTo(x + size - fold, y);
        sheet.lineTo(x + size, y + fold);
        sheet.lineTo(x + size, y + size);
        sheet.lineTo(x, y + size);
        sheet.closePath();
        g.setColor(PAPER);
        g.fill(sheet);
        g.setColor(LINES);
        g.setStroke(new BasicStroke((float)(size / 12)));
        g.draw(sheet);
        g.draw(new Line2D.Double(x + size*0.22, y + size*0.5, x + size*0.78, y + size*0.5));
        g.draw(new Line2D.Double(x + size*0.22, y + size*0.74, x + size*0.78, y + size*0.74));
    }

    @Override
    public void paintIcon(final Component c, final Graphics g, final int x, final int y) {
        final Graphics2D g2 = (Graphics2D)g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            paint(g2, x + 0.5, y + 0.5, size - 1);
        } finally {
            g2.dispose();
        }
    }

    @Override
    public int getIconWidth() {
        return size;
    }

    @Override
    public int getIconHeight() {
        return size;
    }
}
