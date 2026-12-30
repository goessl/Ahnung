package ahnung.evidence;

import betterswing.blobs.ImmutableFileBlob;
import betterswing.collections.lists.ArrayListModel;
import java.awt.Component;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import javax.swing.JList;
import javax.swing.event.ListDataEvent;
import javax.swing.event.ListDataListener;
import org.junit.Test;
import static org.junit.Assert.*;



public class EvidenceRowsTest {

    private static final Page A = page("a"), B = page("b"), P1 = page("p1"), P2 = page("p2"), P3 = page("p3");
    private static final Document BOOK = book("book", P1, P2, P3);

    private final ArrayListModel<Evidence> source = new ArrayListModel<>(Arrays.asList(A, BOOK, B));
    private final EvidenceRows rows = new EvidenceRows(source);
    /** what somebody knowing only the events shows */
    private final List<Evidence> told = new ArrayList<>(shown());

    public EvidenceRowsTest() {
        rows.addListDataListener(new ListDataListener() {
            @Override
            public void intervalAdded(final ListDataEvent e) {
                for(int i=e.getIndex0(); i<=e.getIndex1(); ++i) {
                    told.add(i, rows.getElementAt(i));
                }
            }
            @Override
            public void intervalRemoved(final ListDataEvent e) {
                told.subList(e.getIndex0(), e.getIndex1() + 1).clear();
            }
            @Override
            public void contentsChanged(final ListDataEvent e) {
                for(int i=e.getIndex0(); i<=e.getIndex1(); ++i) {
                    told.set(i, rows.getElementAt(i));
                }
            }
        });
    }



    private static Page page(final String name) {
        return new Page(new ImmutableFileBlob(name, new byte[]{1})).withId(name);
    }

    private static Document book(final String id, final Page... pages) {
        return Titles.document(id, Arrays.asList(pages)).withId(id);
    }

    private List<Evidence> shown() {
        final List<Evidence> shown = new ArrayList<>();
        for(int i=0; i<rows.getSize(); ++i) {
            shown.add(rows.getElementAt(i));
        }
        return shown;
    }

    private void assertShown(final Evidence... expected) {
        assertEquals(Arrays.asList(expected), shown());
        assertEquals("told", Arrays.asList(expected), told);
    }



    /** Another database has other documents with the same ids. */
    @Test
    public void allAreCollapsedForAnotherDatabase() {
        final Page p1 = page("p1"), p2 = page("p2");
        final Document one = book("1", p1), two = book("1", p2);
        source.clear();
        source.add(one);
        rows.setExpanded("1", true);
        assertShown(one, p1);
        source.clear();
        source.add(two);
        rows.collapseAll();
        assertShown(two);
    }

    @Test
    public void pagesAreBelowTheirExpandedDocument() {
        assertShown(A, BOOK, B);
        assertTrue(rows.hasDocuments());
        assertFalse(rows.isExpanded(1));
        rows.setExpanded("book", true);
        rows.setExpanded("a", true); //no document
        assertShown(A, BOOK, P1, P2, P3, B);
        assertTrue(rows.isExpanded(1));
        assertFalse("a page", rows.isExpanded(2));
        assertNull(rows.getDocument(0));
        assertNull(rows.getDocument(1));
        assertSame(BOOK, rows.getDocument(4));
        assertNull(rows.getDocument(5));
        assertEquals(3, rows.indexOf("p2"));
        assertEquals(-1, rows.indexOf("p9"));
        assertArrayEquals(new int[]{0, 4}, rows.indicesOf(Arrays.asList("p3", "p9", "a")));
        rows.setExpanded("book", false);
        assertShown(A, BOOK, B);

        source.remove(1);
        assertFalse(rows.hasDocuments());
        assertShown(A, B);
    }

    @Test
    public void changesOfTheSourceAreFollowed() {
        rows.setExpanded("book", true);
        final Document less = BOOK.withPages(Arrays.asList(P3, P1));
        source.set(1, less);
        assertShown(A, less, P3, P1, B);
        source.set(1, BOOK);
        assertShown(A, BOOK, P1, P2, P3, B);
        source.set(1, P2);
        assertShown(A, P2, B);
        source.set(1, BOOK);
        assertShown(A, BOOK, P1, P2, P3, B); //as it was
        source.add(0, book("other", page("x")));
        source.remove(1);
        assertShown(source.get(0), BOOK, P1, P2, P3, B);
        source.clear();
        assertShown();
    }

    @Test
    public void onlyTheFoundPagesAreShown() {
        final Document other = book("other", page("x"), page("y"));
        source.add(other);
        rows.setExpanded("other", true);
        rows.setFinder(document -> document.getId().equals("book") ? Collections.singletonList(P2) : null);
        assertShown(A, BOOK, P2, B, other, other.getPages().get(0), other.getPages().get(1));
        assertTrue("right away", rows.isExpanded(1));
        assertEquals(1, rows.getFoundCount(1));
        assertEquals(-1, rows.getFoundCount(4));
        rows.setExpanded("book", false);
        assertShown(A, BOOK, B, other, other.getPages().get(0), other.getPages().get(1));
        rows.setExpanded("book", true);
        assertShown(A, BOOK, P2, B, other, other.getPages().get(0), other.getPages().get(1));

        rows.setExpanded("other", false);
        rows.setFinder(document -> null);
        assertShown(A, BOOK, B, other); //expanding by the search doesn't last
    }

    /** Whatever happens, who follows the events knows what is shown. */
    @Test
    public void eventsTellEverything() {
        final Random random = new Random(5);
        for(int i=0; i<2000; ++i) {
            final int index = source.isEmpty() ? 0 : random.nextInt(source.size());
            final List<Page> pages = new ArrayList<>();
            for(int p=random.nextInt(4); p>0; --p) {
                pages.add(page(i + "-" + p));
            }
            final Evidence evidence = random.nextInt(3)==0 ? page("" + i)
                    : new Document(pages).withId("d" + random.nextInt(4));
            switch(random.nextInt(source.size()>8 ? 5 : 4)) {
                case 0: source.add(index, evidence); break;
                case 1: rows.setExpanded("d" + random.nextInt(4), random.nextBoolean()); break;
                case 2: if(!source.isEmpty()) { source.set(index, evidence); } break;
                case 3: if(random.nextInt(5) == 0) {
                    final int found = random.nextInt(3);
                    rows.setFinder(document -> found==0 || document.getPages().size()<found ? null
                            : document.getPages().subList(0, found));
                } break;
                default: source.remove(index);
            }
            assertEquals(shown(), told);
        }
    }

    /** @return where p1, or the book, gets if it's dropped on the row at 0.1, 0.4, 0.6, 0.9 */
    private String places(final Evidence dragged, final int row, final boolean outdented, final boolean all) {
        final List<String> places = new ArrayList<>();
        for(final double y : new double[]{0.1, 0.4, 0.6, 0.9}) {
            places.add(String.valueOf(rows.getDropPlace(dragged, row, y, outdented, all)));
        }
        return String.join(", ", places);
    }

    @Test
    public void pagesAreDroppedInAndBesideDocuments() {
        assertEquals("0 ABOVE 0, 0 ABOVE 0, 1 BELOW 0, 1 BELOW 0", places(P1, 0, false, true));
        assertEquals("1 ABOVE 1, book 3 AROUND 1, book 3 AROUND 1, 2 BELOW 1", places(P1, 1, false, true));
        assertEquals("3 BELOW 2", rows.getDropPlace(P1, 3, 0, false, true).toString());

        rows.setExpanded("book", true);
        assertEquals("1 ABOVE 1, book 3 AROUND 1, book 3 AROUND 1, book 0 BELOW 1", places(A, 1, false, true));
        assertEquals("book 0 ABOVE 2, book 0 ABOVE 2, book 1 BELOW 2, book 1 BELOW 2", places(A, 2, false, true));
        assertEquals("book 0 ABOVE 2, book 0 ABOVE 2, book 1 BELOW 2, book 1 BELOW 2", places(A, 2, true, true));
        assertEquals("book 2 ABOVE 4, book 2 ABOVE 4, book 3 BELOW 4, book 3 BELOW 4", places(P1, 4, false, true));
        assertEquals("after the document", "book 2 ABOVE 4, book 2 ABOVE 4, 2 BELOW 4, 2 BELOW 4",
                places(P1, 4, true, true));
        assertEquals("2 ABOVE 5, 2 ABOVE 5, 3 BELOW 5, 3 BELOW 5", places(P1, 5, false, true));
        assertEquals("3 BELOW 5", rows.getDropPlace(P1, 6, 0, false, true).toString());

        final Document empty = book("empty");
        source.add(empty);
        rows.setExpanded("empty", true);
        assertEquals("3 ABOVE 6, empty 0 AROUND 6, empty 0 AROUND 6, 4 BELOW 6", places(P1, 6, false, true));
    }

    @Test
    public void documentsAreDroppedBesideOthers() {
        final Document other = book("other", page("x"));
        source.add(other);
        rows.setExpanded("book", true);
        assertEquals("0 ABOVE 0, 0 ABOVE 0, 1 BELOW 0, 1 BELOW 0", places(other, 0, false, true));
        assertEquals("1 ABOVE 1, 1 ABOVE 1, 1 ABOVE 1, 1 ABOVE 1", places(other, 1, false, true));
        assertEquals("1 ABOVE 1, 1 ABOVE 1, 1 ABOVE 1, 1 ABOVE 1", places(other, 2, false, true));
        assertEquals("2 BELOW 4, 2 BELOW 4, 2 BELOW 4, 2 BELOW 4", places(other, 3, false, true));
        assertEquals("3 ABOVE 6, 3 ABOVE 6, 4 BELOW 6, 4 BELOW 6", places(BOOK, 6, false, true));
        assertEquals("4 BELOW 6", rows.getDropPlace(BOOK, 7, 0, false, true).toString());
    }

    /** What is in between isn't shown, but the end of a document is known. */
    @Test
    public void onlyOnDocumentsIsDroppedIfNotAllIsShown() {
        rows.setFinder(document -> Collections.singletonList(P2));
        assertShown(A, BOOK, P2, B);
        assertEquals("book 3 AROUND 1, book 3 AROUND 1, book 3 AROUND 1, book 3 AROUND 1", places(A, 1, false, false));
        for(final int row : new int[]{0, 2, 3}) {
            assertEquals("null, null, null, null", places(A, row, true, false));
        }
        assertNull(rows.getDropPlace(A, 4, 0, false, false));
        assertEquals("null, null, null, null", places(BOOK, 0, false, false));
        assertEquals("null, null, null, null", places(book("other"), 1, false, false));
    }

    private static String text(final Component component) {
        final StringBuilder text = new StringBuilder();
        if(component instanceof javax.swing.JLabel && component.isVisible()) {
            final String label = ((javax.swing.JLabel)component).getText();
            text.append(label!=null && !label.isEmpty() ? label + "|" : "");
        } else if(component instanceof java.awt.Container) {
            for(final Component child : ((java.awt.Container)component).getComponents()) {
                text.append(text(child));
            }
        }
        return text.toString();
    }

    /** @return how many of the lines shown have the sign of a note */
    private static int signs(final Component component) {
        int signs = 0;
        if(component instanceof javax.swing.JLabel && component.isVisible()) {
            signs = ((javax.swing.JLabel)component).getIcon()==EvidenceCellRenderer.NOTE ? 1 : 0;
        } else if(component instanceof java.awt.Container) {
            for(final Component child : ((java.awt.Container)component).getComponents()) {
                signs += signs(child);
            }
        }
        return signs;
    }

    @Test
    public void cellsTellPagesFromDocuments() throws Exception {
        javax.swing.SwingUtilities.invokeAndWait(() -> {
            final JList<Evidence> list = new JList<>(rows);
            final EvidenceCellRenderer renderer = new EvidenceCellRenderer();
            rows.setExpanded("book", true);
            assertEquals("book|3 pages, nothing deduced yet|",
                    text(renderer.getListCellRendererComponent(list, BOOK, 1, false, false)));
            assertEquals("p2|nothing deduced yet|",
                    text(renderer.getListCellRendererComponent(list, P2, 3, false, false)));
            assertTrue(renderer.getToolTipText(), renderer.getToolTipText().contains("Page 2 of 3 in book"));
            final int indented = renderer.getPreferredSize().width;
            renderer.getListCellRendererComponent(list, page("p2"), 5, false, false);
            assertTrue(indented > renderer.getPreferredSize().width);

            //without a title there are only the attributes
            final Page scan = P2.withType("Scan", Collections.singletonMap("url", "https://a/?pg=2"));
            assertEquals("Scan: https://a/?pg=2|nothing deduced yet|",
                    text(renderer.getListCellRendererComponent(list, scan, 5, false, false)));
            assertEquals("<html>Scan<br>&nbsp;&nbsp;url: https://a/?pg=2</html>", renderer.getToolTipText());
            assertEquals("Baptism|Scan: https://a/?pg=2|nothing deduced yet|", text(renderer
                    .getListCellRendererComponent(list, Titles.named(scan, "Baptism"), 5, false, false)));
            assertEquals("as high as others", renderer.getPreferredSize().height, renderer
                    .getListCellRendererComponent(list, EvidenceCellRenderer.PROTOTYPE, 5, false, false).getPreferredSize().height);
            final Page nothing = P2.withType(null, Collections.<String, String>emptyMap());
            assertEquals("nothing deduced yet|",
                    text(renderer.getListCellRendererComponent(list, nothing, 5, false, false)));
            assertNull(renderer.getToolTipText());
            for(final Page page : Arrays.asList(P2, scan, nothing)) {
                assertEquals(0, signs(renderer.getListCellRendererComponent(list, page, 5, false, false)));
                assertEquals("of the note", 1, signs(renderer.getListCellRendererComponent(list,
                        page.withNote("torn"), 5, false, false)));
            }

            rows.setFinder(document -> Collections.singletonList(P2));
            assertEquals("book|3 pages (1 found), nothing deduced yet|",
                    text(renderer.getListCellRendererComponent(list, BOOK, 1, false, false)));
        });
    }
}
