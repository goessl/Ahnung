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
import java.awt.Dimension;
import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.HierarchyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.SwingUtilities;



/**
 * Describes one evidence: what it is at the left, its image (zoomable, to read
 * old handwriting) with the ink marked for their values, and at the right the
 * objects deduced from it.
 * <p>
 * What it is, see {@link NameAndTypePanel}, is entered when it's added, and
 * corrected only on purpose with a dialog. It can be hidden to make room for
 * the image.
 */
public class EvidencePanel extends JPanel implements EditorComponent<Evidence> {

    /** Kept from one binarisation to the next, also of the next evidence. */
    private static final BinarizationSettings BINARIZATION = new BinarizationSettings();

    /** whether what the evidence is was shown last, and how wide */
    private static boolean infoShown = true;
    private static int infoWidth = 270;

    private final Schema schema;
    private Evidence initial = null;
    /** new evidence: what it is can be entered, without confirming it */
    private boolean adding = false;

    /** name, image, type and note as shown, maybe corrected; its objects don't count */
    private final NameAndTypePanel pInfo;
    private final JLabel lInfo = new JLabel();
    private final JButton btCorrect = Buttons.small("✎",
            "<html>Corrects name, image and type of this evidence."
            + "<br>They were entered when it was added: correct only mistakes.</html>");
    private final SidePanel pInfoSide;
    private final LayeredImagePanel pImage = new LayeredImagePanel();
    private final InkLayer inkLayer = new InkLayer();
    /** the selected ink when it was last shown */
    private Ink shownInk = null;
    private final JLabel lNoImage = new JLabel("Not a readable image", JLabel.CENTER);
    private final JPanel pImageHolder = new JPanel(new BorderLayout());
    private final SnippetPanel pSnippet;
    private final JButton transcribe = new JButton("Transcribe handwriting…");



    /**
     * @param schema schema to describe the evidence with
     */
    public EvidencePanel(final Schema schema) throws NullPointerException {
        super(new BorderLayout());
        this.schema = Objects.requireNonNull(schema);
        pInfo = new NameAndTypePanel(schema, true);
        pInfo.setLocked(true);
        pInfo.setImageListener(this::replaceImage);
        pSnippet = new SnippetPanel(schema);
        pSnippet.setInkListener(this::showInk);
        pImage.getView().addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(final MouseEvent e) { //ink: go to its value
                if(SwingUtilities.isLeftMouseButton(e) && inkLayer.isVisible()) {
                    final Point pixel = pImage.viewToPixel(e.getPoint());
                    if(pixel != null) {
                        pSnippet.selectInkAt(pixel.x, pixel.y);
                    }
                }
            }
        });

        //what it is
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
        Help.install(this, Help.Topic.DESCRIBING);

        //the objects' form fits, the image gets most of the rest
        transcribe.setToolTipText("Preview the visible area and transcribe it with OpenAI into the evidence note");
        transcribe.addActionListener(e -> transcribeVisible());
        pImageHolder.add(pImage, BorderLayout.CENTER);
        pImageHolder.setPreferredSize(new Dimension(320, 0));
        pSnippet.setPreferredSize(new Dimension(540, 0));
        final JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, pImageHolder, pSnippet);
        split.setResizeWeight(0.9);
        split.setBorder(BorderFactory.createEmptyBorder());
        add(pInfoSide.leftOf(split, "What this evidence is: name, type and note"), BorderLayout.CENTER);
        pInfoSide.setShown(infoShown);
        setBorder(BorderFactory.createEmptyBorder(6, 6, 0, 6));

        //big, but within the screen
        final Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setPreferredSize(new Dimension(Math.min(1500, screen.width * 85 / 100),
                                       Math.min(820, screen.height * 80 / 100)));
    }



    /** New evidence: what it is can be entered too, that comes first. */
    private void setAdding() {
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
                && !NameAndTypePanel.changes(initial, pInfo.getShown()).isEmpty();
        lInfo.setText("<html><b>This evidence</b>"
                + (corrected ? " <font color=\"#be0000\">corrected</font>" : "") + "</html>");
        lInfo.setToolTipText(corrected ? "Stored with OK" : null);
    }

    /** Corrects name, image and type of stored evidence on purpose. The dialog is beside the image. */
    private void onCorrect() {
        final Evidence shown = pInfo.getShown();
        final Confirmed<Evidence> corrected = NameAndTypePanel.showCorrectDialog(pSnippet, schema, initial, shown);
        if(corrected.isPresent()) {
            pInfo.set(corrected.get());
            updateInfoTitle();
            if(!corrected.get().getImage().equals(shown.getImage())) {
                replaceImage(corrected.get().getImage());
            }
        }
    }

    /** Another image of the same evidence: the ink stays where it was marked. */
    private void replaceImage(final Image image) {
        final BufferedImage before = pImage.getImage();
        showImage(image);
        final BufferedImage after = pImage.getImage();
        if(before!=null && after!=null && !pSnippet.getAllInk().isEmpty()
                && (before.getWidth()!=after.getWidth() || before.getHeight()!=after.getHeight())) {
            JOptionPane.showMessageDialog(this,
                    "The new image has another size: the ink marked so far may be in the wrong place.\n"
                    + "Check it and mark it again with ✒ where necessary.",
                    "Marked ink", JOptionPane.WARNING_MESSAGE);
        }
    }

    private void showImage(final Image image) {
        final BufferedImage decoded = ImageFiles.read(image);
        pImage.setImage(decoded);
        if(decoded != null) {
            pImage.addOverlay(inkLayer);
        }
        pSnippet.setInkEditing(decoded!=null ? this::editInk : null);
        showInk();
        pImageHolder.removeAll();
        pImageHolder.add(decoded!=null ? pImage : lNoImage, BorderLayout.CENTER);
        if(decoded != null) {
            pImageHolder.add(transcribe, BorderLayout.SOUTH);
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

    /** Shows the marked ink, the selected value's in its own colour and in view. */
    private void showInk() {
        final Ink selected = pSnippet.getSelectedInk();
        inkLayer.setInk(pSnippet.getAllInk(), selected);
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
    private void editInk(final String what, final Ink ink, final List<Ink> others,
            final Consumer<String> text, final Consumer<Ink> done) {
        final BufferedImage image = pImage.getImage();
        if(image == null) {
            return;
        }
        final InkEditor editor = new InkEditor(SwingUtilities.getWindowAncestor(this), image, BINARIZATION,
                what, ink, others, pImage.getVisiblePixels());
        editor.setTranscriptionTarget(text);
        editor.showModal();
        if(editor.isConfirmed()) {
            done.accept(editor.getInk());
        }
    }

    /**
     * @param instanceId object to show in the form
     */
    public void selectInstance(final int instanceId) {
        pSnippet.setSelectedId(instanceId);
    }

    /**
     * @return id in the set evidence to id now, for the objects not removed;
     *         they differ after renumbering
     */
    public Map<Integer, Integer> getIdMapping() {
        return pSnippet.getIdMapping();
    }



    @Override
    public void setEditable(final boolean editable) {
        btCorrect.setVisible(editable && !adding);
        pInfo.setEditable(editable);
        pSnippet.setEditable(editable);
        transcribe.setVisible(editable);
    }

    @Override
    public boolean isDirty() {
        if(initial == null) {
            return false;
        }
        final Evidence shown = pInfo.getShown();
        try {
            final Snippet snippet = pSnippet.get();
            return !NameAndTypePanel.changes(initial, shown).isEmpty()
                   || !Objects.equals(initial.getNote(), shown.getNote())
                   || !snippet.equals(initial.getSnippet());
        } catch(final InvalidInputException ex) {
            return true;
        }
    }

    /**
     * @return the evidence with the objects and note entered, and name and
     *         type as entered or corrected
     */
    @Override
    public Evidence get() throws InvalidInputException {
        final Evidence info;
        try {
            info = pInfo.get();
        } catch(final InvalidInputException ex) {
            pInfoSide.setShown(true); //with what's invalid
            throw ex;
        }
        return info.withSnippet(pSnippet.get());
    }

    @Override
    public void set(final Evidence evidence) {
        initial = Objects.requireNonNull(evidence);
        pInfo.set(evidence);
        updateInfoTitle();
        showImage(evidence.getImage());
        pSnippet.set(evidence.getSnippet());
    }



    /** @return to add evidence: what it is can be entered too */
    public static EvidencePanel ofNew(final Schema schema, final Evidence evidence) {
        final EvidencePanel panel = new EvidencePanel(schema);
        panel.setAdding();
        panel.set(evidence);
        return panel;
    }
}
