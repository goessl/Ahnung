package ahnung;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSplitPane;
import javax.swing.plaf.basic.BasicSplitPaneUI;



/**
 * A panel at the side of another component: it has a title, is as wide as the
 * user drags the divider between them, and is hidden with the button beside
 * its title. If nothing else shows it again, a narrow strip with a button for
 * that stays.
 */
public final class SidePanel extends JPanel {

    private static final int MIN_WIDTH = 120;

    private final JButton btHide = Buttons.small("×", "Hide");
    private final JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT) {
        /** A new look and feel makes a new divider. */
        @Override
        public void updateUI() {
            super.updateUI();
            updateDivider(this);
        }
    };
    /** shown instead of the panel, null if there is none */
    private JComponent strip = null;
    /** as last seen */
    private int width;
    private Runnable listener = () -> { };



    /**
     * It's put beside something with {@link #leftOf} or {@link #rightOf}.
     *
     * @param title it may change
     * @param width to start with
     * @param controls buttons beside the title
     */
    public SidePanel(final JLabel title, final JComponent content, final int width, final JButton... controls) {
        super(new BorderLayout(0, 4));
        this.width = width;
        final JPanel pControls = new JPanel(new FlowLayout(FlowLayout.TRAILING, 2, 0));
        for(final JButton control : controls) {
            pControls.add(control);
        }
        pControls.add(btHide);
        btHide.addActionListener(e -> setShown(false));
        final JPanel pTitle = new JPanel(new BorderLayout(4, 0));
        pTitle.setBorder(BorderFactory.createEmptyBorder(3, 4, 0, 0));
        pTitle.add(title, BorderLayout.CENTER);
        pTitle.add(pControls, BorderLayout.EAST);
        add(pTitle, BorderLayout.NORTH);
        add(content, BorderLayout.CENTER);
    }



    /** The title doesn't keep it from being made narrower. */
    @Override
    public Dimension getMinimumSize() {
        return new Dimension(MIN_WIDTH, super.getMinimumSize().height);
    }

    /** As high as what it's beside. */
    @Override
    public Dimension getPreferredSize() {
        return new Dimension(width, 0);
    }

    /** There is no divider beside a hidden panel. */
    private void updateDivider(final JSplitPane split) {
        if(split.getUI() instanceof BasicSplitPaneUI) {
            ((BasicSplitPaneUI)split.getUI()).getDivider().setVisible(isShown());
        }
    }

    private JComponent beside(final JComponent main, final boolean left) {
        final JPanel pMain = new JPanel(new BorderLayout()) {
            /** Gets what's left: wanting more would make the split pane shrink both. */
            @Override
            public Dimension getPreferredSize() {
                return new Dimension(0, 0);
            }
        };
        pMain.add(main, BorderLayout.CENTER);
        split.setLeftComponent(left ? this : pMain);
        split.setRightComponent(left ? pMain : this);
        split.setResizeWeight(left ? 0 : 1); //it keeps its width
        split.setBorder(BorderFactory.createEmptyBorder()); //with null a new look and feel would set its own
        return split;
    }

    /** @return both, the panel at the left */
    public JComponent leftOf(final JComponent main) {
        return beside(main, true);
    }

    /** @return both, the panel at the right */
    public JComponent rightOf(final JComponent main) {
        return beside(main, false);
    }

    /**
     * @param show tool tip of the button in the strip that stays when it's
     *        hidden
     * @return both, the panel at the left
     */
    public JComponent leftOf(final JComponent main, final String show) {
        final JButton btShow = Buttons.small("»", show);
        btShow.addActionListener(e -> setShown(true));
        btHide.setText("«");
        final JPanel pStrip = new JPanel(new BorderLayout());
        pStrip.setBorder(BorderFactory.createEmptyBorder(3, 0, 0, 4));
        pStrip.add(btShow, BorderLayout.NORTH);
        pStrip.setVisible(false);
        strip = pStrip;
        final JPanel both = new JPanel(new BorderLayout());
        both.add(strip, BorderLayout.WEST);
        both.add(beside(main, true), BorderLayout.CENTER);
        return both;
    }



    /** @param listener called when it's shown or hidden */
    public void setListener(final Runnable listener) {
        this.listener = listener!=null ? listener : () -> { };
    }

    public boolean isShown() {
        return isVisible();
    }

    /** Shows it as wide as it was, or hides it. */
    public void setShown(final boolean shown) {
        if(shown == isShown()) {
            return;
        }
        if(!shown) {
            width = getShownWidth();
        }
        setVisible(shown);
        updateDivider(split);
        if(strip != null) {
            strip.setVisible(!shown);
        }
        split.resetToPreferredSizes();
        split.revalidate();
        listener.run();
    }

    /** @return its width, if it's hidden that it would be shown with */
    public int getShownWidth() {
        return isShown() && getWidth()>0 ? getWidth() : width;
    }
}
