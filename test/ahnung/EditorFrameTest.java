package ahnung;

import betterswing.editor.Confirmed;
import betterswing.text.NullableTextArea;
import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.awt.Window;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeFalse;



public class EditorFrameTest {

    @Before
    public void needsScreen() {
        assumeFalse(GraphicsEnvironment.isHeadless());
    }

    /** @return the modal frame opened last */
    private static ModalFrame top() {
        ModalFrame top = null;
        for(final Window window : Window.getWindows()) {
            if(window instanceof ModalFrame && window.isShowing()) {
                top = (ModalFrame)window;
            }
        }
        return top;
    }

    private static JButton button(final Container container, final String text) {
        for(final Component component : container.getComponents()) {
            if(component instanceof JButton && text.equals(((JButton)component).getText())) {
                return (JButton)component;
            }
            final JButton found = component instanceof Container ? button((Container)component, text) : null;
            if(found != null) {
                return found;
            }
        }
        return null;
    }

    private static Confirmed<String> edit(final Component parent, final Runnable whileShown) {
        final NullableTextArea area = new NullableTextArea(3, 20);
        area.set("before");
        SwingUtilities.invokeLater(() -> {
            area.setText("after");
            whileShown.run();
        });
        return EditorFrame.showEditFrame(parent, "Test", area);
    }



    @Test
    public void blocksTheOtherWindowsUntilClosed() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            final JFrame owner = new JFrame("Owner");
            owner.setSize(200, 100);
            owner.setVisible(true);
            final Component glassPane = owner.getGlassPane();
            final List<String> steps = new ArrayList<>();
            try {
                final Confirmed<String> outer = edit(owner, () -> {
                    final ModalFrame first = top();
                    assertTrue(ModalFrame.isBlocked(owner));
                    assertFalse(ModalFrame.isBlocked(first));

                    edit(first, () -> {
                        assertTrue(ModalFrame.isBlocked(owner));
                        assertTrue(ModalFrame.isBlocked(first));
                        first.dispatchEvent(new WindowEvent(first, WindowEvent.WINDOW_CLOSING));
                        assertTrue("closed while blocked", first.isShowing());
                        steps.add("inner");
                        top().dispose();
                    });

                    assertTrue(ModalFrame.isBlocked(owner));
                    assertFalse(ModalFrame.isBlocked(first));
                    assertTrue(first.isEnabled());
                    steps.add("outer");
                    button(first, "OK").doClick();
                });
                steps.add("closed");
                assertEquals("after", outer.get());
                assertEquals(Arrays.asList("inner", "outer", "closed"), steps);
                assertFalse(ModalFrame.isBlocked(owner));
                assertTrue(owner.isEnabled());
                assertEquals(glassPane, owner.getGlassPane());
                assertFalse(glassPane.isVisible());
            } finally {
                owner.dispose();
            }
        });
    }

    @Test
    public void returnsNothingWhenClosedOtherwise() throws Exception {
        SwingUtilities.invokeAndWait(() ->
                assertFalse(edit(null, () -> top().dispose()).isPresent()));
    }

    /** @return the dialog shown, null if there is none */
    private static JDialog dialog() {
        for(final Window window : Window.getWindows()) {
            if(window instanceof JDialog && window.isShowing()) {
                return (JDialog)window;
            }
        }
        return null;
    }

    @Test
    public void enterDiscardsNothing() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            final List<String> steps = new ArrayList<>();
            final Confirmed<String> edited = edit(null, () -> {
                final ModalFrame frame = top();
                SwingUtilities.invokeLater(() -> {
                    final JDialog question = dialog();
                    assertEquals("Keep editing", question.getRootPane().getDefaultButton().getText());
                    steps.add("asked");
                    question.getRootPane().getDefaultButton().doClick();
                });
                button(frame, "Cancel").doClick();
                assertTrue("still open", frame.isShowing());

                SwingUtilities.invokeLater(() -> button(dialog(), "Discard").doClick());
                button(frame, "Cancel").doClick();
                assertFalse(frame.isShowing());
            });
            assertFalse(edited.isPresent());
            assertEquals(Arrays.asList("asked"), steps);
        });
    }

    @Test
    public void dialogsReturnWhatWasEntered() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            final NullableTextArea area = new NullableTextArea(3, 20);
            SwingUtilities.invokeLater(() -> {
                area.setText("after");
                button(dialog(), "OK").doClick();
            });
            assertEquals("after", EditorDialog.showEditDialog(null, "Test", area, "before").get());

            SwingUtilities.invokeLater(() -> button(dialog(), "Cancel").doClick()); //nothing changed: no question
            assertFalse(EditorDialog.showEditDialog(null, "Test", area, "before").isPresent());
        });
    }

    @Test
    public void opensLikeTheLastOneWasClosed() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            edit(null, () -> {
                assertFalse(top().isMaximised());
                top().setMaximised(true);
                top().dispose();
            });
            edit(null, () -> {
                assertTrue(top().isMaximised());
                top().setMaximised(false);
                top().dispose();
            });
            edit(null, () -> {
                assertFalse(top().isMaximised());
                top().dispose();
            });
        });
    }

    @Test
    public void onlyShowsWhatCantBeChanged() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            final NullableTextArea area = new NullableTextArea(3, 20);
            area.set("before");
            final List<String> steps = new ArrayList<>();
            SwingUtilities.invokeLater(() -> {
                assertFalse(area.isEditable());
                assertEquals(null, button(top(), "OK"));
                assertEquals(null, button(top(), "Cancel"));
                assertEquals("Close", top().getRootPane().getDefaultButton().getText());
                steps.add("frame");
                top().dispatchEvent(new WindowEvent(top(), WindowEvent.WINDOW_CLOSING));
            });
            EditorFrame.showViewFrame(null, "Test", area);
            SwingUtilities.invokeLater(() -> {
                assertEquals("shown", area.getText());
                steps.add("dialog");
                button(dialog(), "Close").doClick();
            });
            area.set("shown");
            EditorDialog.showViewDialog(null, "Test", area);
            assertEquals(Arrays.asList("frame", "dialog"), steps);
        });
    }
}
