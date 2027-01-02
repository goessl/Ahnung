package ahnung;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;
import javax.swing.JTextField;



/** A text field showing a hint while it's empty. */
final class HintField extends JTextField {

    private final String hint;



    HintField(final String hint, final int columns) {
        super(columns);
        this.hint = hint;
    }



    /** Else the menu bar would stretch it. */
    @Override
    public Dimension getMaximumSize() {
        return getPreferredSize();
    }

    @Override
    protected void paintComponent(final Graphics g) {
        super.paintComponent(g);
        if(getText().isEmpty()) {
            final Graphics2D g2 = (Graphics2D)g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                        RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g2.setColor(Color.GRAY);
                g2.setFont(getFont());
                final Insets insets = getInsets();
                final FontMetrics metrics = g2.getFontMetrics();
                g2.drawString(hint, insets.left + 2,
                        (getHeight() - metrics.getHeight()) / 2 + metrics.getAscent());
            } finally {
                g2.dispose();
            }
        }
    }
}
