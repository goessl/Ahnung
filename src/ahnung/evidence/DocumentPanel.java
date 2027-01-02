package ahnung.evidence;

import ahnung.Buttons;
import ahnung.Help;
import ahnung.schema.Schema;
import betterswing.collections.ListModifications;
import java.awt.BorderLayout;
import java.awt.Rectangle;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ScrollPaneConstants;



/**
 * Describes a document: the details are its pages. The one selected is shown,
 * to leaf through them and to mark on any of them the ink stating what the
 * document is, e.g. its title. Their order can be changed, also by dragging
 * them; what a page is and states is described on its own, see {@link PagePanel}.
 */
public class DocumentPanel extends EvidencePanel<Document> {

    private final DefaultListModel<Page> pages = new DefaultListModel<>();
    private final JList<Page> lPages = new JList<>(pages);
    private final JLabel lTitle = new JLabel();
    private final JButton btUp = Buttons.small("˄", "Up"), btDown = Buttons.small("˅", "Down");
    private final JComponent pMoving = Buttons.row(Collections.<JButton>emptyList(), Arrays.asList(btUp, btDown));
    /** the page whose image is shown, null if there is none */
    private Page shown = null;
    private boolean editable = true;
    private boolean adjusting = false;



    /**
     * @param schema schema to describe the document with
     */
    public DocumentPanel(final Schema schema) throws NullPointerException {
        super(schema, "document", "type and attributes", Help.Topic.DOCUMENTS);
        final EvidenceCellRenderer renderer = new EvidenceCellRenderer();
        lPages.setCellRenderer(renderer);
        //of one size: else all cells are rendered to measure them
        lPages.setFixedCellHeight(renderer.getListCellRendererComponent(lPages, EvidenceCellRenderer.PROTOTYPE,
                0, false, false).getPreferredSize().height);
        lPages.setFixedCellWidth(100); //as wide as the list
        lPages.addListSelectionListener(e -> {
            if(!e.getValueIsAdjusting() && !adjusting) {
                onSelection();
            }
        });
        EvidenceDragging.install(lPages, renderer, (dragged, row, x, y) -> row==pages.size()
                ? DropPlace.beside(null, row - 1, row - 1, 1) : DropPlace.beside(null, row, row, y), this::move);
        btUp.addActionListener(e -> move(true));
        btDown.addActionListener(e -> move(false));

        final JPanel pPages = new JPanel(new BorderLayout(0, 4));
        final JPanel pTitle = new JPanel(new BorderLayout());
        pTitle.setBorder(BorderFactory.createEmptyBorder(3, 4, 0, 0));
        pTitle.add(lTitle, BorderLayout.CENTER);
        pTitle.add(Help.button(Help.Topic.DOCUMENTS), BorderLayout.EAST);
        pPages.add(pTitle, BorderLayout.NORTH);
        pPages.add(new JScrollPane(lPages, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER), BorderLayout.CENTER);
        pPages.add(pMoving, BorderLayout.SOUTH);
        addDetails(pPages, 320);
    }



    /** The page selected last is shown, if none is selected still the one before. */
    private void onSelection() {
        final int lead = lPages.getLeadSelectionIndex();
        final int index = lPages.isSelectedIndex(lead) ? lead : lPages.getMinSelectionIndex();
        if(index>=0 && pages.get(index)!=shown) {
            showPage(pages.get(index));
        }
        updateTitle();
    }

    /** @param page null if there is none */
    private void showPage(final Page page) {
        shown = page;
        getInfo().setShownPage(page!=null ? page.getId() : null);
        showImage(page!=null ? page.getImage() : Image.NONE);
    }

    private void updateTitle() {
        lTitle.setText("<html><b>" + (pages.isEmpty() ? "No pages"
                : "Page " + (pages.indexOf(shown) + 1) + " of " + pages.size()) + "</b></html>");
        btUp.setEnabled(editable && !lPages.isSelectionEmpty());
        btDown.setEnabled(editable && !lPages.isSelectionEmpty());
    }

    private void select(final int[] indices) {
        lPages.setSelectedIndices(indices);
        if(indices.length > 0) {
            final Rectangle first = lPages.getCellBounds(indices[0], indices[0]);
            if(first != null) {
                lPages.scrollRectToVisible(first);
            }
        }
    }

    /** Moves the selected pages one step. */
    private void move(final boolean up) {
        final int[] indices = lPages.getSelectedIndices();
        final List<Page> order = Collections.list(pages.elements());
        if(up) {
            ListModifications.moveDown(order, indices);
        } else {
            ListModifications.moveUp(order, indices);
        }
        reorder(order, indices);
    }

    /** Moves a page to where it was dropped. */
    private void move(final Evidence dragged, final DropPlace place) {
        final List<Page> order = Collections.list(pages.elements());
        final int from = order.indexOf((Page)dragged);
        final int to = place.getIndex()>from ? place.getIndex() - 1 : place.getIndex();
        order.add(to, order.remove(from));
        reorder(order, to);
    }

    /** @param selected the pages selected then, in the new order */
    private void reorder(final List<Page> order, final int... selected) {
        adjusting = true; //the page shown stays
        try {
            for(int i=0; i<order.size(); ++i) {
                if(pages.get(i) != order.get(i)) {
                    pages.set(i, order.get(i));
                }
            }
            select(selected);
        } finally {
            adjusting = false;
        }
        updateTitle();
    }



    @Override
    void turnTo(final String pageId) {
        for(int i=0; i<pages.size(); ++i) {
            if(pages.get(i).getId().equals(pageId)) {
                select(new int[]{i});
            }
        }
    }

    @Override
    void showDetails(final Document document) {
        adjusting = true;
        try {
            pages.clear();
            document.getPages().forEach(pages::addElement);
            select(pages.isEmpty() ? new int[0] : new int[]{0});
        } finally {
            adjusting = false;
        }
        showPage(pages.isEmpty() ? null : pages.get(0));
        updateTitle();
    }

    @Override
    Document withDetails(final Document info) {
        return info.withPages(Collections.list(pages.elements()));
    }

    @Override
    public void setEditable(final boolean editable) {
        super.setEditable(editable);
        this.editable = editable;
        lPages.setDragEnabled(editable);
        pMoving.setVisible(editable);
        updateTitle();
    }



    /** @return to add a document: what it is can be entered too */
    public static DocumentPanel ofNew(final Schema schema, final Document document) {
        final DocumentPanel panel = new DocumentPanel(schema);
        panel.setAdding();
        panel.set(document);
        return panel;
    }
}
