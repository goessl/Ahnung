package ahnung.evidence;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.IntStream;
import javax.swing.AbstractListModel;
import javax.swing.ListModel;
import javax.swing.event.ListDataEvent;
import javax.swing.event.ListDataListener;



/**
 * The rows of an evidence list: the evidence of another list model, and below
 * each expanded document its pages.
 * <p>
 * Documents may be there only for some of their pages, e.g. when searching.
 * Then only these are shown, right away; what was expanded before is as it was
 * when all pages are shown again.
 */
public class EvidenceRows extends AbstractListModel<Evidence> {

    /** Evidence of the source with its rows. */
    private static final class Block {
        final Evidence evidence;
        /** the only pages it's there for, null if it's for all */
        final List<Page> found;
        /** itself and the pages shown */
        final List<Evidence> rows;

        Block(final Evidence evidence, final List<Page> found, final List<Evidence> rows) {
            this.evidence = evidence;
            this.found = found;
            this.rows = rows;
        }
    }



    private final ListModel<? extends Evidence> source;
    private Function<Document, List<Page>> finder = document -> null;
    /** ids of the documents expanded by the user */
    private final Set<String> expanded = new HashSet<>();
    /** ids of the documents collapsed by the user though only some of their pages are shown */
    private final Set<String> collapsed = new HashSet<>();
    /** as in the source */
    private final List<Block> blocks = new ArrayList<>();
    private final List<Evidence> rows = new ArrayList<>();
    /** each row's block */
    private final List<Block> rowBlocks = new ArrayList<>();
    private int documents = 0;



    public EvidenceRows(final ListModel<? extends Evidence> source) throws NullPointerException {
        this.source = Objects.requireNonNull(source);
        source.addListDataListener(new ListDataListener() {
            @Override
            public void intervalAdded(final ListDataEvent e) {
                replace(e.getIndex0(), 0, e.getIndex1() - e.getIndex0() + 1);
            }
            @Override
            public void intervalRemoved(final ListDataEvent e) {
                replace(e.getIndex0(), e.getIndex1() - e.getIndex0() + 1, 0);
            }
            @Override
            public void contentsChanged(final ListDataEvent e) {
                if(e.getIndex0() < 0) { //unknown what changed
                    refresh();
                    return;
                }
                for(int i=e.getIndex0(); i<=e.getIndex1(); ++i) {
                    replace(i, 1, 1);
                }
            }
        });
        replace(0, 0, source.getSize());
    }



    private Block block(final Evidence evidence) {
        final List<Page> found = evidence instanceof Document ? finder.apply((Document)evidence) : null;
        final List<Evidence> shown = new ArrayList<>();
        shown.add(evidence);
        if(evidence instanceof Document && isExpanded(evidence.getId(), found)) {
            shown.addAll(found!=null ? found : evidence.getPages());
        }
        return new Block(evidence, found, shown);
    }

    private boolean isExpanded(final String id, final List<Page> found) {
        return found!=null ? !collapsed.contains(id) : expanded.contains(id);
    }

    /** @return index of the first row of the block */
    private int start(final int block) {
        int start = 0;
        for(int i=0; i<block; ++i) {
            start += blocks.get(i).rows.size();
        }
        return start;
    }

    /**
     * Shows blocks anew.
     *
     * @param index of the first one
     * @param before how many there were from there
     * @param after how many there are now in the source
     */
    private void replace(final int index, final int before, final int after) {
        final int start = start(index), oldRows = start(index + before) - start;
        final List<Block> old = blocks.subList(index, index + before);
        documents -= countDocuments(old);
        old.clear();
        final List<Evidence> now = new ArrayList<>();
        final List<Block> nowBlocks = new ArrayList<>();
        for(int i=index; i<index+after; ++i) {
            final Block block = block(source.getElementAt(i));
            blocks.add(i, block);
            now.addAll(block.rows);
            nowBlocks.addAll(Collections.nCopies(block.rows.size(), block));
        }
        documents += countDocuments(blocks.subList(index, index + after));
        rows.subList(start, start + oldRows).clear();
        rows.addAll(start, now);
        rowBlocks.subList(start, start + oldRows).clear();
        rowBlocks.addAll(start, nowBlocks);

        final int same = Math.min(oldRows, now.size());
        if(same > 0) {
            fireContentsChanged(this, start, start + same - 1);
        }
        if(now.size() > same) {
            fireIntervalAdded(this, start + same, start + now.size() - 1);
        } else if(oldRows > same) {
            fireIntervalRemoved(this, start + same, start + oldRows - 1);
        }
    }

    private static int countDocuments(final List<Block> blocks) {
        return (int)blocks.stream().filter(block -> block.evidence instanceof Document).count();
    }

    /** Collapses all documents, also for good those not shown now. */
    public void collapseAll() {
        expanded.clear();
        collapsed.clear();
        refresh();
    }

    /** Looks anew for which pages the documents are there. */
    public void refresh() {
        replace(0, blocks.size(), source.getSize());
    }

    /**
     * @param finder gives the only pages a document is there for, null if
     *        it's for all of them
     */
    public void setFinder(final Function<Document, List<Page>> finder) throws NullPointerException {
        this.finder = Objects.requireNonNull(finder);
        collapsed.clear();
        refresh();
    }



    /** @return whether there is a document that could be expanded */
    public boolean hasDocuments() {
        return documents > 0;
    }

    /** @return the document of the page in the row, null if it's no page of a document */
    public Document getDocument(final int row) throws IndexOutOfBoundsException {
        final Evidence evidence = rowBlocks.get(row).evidence;
        return evidence!=rows.get(row) ? (Document)evidence : null;
    }

    /** @return whether the row is a document with its pages shown below */
    public boolean isExpanded(final int row) throws IndexOutOfBoundsException {
        final Block block = rowBlocks.get(row);
        return rows.get(row) instanceof Document && isExpanded(block.evidence.getId(), block.found);
    }

    /** @return how many pages the document in the row is there for, -1 if it's for all */
    public int getFoundCount(final int row) throws IndexOutOfBoundsException {
        final List<Page> found = rowBlocks.get(row).found;
        return found!=null ? found.size() : -1;
    }

    /**
     * Shows or hides the pages of a document.
     *
     * @param documentId id of the document, other ids are ignored
     */
    public void setExpanded(final String documentId, final boolean expand) {
        for(int i=0; i<blocks.size(); ++i) {
            final Block block = blocks.get(i);
            if(block.evidence.getId().equals(documentId) && block.evidence instanceof Document
                    && isExpanded(documentId, block.found) != expand) {
                final Set<String> toggled = block.found!=null ? collapsed : expanded;
                if(!toggled.remove(documentId)) {
                    toggled.add(documentId);
                }
                replace(i, 1, 1);
            }
        }
    }

    /**
     * Where evidence dragged over a row gets. A page gets into a document if
     * it's dropped on it, as its last page, or among its pages; else on its
     * own. A document gets before or after what is on its own.
     *
     * @param dragged a page or document of the source
     * @param row the row it's over, the number of rows if it's below the last one
     * @param y how far down in the row, from 0 to 1
     * @param outdented whether it's left of where pages of documents are:
     *        below the last page of a document it gets after the document then
     * @param all whether all evidence and pages are there; else what is in
     *        between isn't known, and pages can only be dropped on documents
     * @return null if it can't be dropped there
     */
    public DropPlace getDropPlace(final Evidence dragged, final int row, final double y,
                                  final boolean outdented, final boolean all)
            throws NullPointerException, IndexOutOfBoundsException {
        if(row == rows.size()) {
            return all && row>0 ? new DropPlace(null, blocks.size(), row - 1, DropPlace.Mark.BELOW) : null;
        }
        final Block block = rowBlocks.get(row);
        final int index = blocks.indexOf(block), start = start(index), last = start + block.rows.size() - 1;
        if(dragged instanceof Document) {
            final boolean before = row - start + y < block.rows.size() / 2.0;
            return !all ? null : before ? new DropPlace(null, index, start, DropPlace.Mark.ABOVE)
                                        : new DropPlace(null, index + 1, last, DropPlace.Mark.BELOW);
        }
        final String id = block.evidence.getId();
        if(row > start) { //a page of a document
            return !all ? null : outdented && row==last && y>=0.5
                    ? new DropPlace(null, index + 1, row, DropPlace.Mark.BELOW)
                    : DropPlace.beside(id, row - start - 1, row, y);
        }
        if(block.evidence instanceof Document && (!all || y>=0.25 && y<0.75)) {
            return new DropPlace(id, block.evidence.getPages().size(), row, DropPlace.Mark.AROUND);
        }
        return !all ? null : last>start && y>=0.5 ? new DropPlace(id, 0, row, DropPlace.Mark.BELOW)
                                                  : DropPlace.beside(null, index, row, y);
    }

    /** @return the row of the evidence or page, -1 if it isn't shown */
    public int indexOf(final String id) {
        for(int i=0; i<rows.size(); ++i) {
            if(rows.get(i).getId().equals(id)) {
                return i;
            }
        }
        return -1;
    }

    /** @return the rows of the evidence and pages with these ids, ascending; those not shown are left out */
    public int[] indicesOf(final Collection<String> ids) {
        final Set<String> wanted = new HashSet<>(ids);
        return IntStream.range(0, rows.size()).filter(row -> wanted.contains(rows.get(row).getId())).toArray();
    }



    @Override
    public int getSize() {
        return rows.size();
    }

    @Override
    public Evidence getElementAt(final int row) {
        return rows.get(row);
    }
}
