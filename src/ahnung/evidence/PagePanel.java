package ahnung.evidence;

import ahnung.Help;
import ahnung.ink.Ink;
import ahnung.schema.Schema;
import betterswing.editor.InvalidInputException;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Map;
import javax.swing.JOptionPane;



/** Describes a page, on its own or in a document: the details are the objects deduced from it. */
public class PagePanel extends EvidencePanel<Page> {

    private final SnippetPanel pSnippet;



    /**
     * @param schema schema to describe the page with
     */
    public PagePanel(final Schema schema) throws NullPointerException {
        super(schema, "evidence", "image, type and attributes", Help.Topic.DESCRIBING);
        pSnippet = new SnippetPanel(schema);
        pSnippet.setInkListener(this::showInk);
        pSnippet.setInkSelectionListener(getInfo()::deselectInk); //only one value's is selected
        getInfo().setInkSelectionListener(pSnippet::deselectInk);
        getInfo().setImageListener(this::replaceImage);
        addDetails(pSnippet, 540); //the objects' form fits
    }



    /** Another image of the same evidence: the ink stays where it was marked. */
    private void replaceImage(final Image image) {
        final BufferedImage before = getImagePanel().getImage();
        showImage(image);
        final BufferedImage after = getImagePanel().getImage();
        if(before!=null && after!=null && !getAllInk().isEmpty()
                && (before.getWidth()!=after.getWidth() || before.getHeight()!=after.getHeight())) {
            JOptionPane.showMessageDialog(this,
                    "The new image has another size: the ink marked so far may be in the wrong place.\n"
                    + "Check it and mark it again with ✒ where necessary.",
                    "Marked ink", JOptionPane.WARNING_MESSAGE);
        }
    }

    @Override
    void corrected(final Page before, final Page after) {
        if(!after.getImage().equals(before.getImage())) {
            replaceImage(after.getImage());
        }
    }

    @Override
    List<Ink> getDetailsInk() {
        return pSnippet.getAllInk();
    }

    @Override
    Ink getSelectedDetailsInk() {
        return pSnippet.getSelectedInk();
    }

    @Override
    boolean selectDetailsInkAt(final int x, final int y, final boolean again) {
        return pSnippet.selectInkAt(x, y, again);
    }

    @Override
    void takeInkAt(final int x, final int y) {
        pSnippet.takeInkAt(x, y, getInfo().getShown());
    }

    @Override
    void setDetailsInkEditing(final InkEditing editing) {
        pSnippet.setInkEditing(editing);
    }

    @Override
    void turnTo(final String pageId) {
        throw new IllegalStateException("Ink on another page"); //there is only one
    }

    @Override
    void showDetails(final Page page) {
        showImage(page.getImage());
        pSnippet.set(page.getSnippet());
    }

    @Override
    Page withDetails(final Page info) throws InvalidInputException {
        return info.withSnippet(pSnippet.get());
    }

    /**
     * @param instanceId object to show in the form
     */
    public void selectInstance(final int instanceId) {
        pSnippet.setSelectedId(instanceId);
    }

    /**
     * @return id in the set page to id now, for the objects not removed;
     *         they differ after renumbering
     */
    public Map<Integer, Integer> getIdMapping() {
        return pSnippet.getIdMapping();
    }

    @Override
    public void setEditable(final boolean editable) {
        super.setEditable(editable);
        pSnippet.setEditable(editable);
    }



    /** @return to describe a page that isn't yet: what it is can be entered too */
    public static PagePanel ofNew(final Schema schema, final Page page) {
        final PagePanel panel = new PagePanel(schema);
        panel.setAdding();
        panel.set(page);
        return panel;
    }
}
