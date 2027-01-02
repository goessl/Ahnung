package ahnung;

import java.awt.Component;
import java.util.function.BiFunction;
import java.util.function.Function;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JList;
import javax.swing.border.Border;



/**
 * Shows the items of a list or combo box as text.
 *
 * @param <T> class of the items
 */
public final class TextRenderer<T> extends DefaultListCellRenderer {

    private static final Border SPACE = BorderFactory.createEmptyBorder(3, 4, 3, 4);

    private final BiFunction<T, Boolean, String> text;
    /** null for the usual one */
    private final Border border;



    private TextRenderer(final BiFunction<T, Boolean, String> text, final Border border) {
        this.text = text;
        this.border = border;
    }

    /** @param text the line of an item; a combo box without choice asks for that of null */
    public TextRenderer(final Function<T, String> text) {
        this((item, selected) -> text.apply(item), null);
    }

    /**
     * With space around each item, for some lines each.
     *
     * @param html the lines of an item, given whether it's selected: they
     *        have no colours of their own then
     */
    public static <T> TextRenderer<T> ofLines(final BiFunction<T, Boolean, String> html) {
        return new TextRenderer<>(html, SPACE);
    }



    @Override
    @SuppressWarnings("unchecked")
    public Component getListCellRendererComponent(final JList<?> list, final Object value,
            final int index, final boolean selected, final boolean focused) {
        super.getListCellRendererComponent(list, text.apply((T)value, selected), index, selected, focused);
        if(border != null) {
            setBorder(border);
        }
        return this;
    }
}
