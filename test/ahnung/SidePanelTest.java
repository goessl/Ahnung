package ahnung;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GraphicsEnvironment;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeFalse;



public class SidePanelTest {

    private final LookAndFeel before = UIManager.getLookAndFeel();



    @Before
    public void needsScreen() {
        assumeFalse(GraphicsEnvironment.isHeadless());
    }

    @After
    public void tearDown() throws Exception {
        UIManager.setLookAndFeel(before);
    }

    private static JPanel main() {
        final JPanel main = new JPanel();
        main.setPreferredSize(new Dimension(2000, 100)); //more than there is
        main.setMinimumSize(new Dimension(50, 50));
        return main;
    }

    /** Lays it out, 800 wide, without showing it. */
    private static JFrame frame(final JComponent content) {
        final JFrame frame = new JFrame();
        content.setPreferredSize(new Dimension(800, 300));
        frame.add(content, BorderLayout.CENTER);
        frame.pack();
        return frame;
    }



    @Test
    public void bothSidesKeepTheirWidth() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            for(final String name : LookAndFeels.getNames()) {
                LookAndFeels.install(name);
                final JPanel main = main();
                final SidePanel left = new SidePanel(new JLabel("left"), new JPanel(), 200);
                final SidePanel right = new SidePanel(new JLabel("right"), new JPanel(), 150);
                final JFrame frame = frame(left.leftOf(right.rightOf(main)));
                try {
                    assertEquals(name, 200, left.getWidth());
                    assertEquals(name, 150, right.getWidth());

                    right.setShown(false);
                    frame.validate();
                    assertEquals(name, 200, left.getWidth());
                    assertTrue("up to the edge, " + name, main.getWidth()>560 && main.getWidth()<600);

                    left.setShown(false);
                    frame.validate();
                    assertEquals("all of it, " + name, 800, main.getWidth());

                    SwingUtilities.updateComponentTreeUI(frame);
                    frame.validate();
                    assertEquals("still, " + name, 800, main.getWidth());

                    left.setShown(true);
                    right.setShown(true);
                    frame.validate();
                    assertEquals(name, 200, left.getWidth());
                    assertEquals(name, 150, right.getWidth());
                    assertTrue(name, main.getWidth()>400 && main.getWidth()<450);
                } finally {
                    frame.dispose();
                }
            }
        });
    }

    @Test
    public void aStripStaysToShowItAgain() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            final JPanel main = main();
            final SidePanel side = new SidePanel(new JLabel("side"), new JPanel(), 200);
            final int[] changes = new int[1];
            side.setListener(() -> ++changes[0]);
            final JFrame frame = frame(side.leftOf(main, "Show it"));
            try {
                final int shown = main.getWidth();
                side.setShown(false);
                frame.validate();
                assertFalse(side.isShown());
                assertEquals("for the next time", 200, side.getShownWidth());
                assertTrue(main.getWidth() > shown);
                assertTrue("beside the strip", main.getWidth() < 800);

                side.setShown(true);
                side.setShown(true);
                frame.validate();
                assertEquals(shown, main.getWidth());
                assertEquals("only changes", 2, changes[0]);
            } finally {
                frame.dispose();
            }
        });
    }
}
