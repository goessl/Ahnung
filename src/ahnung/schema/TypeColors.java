package ahnung.schema;

import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.JColorChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.colorchooser.AbstractColorChooserPanel;



/**
 * The colours of the object types' boxes in the graph: the one chosen for the
 * type, see {@link Type#getColor}, else an automatic one by its position in
 * the schema.
 */
public final class TypeColors {
    private TypeColors() { }

    /** the automatic colours */
    static final ColorScheme AUTOMATIC = ColorScheme.PASTEL;



    /** @return a colour for each object type of the schema */
    public static Map<String, Color> of(final Schema schema) {
        final Map<String, Color> colors = new HashMap<>();
        final List<Type> types = schema.getObjectTypes();
        for(int i=0; i<types.size(); ++i) {
            final Color color = types.get(i).getColor();
            colors.put(types.get(i).getName(), color!=null ? color : automatic(i));
        }
        return colors;
    }

    /** @return the colour for the type at the index in the schema if none was chosen */
    static Color automatic(final int index) {
        return AUTOMATIC.get(index);
    }

    /** @return the colour of a type the schema hasn't got, always the same for its name */
    public static Color ofUnknown(final String typeName) {
        return Color.getHSBColor((typeName.hashCode() & 0xFFFF) / 65536f, 0.18f, 0.93f);
    }

    /** @return as written in the schema, e.g. "#F0B2F7" */
    static String toText(final Color color) {
        return String.format("#%06X", color.getRGB() & 0xFFFFFF);
    }

    /** @return whether text on the colour should be light */
    public static boolean isDark(final Color color) {
        return 0.299*color.getRed() + 0.587*color.getGreen() + 0.114*color.getBlue() < 128;
    }

    /** @return from 1 for the same up to 21 for black on white; text needs 3 at least */
    public static double contrast(final Color a, final Color b) {
        final double la = luminance(a), lb = luminance(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }

    /** As the Web Content Accessibility Guidelines define it. */
    private static double luminance(final Color color) {
        final double[] weights = {0.2126, 0.7152, 0.0722};
        final float[] rgb = color.getRGBColorComponents(null);
        double sum = 0;
        for(int i=0; i<rgb.length; ++i) {
            sum += weights[i] * (rgb[i] <= 0.03928 ? rgb[i] / 12.92 : Math.pow((rgb[i] + 0.055) / 1.055, 2.4));
        }
        return sum;
    }

    /**
     * Lets the user choose the colour of a type.
     *
     * @param color the colour it has
     * @param chosen called with the new colour, null for the automatic one;
     *        not called if cancelled
     */
    public static void choose(final Component parent, final String typeName, final Color color,
            final Consumer<Color> chosen) {
        final JColorChooser chooser = chooser(typeName, color);
        final Object[] options = {"OK", "Automatic", "Cancel"};
        final int answer = JOptionPane.showOptionDialog(parent, chooser, "Colour of " + typeName,
                JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE, null, options, options[0]);
        if(answer == 0) {
            chosen.accept(opaque(chooser.getColor()));
        } else if(answer == 1) {
            chosen.accept(null);
        }
    }

    /** @return a chooser showing the type's name on the colour, as the graph does */
    static JColorChooser chooser(final String typeName, final Color color) {
        final JColorChooser chooser = new JColorChooser(color);
        final List<AbstractColorChooserPanel> pages = new ArrayList<>();
        pages.add(new PresetPanel());
        pages.addAll(Arrays.asList(chooser.getChooserPanels()));
        chooser.setChooserPanels(pages.toArray(new AbstractColorChooserPanel[0]));
        final JLabel lPreview = new JLabel(typeName, JLabel.CENTER);
        lPreview.setFont(lPreview.getFont().deriveFont(Font.BOLD));
        lPreview.setOpaque(true);
        lPreview.setBorder(BorderFactory.createLineBorder(new Color(150, 150, 150)));
        lPreview.setPreferredSize(new Dimension(200, 30));
        final Runnable update = () -> {
            lPreview.setBackground(opaque(chooser.getColor()));
            lPreview.setForeground(isDark(chooser.getColor()) ? Color.WHITE : Color.BLACK);
        };
        update.run();
        chooser.getSelectionModel().addChangeListener(e -> update.run());
        final JPanel preview = new JPanel(); //the chooser sets the preview's foreground: not the label's
        preview.add(lPreview);
        chooser.setPreviewPanel(preview);
        return chooser;
    }

    /** @return the colour without the transparency the chooser offers, nullable */
    static Color opaque(final Color color) {
        return color!=null ? new Color(color.getRGB()) : null;
    }
}
