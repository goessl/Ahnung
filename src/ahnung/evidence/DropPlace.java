package ahnung.evidence;

import java.util.Objects;



/**
 * Where evidence dragged in a list gets when it's dropped, and how the list
 * shows this: a line above or below a row, or a frame around the document it
 * gets into.
 * <p>
 * Immutable.
 */
public final class DropPlace {

    /** Where the row is marked. */
    enum Mark { ABOVE, BELOW, AROUND }



    private final String documentId;
    private final int index;
    private final int row;
    private final Mark mark;



    /**
     * @param documentId id of the document it gets into, null for the list
     * @param index before which one there it gets, counted as they are while
     *        it's dragged; their number to be the last
     * @param row the row marked
     */
    DropPlace(final String documentId, final int index, final int row, final Mark mark)
            throws NullPointerException {
        this.documentId = documentId;
        this.index = index;
        this.row = row;
        this.mark = Objects.requireNonNull(mark);
    }

    /**
     * Before or after a row, whichever is closer.
     *
     * @param documentId id of the document the row is in, null for the list
     * @param index of the row's evidence there
     * @param y how far down in the row the mouse is, from 0 to 1
     */
    static DropPlace beside(final String documentId, final int index, final int row, final double y) {
        return y<0.5 ? new DropPlace(documentId, index, row, Mark.ABOVE)
                     : new DropPlace(documentId, index + 1, row, Mark.BELOW);
    }



    /** @return id of the document it gets into, null if it's on its own in the list */
    public String getDocumentId() {
        return documentId;
    }

    /**
     * @return before which one in the document or list it gets, counted as
     *         they are before it's moved; their number to be the last
     */
    public int getIndex() {
        return index;
    }

    int getRow() {
        return row;
    }

    Mark getMark() {
        return mark;
    }



    @Override
    public int hashCode() {
        return Objects.hash(documentId, index, row, mark);
    }

    @Override
    public boolean equals(final Object obj) {
        if(!(obj instanceof DropPlace)) {
            return false;
        }
        final DropPlace other = (DropPlace)obj;
        return Objects.equals(documentId, other.documentId) && index==other.index
                && row==other.row && mark==other.mark;
    }

    @Override
    public String toString() {
        return (documentId!=null ? documentId + " " : "") + index + " " + mark + " " + row;
    }
}
