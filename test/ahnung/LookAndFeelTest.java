package ahnung;

import ahnung.evidence.EvidenceCellRenderer;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.image.BufferedImage;
import java.util.Collections;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JList;
import javax.swing.ListCellRenderer;
import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeFalse;



public class LookAndFeelTest {

    private static final int WIDTH = 300, HEIGHT = 56;

    private final LookAndFeel before = UIManager.getLookAndFeel();



    /** @return the colour at the right of a list's only cell, beside its text */
    private static Color background(final ListCellRenderer<Object> renderer, final boolean selected) {
        return color(renderer, selected, 6);
    }

    /** @return the colour near the right of a list's only cell, y from its top */
    private static Color color(final ListCellRenderer<Object> renderer, final boolean selected, final int y) {
        final JList<Object> list = new JList<>(new Object[]{EvidenceCellRenderer.PROTOTYPE});
        list.setCellRenderer(renderer);
        list.setFixedCellWidth(WIDTH);
        list.setFixedCellHeight(HEIGHT);
        list.setSize(WIDTH, HEIGHT);
        if(selected) {
            list.setSelectedIndex(0);
        }
        final BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        final Graphics2D g = image.createGraphics();
        list.paint(g);
        g.dispose();
        return new Color(image.getRGB(WIDTH - 10, y));
    }

    private static int brightness(final Color color) {
        return (color.getRed() + color.getGreen() + color.getBlue()) / 3;
    }

    @Before
    public void setUp() {
        LookAndFeels.install(null);
    }

    @After
    public void tearDown() throws Exception {
        UIManager.setLookAndFeel(before);
    }



    @Test
    public void selectionIsSeenInEveryList() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            assertEquals(Color.WHITE, background(new EvidenceCellRenderer(), false));
            assertTrue(brightness(background(new EvidenceCellRenderer(), true)) < 128);
            assertEquals(Color.WHITE, background(new DefaultListCellRenderer(), false));
            assertTrue(brightness(background(new DefaultListCellRenderer(), true)) < 128);
        });
    }

    @Test
    public void markedEvidenceDiffersFromSelectedEvidence() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            final EvidenceCellRenderer renderer = new EvidenceCellRenderer();
            final Color selected = background(renderer, true);
            renderer.setHighlighted(Collections.singleton(
                    EvidenceCellRenderer.PROTOTYPE.getId()));
            final Color marked = background(renderer, false);
            assertNotEquals(Color.WHITE, marked);
            assertNotEquals(selected, marked);
            assertEquals("selection first", selected, background(renderer, true));
            assertEquals("in a frame of the other colour", marked, color(renderer, true, 1));
            renderer.setHighlighted(Collections.<String>emptySet());
            assertEquals("only if marked", selected, color(renderer, true, 1));
        });
    }

    @Test
    public void outdatedOnesAreNotOffered() {
        assertTrue(LookAndFeels.getNames().contains(LookAndFeels.DEFAULT));
        assertFalse(LookAndFeels.getNames().contains("CDE/Motif"));
        LookAndFeels.install("CDE/Motif"); //chosen in an earlier version
        assertEquals(LookAndFeels.DEFAULT, LookAndFeels.getCurrent());
    }

    @Test
    public void changesWindowsThatExist() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        SwingUtilities.invokeAndWait(() -> {
            final JList<Object> list = new JList<>(new Object[]{"value"});
            final JButton button = new JButton("button");
            final JFrame frame = new JFrame();
            try {
                frame.add(list, BorderLayout.CENTER);
                frame.add(button, BorderLayout.SOUTH);
                for(final String name : LookAndFeels.getNames()) {
                    LookAndFeels.change(name);
                    assertEquals(name, LookAndFeels.getCurrent());
                    assertEquals(name, new JButton().getUI().getClass(), button.getUI().getClass());
                    assertEquals("the selection's colour isn't left over, " + name,
                            new JList<>().getSelectionBackground(), list.getSelectionBackground());
                }
            } finally {
                frame.dispose();
            }
        });
    }

    @Test
    public void unknownNameIsTheDefault() {
        LookAndFeels.install("Metal");
        assertEquals("Metal", LookAndFeels.getCurrent());
        LookAndFeels.install("of another computer");
        assertEquals(LookAndFeels.DEFAULT, LookAndFeels.getCurrent());
    }
}
