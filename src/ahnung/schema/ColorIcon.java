package ahnung.schema;

import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import javax.swing.Icon;



/** Shows colours side by side, e.g. those of a {@link ColorScheme}. */
final class ColorIcon implements Icon {

    private static final Color BORDER = new Color(150, 150, 150);

    private final int width, height;
    private final Color[] colors;



    /** @param width of each colour */
    ColorIcon(final int width, final int height, final Color... colors) {
        this.width = width;
        this.height = height;
        this.colors = colors;
    }

    /** @return the scheme's first colours */
    static ColorIcon of(final ColorScheme scheme) {
        final Color[] colors = new Color[8];
        for(int i=0; i<colors.length; ++i) {
            colors[i] = scheme.get(i);
        }
        return new ColorIcon(11, 14, colors);
    }



    @Override
    public int getIconWidth() {
        return colors.length * width + 2;
    }

    @Override
    public int getIconHeight() {
        return height;
    }

    @Override
    public void paintIcon(final Component c, final Graphics g, final int x, final int y) {
        g.setColor(BORDER);
        g.fillRect(x, y, getIconWidth(), getIconHeight());
        for(int i=0; i<colors.length; ++i) {
            g.setColor(colors[i]);
            g.fillRect(x + 1 + i*width, y + 1, width, height - 2);
        }
    }
}
