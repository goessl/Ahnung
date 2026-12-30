package ahnung.evidence;

import ahnung.ink.InkLayer;
import java.awt.Insets;
import javax.swing.JButton;



/** ✒ beside a value: marks the ink stating it, blue if there is some. */
final class InkButton extends JButton {

    private final String attribute;
    private final boolean taking;



    /**
     * @param taking whether the value can take ink marked for another one
     * @param edit what a click does
     */
    InkButton(final String attribute, final boolean taking, final Runnable edit) {
        super("✒");
        this.attribute = attribute;
        this.taking = taking;
        setMargin(new Insets(1, 4, 1, 4));
        setFocusable(false); //the focus stays where the value is typed
        addActionListener(e -> edit.run());
        showMarked(false, false);
    }



    /**
     * @param possible whether there is an image to mark ink on
     * @param marked whether the value has ink
     */
    void showMarked(final boolean possible, final boolean marked) {
        setEnabled(possible);
        setForeground(marked ? InkLayer.COLOR : null);
        setToolTipText(!possible ? "Ink can only be marked on an image"
                : "<html>Mark the ink of " + Describer.escape(attribute) + " on the image" + (marked ? " (marked: blue)" : "")
                + (taking ? "<br>If the word is marked for another value: Ctrl+click it on the image" : "") + "</html>");
    }
}
