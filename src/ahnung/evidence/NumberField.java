package ahnung.evidence;

import betterswing.editor.InvalidInputException;
import java.util.regex.Pattern;
import javax.swing.JTextField;



/** For a whole number, refusing those out of the range of a long. */
final class NumberField extends JTextField {

    private static final Pattern NUMBER = Pattern.compile("[+-]?[0-9]+");



    /** @param value null if unknown */
    NumberField(final Long value) {
        super(value!=null ? value.toString() : "", 10);
    }



    /**
     * @param what whose number it is, for the message
     * @return null if nothing is entered
     */
    Long get(final String what) throws InvalidInputException {
        final String text = getText().trim();
        if(text.isEmpty()) {
            return null;
        }
        if(!NUMBER.matcher(text).matches()) {
            throw new InvalidInputException("Invalid number for " + what
                    + ", use a whole number without separators, e.g. 1200 or -3", this, null);
        }
        try {
            return Long.valueOf(text);
        } catch(final NumberFormatException ex) { //too many digits
            throw new InvalidInputException("The number for " + what + " is out of range:\nit must be from "
                    + Long.MIN_VALUE + " to " + Long.MAX_VALUE + ".", this, ex);
        }
    }
}
