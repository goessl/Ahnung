package ahnung.evidence;

import ahnung.Buttons;
import ahnung.Help;
import ahnung.SidePanel;
import ahnung.ink.BinarizationSettings;
import ahnung.ink.Ink;
import ahnung.ink.InkEditor;
import ahnung.ink.InkLayer;
import ahnung.ink.LayeredImagePanel;
import ahnung.schema.Schema;
import ahnung.transcription.Transcription;
import betterswing.editor.Confirmed;
import betterswing.editor.EditorComponent;
import betterswing.editor.InvalidInputException;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.HierarchyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.SwingUtilities;



/**
 * Describes one evidence, a {@link PagePanel page} or a {@link DocumentPanel
 * document}: what it is at the left, an image of it (zoomable, to read old
 * handwriting) with the ink marked for the values of all, and at the right its
 * details.
 * <p>
 * What it is, see {@link TypePanel}, is entered when it's added, and
 * corrected only on purpose with a dialog; changes of its ink are confirmed
 * too. It can be hidden to make room for the image.
 *
 * @param <E> what it describes
 */
abstract class EvidencePanel<E extends Evidence> extends JPanel implements EditorComponent<E> {

    /** Kept from one binarisation to the next, also of the next evidence. */
    private static final BinarizationSettings BINARIZATION = new BinarizationSettings();

    /** whether what the evidence is was shown last, and how wide */
    private static boolean infoShown = true;
    private static int infoWidth = 310;

    private final Schema schema;
    /** "evidence" or "document" */
    private final String kind;
    private E initial = null;
    /** new evidence: what it is can be entered, without confirming it */
    private boolean adding = false;

    /** type, attributes and note as shown, maybe corrected; the details don't count */
    private final TypePanel<E> pInfo;
    private final JLabel lInfo = new JLabel();
    private final JButton btCorrect;
    private final SidePanel pInfoSide;
    private final LayeredImagePanel pImage = new LayeredImagePanel();
    private final InkLayer inkLayer = new InkLayer();
    /** the selected ink when it was last shown */
    private Ink shownInk = null;
    private final JLabel lNoImage = new JLabel("Not a readable image", JLabel.CENTER);
    private final JPanel pImageHolder = new JPanel(new BorderLayout());
    private final JButton btTranscribe = new JButton("Transcribe handwriting…");
    private JComponent details = null;



    /**
     * The details are still to be added with {@link #addDetails}.
     *
     * @param schema schema to describe the evidence with
     * @param kind what it is for the user, e.g. "document"
     * @param correctable what can be corrected, e.g. "type and attributes"
     * @param topic explains the window
     */
    EvidencePanel(final Schema schema, final String kind, final String correctable, final Help.Topic topic)
            throws NullPointerException {
        super(new BorderLayout());
        this.schema = Objects.requireNonNull(schema);
        this.kind = kind;
        pInfo = new TypePanel<>(schema, true);
        pInfo.setLocked(true);
        pInfo.setInkListener(() -> {
            updateInfoTitle();
            showInk();
        });
        pImage.getView().addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(final MouseEvent e) { //ink: go to its value, or take it for the one in the field
                if(SwingUtilities.isLeftMouseButton(e) && inkLayer.isVisible()) {
                    final Point pixel = pImage.viewToPixel(e.getPoint());
                    if(pixel!=null && e.isControlDown()) {
                        takeInkAt(pixel.x, pixel.y);
                    } else if(pixel != null) {
                        selectInkAt(pixel.x, pixel.y);
                    }
                }
            }
        });

        btCorrect = Buttons.small("✎", "<html>Corrects " + correctable + " of this " + kind + "."
                + "<br>They were entered when it was added: correct only mistakes.</html>");
        btCorrect.addActionListener(e -> onCorrect());
        final JPanel pInfoForm = new JPanel(new BorderLayout()) { //as wide as it's shown
            @Override
            public Dimension getPreferredSize() {
                return new Dimension(0, super.getPreferredSize().height);
            }
        };
        pInfoForm.add(pInfo, BorderLayout.CENTER);
        final JScrollPane spInfo = new JScrollPane(pInfoForm);
        spInfo.setBorder(BorderFactory.createEtchedBorder());
        spInfo.getVerticalScrollBar().setUnitIncrement(16);
        pInfoSide = new SidePanel(lInfo, spInfo, infoWidth, btCorrect);
        btTranscribe.setToolTipText("Preview the visible area and transcribe it with OpenAI into the " + kind + " note");
        btTranscribe.addActionListener(e -> transcribeVisible());
        Help.install(this, topic);
        setBorder(BorderFactory.createEmptyBorder(6, 6, 0, 6));

        //big, but within the screen
        final Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setPreferredSize(new Dimension(Math.min(1500, screen.width * 85 / 100),
                                       Math.min(820, screen.height * 80 / 100)));
    }

    /**
     * Lays out the panel with the details at the right.
     *
     * @param width of the details, the image gets most of the rest
     */
    final void addDetails(final JComponent details, final int width) {
        this.details = details;
        pImageHolder.add(pImage, BorderLayout.CENTER);
        pImageHolder.setPreferredSize(new Dimension(320, 0));
        details.setPreferredSize(new Dimension(width, 0));
        final JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, pImageHolder, details);
        split.setResizeWeight(0.9);
        split.setBorder(BorderFactory.createEmptyBorder());
        add(pInfoSide.leftOf(split, "What this " + kind + " is: type, attributes and note"), BorderLayout.CENTER);
        pInfoSide.setShown(infoShown);
    }



    //ink of the details, unless they have none

    /** @return the ink of the details on the image, a new list */
    List<Ink> getDetailsInk() {
        return new ArrayList<>();
    }

    /** @return the selected ink of the details, null if there is none */
    Ink getSelectedDetailsInk() {
        return null;
    }

    /**
     * @param again whether the first of the details sharing the ink follows
     *        the last one
     * @return whether a detail with ink at the pixel was selected, the next
     *         one if it's selected already
     */
    boolean selectDetailsInkAt(final int x, final int y, final boolean again) {
        return false;
    }

    /** The detail whose field was used last takes the ink at the pixel, marked for another value. */
    void takeInkAt(final int x, final int y) { }

    /** @param editing edits ink on the image, null if there is no image */
    void setDetailsInkEditing(final InkEditing editing) { }

    /** Shows the page with the id, it's another one than is shown now. */
    abstract void turnTo(String pageId);

    /** Shows the details and the image of the evidence set. */
    abstract void showDetails(E evidence);

    /**
     * @param info the evidence, maybe described differently
     * @return the evidence with the details as entered
     */
    abstract E withDetails(E info) throws InvalidInputException;

    /** What the evidence is was corrected. */
    void corrected(final E before, final E after) { }



    final TypePanel<E> getInfo() {
        return pInfo;
    }

    final LayeredImagePanel getImagePanel() {
        return pImage;
    }

    /** New evidence: what it is can be entered too, that comes first. */
    final void setAdding() {
        adding = true;
        pInfo.setLocked(false);
        pInfoSide.setShown(true);
        addHierarchyListener(e -> {
            if((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED)!=0 && isShowing()) {
                SwingUtilities.invokeLater(pInfo::focusStart);
            }
        });
    }

    /** The next one opens like this one is closed. */
    @Override
    public void removeNotify() {
        if(!adding) {
            infoShown = pInfoSide.isShown();
        }
        infoWidth = pInfoSide.getShownWidth();
        super.removeNotify();
    }

    private void updateInfoTitle() {
        final boolean corrected = !adding && initial!=null
                && !TypePanel.changes(initial, pInfo.getShown()).isEmpty();
        lInfo.setText("<html><b>This " + kind + "</b>"
                + (corrected ? " <font color=\"#be0000\">corrected</font>" : "") + "</html>");
        lInfo.setToolTipText(corrected ? "Stored with OK" : null);
    }

    /** Corrects what stored evidence is on purpose. The dialog is beside the image. */
    private void onCorrect() {
        final E shown = pInfo.getShown();
        final String page = pInfo.getShownPage();
        final Confirmed<E> corrected = TypePanel.showCorrectDialog(details, schema, initial, shown);
        if(corrected.isPresent()) {
            pInfo.set(corrected.get());
            pInfo.setShownPage(page);
            updateInfoTitle();
            showInk();
            corrected(shown, corrected.get());
        }
    }

    /** @param image the image to show, that of the page shown */
    final void showImage(final Image image) {
        final BufferedImage decoded = ImageFiles.read(image);
        pImage.setImage(decoded);
        if(decoded != null) {
            pImage.addOverlay(inkLayer);
        }
        final InkEditing editing = decoded!=null ? this::editInk : null;
        setDetailsInkEditing(editing);
        pInfo.setInkEditing(editing);
        showInk();
        pImageHolder.removeAll();
        pImageHolder.add(decoded!=null ? pImage : lNoImage, BorderLayout.CENTER);
        if(decoded != null) {
            pImageHolder.add(btTranscribe, BorderLayout.SOUTH);
        }
        pImageHolder.revalidate();
        pImageHolder.repaint();
    }

    private void transcribeVisible() {
        final Rectangle visible = pImage.getVisiblePixels();
        if(visible == null) {
            JOptionPane.showMessageDialog(this, "Move the handwriting into view first.");
            return;
        }
        final String text = Transcription.show(this, pImage.getImage(), visible, null, "Append to note");
        if(text != null) {
            pInfoSide.setShown(true);
            pInfo.appendTranscription(text);
        }
    }

    /** @return the ink on the image of the evidence's own values and of its details */
    final List<Ink> getAllInk() {
        final List<Ink> all = getDetailsInk();
        all.addAll(pInfo.getInk().values());
        return all;
    }

    /**
     * Goes to the value whose ink is at the pixel, if there is one: a
     * detail's, else the evidence's own. If several share it each click goes to the next.
     */
    private void selectInkAt(final int x, final int y) {
        final String attribute = pInfo.getAttributeAt(x, y);
        if(!selectDetailsInkAt(x, y, attribute == null) && attribute != null) {
            pInfoSide.setShown(true);
            pInfo.selectAttribute(attribute);
        }
    }

    /** Shows the marked ink, the selected value's in its own colour and in view. */
    final void showInk() {
        final PageInk own = pInfo.getSelectedInk();
        if(own!=null && !own.getPageId().equals(pInfo.getShownPage())) {
            turnTo(own.getPageId()); //shows it
            return;
        }
        final Ink selected = own!=null ? own.getInk() : getSelectedDetailsInk();
        inkLayer.setInk(getAllInk(), selected);
        if(selected!=null && !selected.equals(shownInk)) {
            final Rectangle visible = pImage.getVisiblePixels();
            final Rectangle bounds = selected.getBounds();
            if(visible==null || !visible.intersects(bounds)) {
                pImage.centerOn(bounds.getCenterX(), bounds.getCenterY());
            }
        }
        shownInk = selected;
    }

    /** Edits a value's ink in an {@link InkEditor}, starting where the image is shown here. */
    private void editInk(final String what, final Ink ink, final BiPredicate<Component, Ink> confirmation,
                         final Consumer<String> text, final Consumer<Ink> done) {
        final BufferedImage image = pImage.getImage();
        if(image == null) {
            return;
        }
        final List<Ink> others = getAllInk();
        others.removeAll(Collections.singleton(ink)); //also of values sharing it
        final InkEditor editor = new InkEditor(SwingUtilities.getWindowAncestor(this), image, BINARIZATION,
                what, ink, others, pImage.getVisiblePixels());
        editor.setConfirmation(confirmation);
        editor.setTranscriptionTarget(text);
        editor.showModal();
        if(editor.isConfirmed()) {
            done.accept(editor.getInk());
        }
    }



    @Override
    public void setEditable(final boolean editable) {
        btCorrect.setVisible(editable && !adding);
        btTranscribe.setVisible(editable);
        pInfo.setEditable(editable);
    }

    @Override
    public boolean isDirty() {
        if(initial == null) {
            return false;
        }
        final E shown = pInfo.getShown();
        try {
            return !TypePanel.changes(initial, shown).isEmpty()
                   || !pInfo.getPageInk().equals(initial.getPageInk()) //evidence has no ink without a value
                   || !Objects.equals(initial.getNote(), shown.getNote())
                   || !withDetails(initial).equals(initial);
        } catch(final InvalidInputException ex) {
            return true;
        }
    }

    /**
     * @return the evidence with the details and note entered and the ink
     *         marked, and type and attributes as entered or corrected
     */
    @Override
    public E get() throws InvalidInputException {
        final E info;
        try {
            info = pInfo.get();
        } catch(final InvalidInputException ex) {
            pInfoSide.setShown(true); //with what's invalid
            throw ex;
        }
        return withDetails(info);
    }

    @Override
    public void set(final E evidence) {
        initial = Objects.requireNonNull(evidence);
        pInfo.set(evidence);
        updateInfoTitle();
        showDetails(evidence);
    }
}
