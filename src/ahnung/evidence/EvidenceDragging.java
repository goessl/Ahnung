package ahnung.evidence;

import java.awt.Point;
import java.awt.Rectangle;
import java.awt.datatransfer.Clipboard;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.util.Objects;
import java.util.function.BiConsumer;
import javax.swing.DropMode;
import javax.swing.JComponent;
import javax.swing.JList;
import javax.swing.SwingUtilities;
import javax.swing.TransferHandler;



/**
 * Moves evidence in a list by dragging it. Only the row grabbed is moved: if
 * others are selected too they are deselected, so it's seen what is dragged.
 * Where it gets is marked by the list's {@link EvidenceCellRenderer}.
 */
public final class EvidenceDragging extends TransferHandler {

    /** Tells where evidence gets. */
    @FunctionalInterface
    public interface Placing {
        /**
         * @param dragged the evidence dragged
         * @param row the row under the mouse, the number of rows if it's below the last one
         * @param x of the mouse in the list
         * @param y how far down in the row the mouse is, from 0 to 1
         * @return where it gets if it's dropped there, null if it can't be
         */
        DropPlace getPlace(Evidence dragged, int row, int x, double y);
    }

    /** Evidence for this list only: no text, else e.g. the search field would take it. */
    private static final class Dragged implements Transferable {
        private static final DataFlavor FLAVOR = new DataFlavor(
                DataFlavor.javaJVMLocalObjectMimeType + ";class=" + Evidence.class.getName(), "Evidence");
        private final Evidence evidence;

        Dragged(final Evidence evidence) {
            this.evidence = evidence;
        }

        @Override
        public DataFlavor[] getTransferDataFlavors() {
            return new DataFlavor[]{FLAVOR};
        }

        @Override
        public boolean isDataFlavorSupported(final DataFlavor flavor) {
            return FLAVOR.equals(flavor);
        }

        @Override
        public Object getTransferData(final DataFlavor flavor) throws UnsupportedFlavorException {
            if(!isDataFlavorSupported(flavor)) {
                throw new UnsupportedFlavorException(flavor);
            }
            return evidence;
        }
    }



    private final JList<? extends Evidence> list;
    private final EvidenceCellRenderer renderer;
    private final Placing placing;
    private final BiConsumer<Evidence, DropPlace> mover;
    /** copies the selected rows as text, as all lists do */
    private final TransferHandler copying;
    /** null while nothing of the list is dragged */
    private Evidence dragged = null;



    private EvidenceDragging(final JList<? extends Evidence> list, final EvidenceCellRenderer renderer,
                             final Placing placing, final BiConsumer<Evidence, DropPlace> mover)
            throws NullPointerException {
        this.list = list;
        this.renderer = Objects.requireNonNull(renderer);
        this.placing = Objects.requireNonNull(placing);
        this.mover = Objects.requireNonNull(mover);
        copying = list.getTransferHandler();
    }

    /**
     * Lets the rows of a list be dragged.
     *
     * @param renderer the list's renderer
     * @param mover moves the evidence to the place it was dropped at
     */
    public static void install(final JList<? extends Evidence> list, final EvidenceCellRenderer renderer,
                               final Placing placing, final BiConsumer<Evidence, DropPlace> mover)
            throws NullPointerException {
        final EvidenceDragging dragging = new EvidenceDragging(list, renderer, placing, mover);
        list.setTransferHandler(dragging);
        list.setDropMode(DropMode.ON); //the places are finer than those of the list
        list.setDragEnabled(true);
        list.addPropertyChangeListener("dropLocation", e -> {
            if(e.getNewValue() == null) { //left the list, or dropped
                dragging.mark(null);
            }
        });
    }



    private void mark(final DropPlace place) {
        if(!Objects.equals(place, renderer.getDropPlace())) {
            renderer.setDropPlace(place);
            list.repaint();
        }
    }

    /** @return where the evidence dragged gets if it's dropped at the point, null if it can't be */
    private DropPlace getPlace(final Point point) {
        final int rows = list.getModel().getSize();
        if(dragged==null || rows==0) {
            return null;
        }
        final int row = list.locationToIndex(point); //the closest
        final Rectangle cell = list.getCellBounds(row, row);
        final double y = (point.y - cell.y) / (double)cell.height;
        return y<1 ? placing.getPlace(dragged, row, point.x, Math.max(0, y))
                   : placing.getPlace(dragged, rows, point.x, 0);
    }



    @Override
    public int getSourceActions(final JComponent c) {
        return MOVE;
    }

    /** Dragging starts: the row grabbed is the one selected last. */
    @Override
    protected Transferable createTransferable(final JComponent c) {
        final int row = list.getLeadSelectionIndex();
        if(row<0 || row>=list.getModel().getSize()) {
            return null;
        }
        list.setSelectedIndex(row);
        dragged = list.getModel().getElementAt(row);
        return new Dragged(dragged);
    }

    @Override
    protected void exportDone(final JComponent source, final Transferable data, final int action) {
        dragged = null;
        mark(null);
    }

    @Override
    public boolean canImport(final TransferSupport support) {
        if(!support.isDrop()) {
            return false;
        }
        final DropPlace place = getPlace(support.getDropLocation().getDropPoint());
        mark(place);
        return place != null;
    }

    @Override
    public boolean importData(final TransferSupport support) {
        final Evidence moved = dragged;
        final DropPlace place = support.isDrop() ? getPlace(support.getDropLocation().getDropPoint()) : null;
        if(place == null) {
            return false;
        }
        SwingUtilities.invokeLater(() -> mover.accept(moved, place)); //may ask: dragging has to end before
        return true;
    }

    @Override
    public void exportToClipboard(final JComponent c, final Clipboard clipboard, final int action)
            throws IllegalStateException {
        copying.exportToClipboard(c, clipboard, action);
    }
}
