package ahnung;

import java.awt.event.MouseEvent;
import javax.swing.JList;



/** What a JList lacks. */
public final class Lists {
    private Lists() { }



    /** @return the row at the mouse, -1 if there is none: below the rows JList says the last one */
    public static int rowAt(final JList<?> list, final MouseEvent e) {
        final int row = list.locationToIndex(e.getPoint());
        return row>=0 && list.getCellBounds(row, row).contains(e.getPoint()) ? row : -1;
    }
}
