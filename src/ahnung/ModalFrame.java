package ahnung;

import java.awt.Component;
import java.awt.Frame;
import java.awt.KeyEventDispatcher;
import java.awt.KeyboardFocusManager;
import java.awt.SecondaryLoop;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.beans.PropertyChangeListener;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.RootPaneContainer;
import javax.swing.SwingUtilities;



/**
 * A window like a modal dialog, that has the system's buttons to maximise and
 * minimise it: dialogs haven't got them. {@link #showModal} blocks the other
 * windows and returns when it's disposed.
 * <p>
 * Java only knows modal dialogs, so the windows shown before are disabled
 * meanwhile. Dialogs may be opened over it, but it can't be opened over a modal
 * dialog. The next one of its {@link #getKind kind} opens maximised if the last
 * one was closed like that; F11 maximises it too.
 */
public class ModalFrame extends JFrame {

    /** Those shown, each opened over the one before. */
    private static final List<ModalFrame> SHOWN = new ArrayList<>();
    /**
     * While another program is used, the blocked windows are enabled: only so
     * a click on them is noticed, and brings back what can be used. Their
     * glass panes still keep the click from them.
     */
    private static final PropertyChangeListener ENABLER = e -> SwingUtilities.invokeLater(ModalFrame::enableBlocked);
    /** A blocked window got the focus, by a click or the task bar. */
    private static final WindowAdapter RETURNER = new WindowAdapter() {
        @Override
        public void windowActivated(final WindowEvent e) {
            SwingUtilities.invokeLater(ModalFrame::comeBack);
        }
    };
    /** The kinds whose last one was maximised when it was closed. */
    private static final Set<Object> MAXIMISED = new HashSet<>();

    private final Window opener;
    /** the windows disabled while this is shown, with the glass panes they had */
    private final Map<Window, Component> blocked = new IdentityHashMap<>();
    /** null while it isn't shown */
    private SecondaryLoop loop = null;

    /** Drops keys typed before the blocked window lost the focus, e.g. Enter twice. */
    private final KeyEventDispatcher keyFilter = e -> isBlocked(
            e.getComponent() instanceof Window ? (Window)e.getComponent()
            : SwingUtilities.getWindowAncestor(e.getComponent()));



    /** @param parent where it's opened from, null for nowhere */
    public ModalFrame(final Component parent, final String title) {
        super(title);
        opener = parent==null || parent instanceof Window ? (Window)parent
                : SwingUtilities.getWindowAncestor(parent);
        if(opener != null) {
            setIconImages(opener.getIconImages());
        }
        getRootPane().registerKeyboardAction(e -> setMaximised(!isMaximised()),
                KeyStroke.getKeyStroke(KeyEvent.VK_F11, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
    }

    /** @return windows of equal kinds open maximised or not like the last one of them */
    protected Object getKind() {
        return getClass();
    }



    /** @return whether the window can't be used, since a modal frame was opened over it */
    public static boolean isBlocked(final Window window) {
        for(final ModalFrame frame : SHOWN) {
            if(frame.blocked.containsKey(window)) {
                return true;
            }
        }
        return false;
    }

    private static void enableBlocked() {
        final boolean elsewhere = KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow() == null;
        for(final ModalFrame frame : SHOWN) {
            for(final Window window : frame.blocked.keySet()) {
                window.setEnabled(elsewhere);
            }
        }
    }

    /** Shows it and waits until it's disposed, on the event dispatch thread. */
    public void showModal() {
        if(!SwingUtilities.isEventDispatchThread()) {
            throw new IllegalStateException("Not on the event dispatch thread");
        }
        if(loop != null) {
            throw new IllegalStateException("Already shown");
        }
        setMaximised(MAXIMISED.contains(getKind()));
        loop = Toolkit.getDefaultToolkit().getSystemEventQueue().createSecondaryLoop();
        for(final Window window : Window.getWindows()) {
            if(window!=this && window.isShowing() && !isBlocked(window) && window instanceof RootPaneContainer
                    && window.getType()!=Type.POPUP) {
                block(window);
            }
        }
        final KeyboardFocusManager focus = KeyboardFocusManager.getCurrentKeyboardFocusManager();
        focus.addKeyEventDispatcher(keyFilter);
        if(SHOWN.isEmpty()) {
            focus.addPropertyChangeListener("activeWindow", ENABLER);
        }
        SHOWN.add(this);
        setVisible(true);
        loop.enter();
    }

    private void block(final Window window) {
        final RootPaneContainer container = (RootPaneContainer)window;
        blocked.put(window, container.getGlassPane());
        final JPanel shield = new JPanel(); //for clicks made before it was disabled, e.g. a double click twice
        shield.setOpaque(false);
        shield.addMouseListener(new MouseAdapter() { });
        shield.addMouseMotionListener(new MouseAdapter() { });
        shield.addMouseWheelListener(new MouseAdapter() { });
        container.setGlassPane(shield);
        shield.setVisible(true);
        window.setEnabled(false);
        window.addWindowListener(RETURNER);
    }

    private void unblock(final Window window, final Component glassPane) {
        window.removeWindowListener(RETURNER);
        window.setEnabled(true);
        final RootPaneContainer container = (RootPaneContainer)window;
        container.getGlassPane().setVisible(false); //else the one put back would be shown
        container.setGlassPane(glassPane);
    }

    /** Closes it, {@link #showModal} returns. */
    @Override
    public void dispose() {
        final boolean shown = loop != null;
        if(shown) {
            if(isMaximised()) {
                MAXIMISED.add(getKind());
            } else {
                MAXIMISED.remove(getKind());
            }
            //before it's gone, else the system would activate another program
            blocked.forEach(this::unblock);
            blocked.clear();
            SHOWN.remove(this);
            final KeyboardFocusManager focus = KeyboardFocusManager.getCurrentKeyboardFocusManager();
            focus.removeKeyEventDispatcher(keyFilter);
            if(SHOWN.isEmpty()) {
                focus.removePropertyChangeListener("activeWindow", ENABLER);
            }
        }
        super.dispose();
        if(shown) {
            if(opener != null) {
                restore(opener);
                opener.toFront();
            }
            loop.exit();
            loop = null;
        }
    }

    /** While it's blocked itself it can't be closed, e.g. by the task bar. */
    @Override
    protected void processWindowEvent(final WindowEvent e) {
        if(e.getID()!=WindowEvent.WINDOW_CLOSING || !isBlocked(this)) {
            super.processWindowEvent(e);
        }
    }

    /** Shows what can be used. */
    private static void comeBack() {
        if(!SHOWN.isEmpty()) {
            final ModalFrame last = SHOWN.get(SHOWN.size() - 1);
            restore(last);
            last.toFront();
        }
    }

    /** Shows the window if it was minimised. */
    private static void restore(final Window window) {
        if(window instanceof Frame && (((Frame)window).getExtendedState() & ICONIFIED) != 0) {
            ((Frame)window).setExtendedState(((Frame)window).getExtendedState() & ~ICONIFIED);
        }
    }



    public boolean isMaximised() {
        return (getExtendedState() & MAXIMIZED_BOTH) == MAXIMIZED_BOTH;
    }

    public void setMaximised(final boolean maximised) {
        setExtendedState(maximised ? getExtendedState() | MAXIMIZED_BOTH : getExtendedState() & ~MAXIMIZED_BOTH);
    }
}
