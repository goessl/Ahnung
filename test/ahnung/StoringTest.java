package ahnung;

import betterswing.editor.Confirmed;
import java.awt.Window;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import org.junit.Test;
import static org.junit.Assert.*;



public class StoringTest {

    /** Closes the message shown next. */
    private static void closeMessage(final List<String> steps) {
        SwingUtilities.invokeLater(() -> {
            for(final Window window : Window.getWindows()) {
                if(window instanceof JDialog && window.isShowing()) {
                    steps.add(((JDialog)window).getTitle());
                    window.dispose();
                }
            }
        });
    }

    @Test
    public void asksAgainUntilItsStored() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            final List<String> steps = new ArrayList<>();
            final Iterator<String> entered = Arrays.asList("a", "b", "c").iterator();
            assertTrue(Storing.storeEntered(new JPanel(), "Failed", () -> new Confirmed<>(entered.next()), value -> {
                steps.add(value);
                if(value.equals("a")) {
                    closeMessage(steps);
                    throw new SQLException("disk full");
                }
            }));
            assertEquals(Arrays.asList("a", "Failed", "b"), steps);
        });
    }

    @Test
    public void cancellingStoresNothing() {
        assertFalse(Storing.<String>storeEntered(new JPanel(), "Failed", Confirmed::new, value -> fail("stored")));
    }
}
