package ahnung;

import java.awt.Component;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import javax.swing.AbstractButton;
import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import org.junit.Test;
import static org.junit.Assert.*;

public class AboutTest {

    @Test
    public void versionAuthorAndPageAreShown() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            final JComponent panel = About.createPanel();
            final List<String> texts = new ArrayList<>();
            for(final Component component : panel.getComponents()) {
                texts.add(component instanceof JLabel ? ((JLabel)component).getText()
                        : ((AbstractButton)component).getText());
            }
            final String text = texts.toString();
            assertTrue(text, text.contains("Ahnung v" + About.VERSION));
            assertTrue(text, text.contains("By Sebastian Gössl"));
            assertTrue(text, text.contains(">github.com/goessl/Ahnung<"));
        });
    }

    @Test
    public void iconFillsItsSize() {
        final Icon icon = AppIcon.icon(40);
        assertEquals(40, icon.getIconWidth());
        final BufferedImage image = new BufferedImage(50, 50, BufferedImage.TYPE_INT_ARGB);
        icon.paintIcon(null, image.createGraphics(), 5, 5);
        assertEquals("nothing outside", 0, image.getRGB(47, 25));
        assertEquals(0xFFFFFFFF, image.getRGB(43, 25));
        assertEquals(0xFFFFFFFF, image.getRGB(6, 25));
    }
}
