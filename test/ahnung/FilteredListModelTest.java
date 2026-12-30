package ahnung;

import ahnung.evidence.Document;
import ahnung.evidence.Evidence;
import ahnung.evidence.EvidenceFilter;
import ahnung.evidence.Page;
import betterswing.blobs.ImmutableFileBlob;
import betterswing.collections.lists.ArrayListModel;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import javax.swing.DefaultListSelectionModel;
import javax.swing.JList;
import javax.swing.event.ListDataEvent;
import javax.swing.event.ListDataListener;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;



public class FilteredListModelTest {

    private final ArrayListModel<String> source = new ArrayListModel<>(
            Arrays.asList("a1", "b1", "a2", "b2", "a3"));
    private final FilteredListModel<String> filtered = new FilteredListModel<>(source);
    private final List<String> events = new ArrayList<>();

    private List<String> shown() {
        final List<String> list = new ArrayList<>();
        for(int i=0; i<filtered.getSize(); ++i) {
            list.add(filtered.getElementAt(i));
        }
        return list;
    }

    @Before
    public void setUp() {
        filtered.setFilter(s -> s.startsWith("a"));
        filtered.addListDataListener(new ListDataListener() {
            @Override
            public void intervalAdded(final ListDataEvent e) {
                events.add("+" + e.getIndex0() + "-" + e.getIndex1());
            }
            @Override
            public void intervalRemoved(final ListDataEvent e) {
                events.add("-" + e.getIndex0() + "-" + e.getIndex1());
            }
            @Override
            public void contentsChanged(final ListDataEvent e) {
                events.add("~" + e.getIndex0() + "-" + e.getIndex1());
            }
        });
    }



    @Test
    public void filters() {
        assertEquals(Arrays.asList("a1", "a2", "a3"), shown());
    }

    @Test
    public void passesChangesOnPrecisely() {
        source.set(2, "a2'");          //stays shown
        source.set(1, "a1'");          //now shown
        source.set(0, "b0");           //not shown any more
        source.set(3, "b3");           //still not shown
        assertEquals(Arrays.asList("~1-1", "+1-1", "-0-0"), events);
        assertEquals(Arrays.asList("a1'", "a2'", "a3"), shown());

        events.clear();
        source.add(0, "a0");
        source.add("b4");
        source.remove(1);               //b0
        source.remove(1);               //a1'
        assertEquals(Arrays.asList("+0-0", "-1-1"), events);
        assertEquals(Arrays.asList("a0", "a2'", "a3"), shown());

        events.clear();
        source.clear();
        assertEquals(Collections.singletonList("-0-2"), events);
        assertEquals(0, filtered.getSize());
    }

    @Test
    public void listKeepsItsSelectionOnEdits() {
        final JList<String> list = new JList<>(filtered);
        list.setSelectionModel(new DefaultListSelectionModel());
        list.setSelectedIndex(2);              //a3
        source.set(4, "a3'");
        source.add(0, "b0");
        source.remove(1);                       //a1
        assertEquals("a3'", list.getSelectedValue());
    }

    @Test
    public void evidenceFilters() {
        final ImmutableFileBlob file = new ImmutableFileBlob("e.png", new byte[0]);
        final Page plain = new Page(file).withId("1");
        final Page church = new Page(file).withId("2").withType("ChurchRecord",
                Collections.singletonMap("parish", "St. Andrä"));
        final ArrayListModel<Evidence> evidence = new ArrayListModel<>(Arrays.asList(plain, church));
        final FilteredListModel<Evidence> shown = new FilteredListModel<>(evidence);

        shown.setFilter(EvidenceFilter.ofType("ChurchRecord"));
        assertEquals(1, shown.getSize());
        assertSame(church, shown.getElementAt(0));
        shown.setFilter(EvidenceFilter.withoutType());
        assertSame(plain, shown.getElementAt(0));
        shown.setFilter(EvidenceFilter.all());
        assertEquals(2, shown.getSize());

        assertEquals(EvidenceFilter.ofType("A"), EvidenceFilter.ofType("A"));
        assertNotEquals(EvidenceFilter.ofType("A"), EvidenceFilter.ofType("B"));
        assertEquals("Without type", EvidenceFilter.withoutType().toString());
        assertTrue(EvidenceFilter.all().isAll());
    }

    @Test
    public void documentsPassWithTheirPages() {
        final Page plain = new Page(new ImmutableFileBlob("e.png", new byte[0]));
        final Document book = new Document(Arrays.asList(plain, plain.withId("2").withType("ChurchRecord",
                Collections.singletonMap("page", "12")))).withType("Book", Collections.singletonMap("title", "I"));
        assertTrue(EvidenceFilter.ofType("Book").test(book));
        assertTrue(EvidenceFilter.ofType("ChurchRecord").test(book));
        assertFalse(EvidenceFilter.ofType("Letter").test(book));
        assertFalse("its pages needn't have one", EvidenceFilter.withoutType().test(book));
        assertTrue(EvidenceFilter.withoutType().test(book.withType(null, book.getValues())));

        final List<Page> second = Collections.singletonList(book.getPages().get(1));
        assertEquals(second, EvidenceFilter.ofType("ChurchRecord").getPages(book));
        assertNull("the document itself", EvidenceFilter.ofType("Book").getPages(book));
        assertNull(EvidenceFilter.withoutType().getPages(book));
        assertNull(EvidenceFilter.all().getPages(book));
    }
}
