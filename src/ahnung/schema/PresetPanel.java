package ahnung.schema;

import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.colorchooser.AbstractColorChooserPanel;



/** The colours of every {@link ColorScheme} as a page of a colour chooser. */
final class PresetPanel extends AbstractColorChooserPanel {

    @Override
    protected void buildChooser() {
        setLayout(new GridBagLayout());
        final GridBagConstraints c = new GridBagConstraints();
        c.anchor = GridBagConstraints.LINE_START;
        c.insets = new Insets(1, 4, 1, 8);
        for(final ColorScheme scheme : ColorScheme.values()) {
            ++c.gridy;
            c.gridx = 0;
            add(new JLabel(scheme.toString()), c);
            final JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 1, 0));
            for(int i=0; i<scheme.size(); ++i) {
                row.add(button(scheme, i));
            }
            c.gridx = 1;
            add(row, c);
        }
    }

    private JButton button(final ColorScheme scheme, final int index) {
        final Color color = scheme.get(index);
        final JButton button = new JButton(new ColorIcon(20, 16, color));
        button.setMargin(new Insets(1, 1, 1, 1));
        button.setToolTipText((scheme==ColorScheme.MATPLOTLIB ? "C" + index + "  " : "") + TypeColors.toText(color));
        button.addActionListener(e -> getColorSelectionModel().setSelectedColor(color));
        return button;
    }

    /** Nothing: it doesn't show which colour is chosen. */
    @Override
    public void updateChooser() { }

    @Override
    public String getDisplayName() {
        return "Presets";
    }

    @Override
    public Icon getSmallDisplayIcon() {
        return null;
    }

    @Override
    public Icon getLargeDisplayIcon() {
        return null;
    }
}
