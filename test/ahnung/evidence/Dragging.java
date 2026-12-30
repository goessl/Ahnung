package ahnung.evidence;

import java.awt.Point;
import java.awt.Rectangle;
import java.awt.dnd.DnDConstants;
import java.awt.dnd.DropTarget;
import java.awt.dnd.DropTargetDragEvent;
import java.awt.dnd.DropTargetDropEvent;
import javax.swing.JList;
import static org.junit.Assert.*;



/** Drags rows of lists without a mouse: the lists get the same events. */
public final class Dragging {

    private Dragging() { }

    /**
     * To call on the event thread. What was dropped is moved after its
     * current event.
     *
     * @param row the row grabbed
     * @param to the row it's dropped on, the number of rows for below the last one
     * @param x where on this row
     * @param y how far down in this row, from 0 to 1
     * @return where the list showed that it gets, null if it can't be dropped there
     */
    public static DropPlace drag(final JList<?> list, final int row, final int to, final int x, final double y) {
        final EvidenceDragging dragging = (EvidenceDragging)list.getTransferHandler();
        final EvidenceCellRenderer renderer = (EvidenceCellRenderer)list.getCellRenderer();
        list.addSelectionInterval(row, row); //as pressing the button does if it's selected
        assertNotNull(dragging.createTransferable(list));
        assertArrayEquals("only what is dragged", new int[]{row}, list.getSelectedIndices());

        final Rectangle first = list.getCellBounds(0, 0);
        final Point point = new Point(x, (int)Math.round((to + y) * first.height));
        final DropTarget target = list.getDropTarget();
        target.dragEnter(new DropTargetDragEvent(target.getDropTargetContext(), new Point(x, 0),
                DnDConstants.ACTION_MOVE, DnDConstants.ACTION_MOVE));
        target.dragOver(new DropTargetDragEvent(target.getDropTargetContext(), point,
                DnDConstants.ACTION_MOVE, DnDConstants.ACTION_MOVE));
        final DropPlace shown = renderer.getDropPlace();
        target.drop(new DropTargetDropEvent(target.getDropTargetContext(), point,
                DnDConstants.ACTION_MOVE, DnDConstants.ACTION_MOVE));
        assertNull("no longer shown", renderer.getDropPlace());
        dragging.exportDone(list, null, shown!=null ? DnDConstants.ACTION_MOVE : DnDConstants.ACTION_NONE);
        return shown;
    }
}
