package ahnung.ink;

import ahnung.Help;
import ahnung.ModalFrame;
import ahnung.Question;
import ahnung.transcription.Transcription;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.Window;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import javax.swing.ActionMap;
import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.DefaultBoundedRangeModel;
import javax.swing.Icon;
import javax.swing.InputMap;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFormattedTextField;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRootPane;
import javax.swing.JSlider;
import javax.swing.JSpinner;
import javax.swing.JToggleButton;
import javax.swing.KeyStroke;
import javax.swing.SpinnerNumberModel;
import javax.swing.WindowConstants;
import javax.swing.text.DefaultFormatter;
import javax.swing.undo.UndoManager;
import javax.swing.undo.UndoableEdit;



/**
 * Modal window marking the ink of one value on the image, with tools in a
 * {@link Ribbon} working as in other image editors: rectangle, oval, lasso
 * and wand select, the ink of the {@link Selection} is detected, filled or
 * erased; pen and eraser work within it, or everywhere if nothing is
 * selected. Every change is undoable, the selection's too. One tool is in use
 * at any time, at first the hand moving the image. The ink may lie in several
 * places, e.g. a date whose year is in the page's header. The other values'
 * ink is shown too.
 *
 * <pre>
 * InkEditor editor = new InkEditor(owner, image, settings, "birth of #1 Person", ink, others, visible);
 * editor.showModal();
 * if(editor.isConfirmed()) {
 *     ink = editor.getInk();
 * }
 * </pre>
 */
public class InkEditor extends ModalFrame {

    private final BufferedImage image;
    private final BinarizationSettings settings;
    private final String what;
    /** The value's ink, of the image's size. */
    private final Bitmap ink;
    /** {@link #ink} at first, to ask only if it was changed. */
    private final Bitmap inkBefore;
    private final Layer inkLayer;
    private final UndoManager history = new UndoManager();
    /** Makes every change of the ink an undoable edit. */
    private final BitmapRecorder recorder;
    private final LayeredImagePanel viewer;
    private final Selection selection;
    private final List<SelectionTool> selectors;
    private final BrushTool brush;
    /** The image's values for the wand, of {@link #wandSource}; {@code null} until used. */
    private byte[] wandValues;
    private ValueSource wandSource;
    /** Created on first use, keeps its state when closed. */
    private RegionsDialog regionsDialog;
    /** Hints and results of the tools. */
    private final JLabel status = new JLabel(" ");

    private final JButton undoButton = Ribbon.command("Undo", ToolIcon.UNDO);
    private final JButton redoButton = Ribbon.command("Redo", ToolIcon.REDO);
    /** Need a selection. */
    private final JButton fillButton;
    private final JButton eraseButton;
    /** The tools: one is selected. */
    private final ButtonGroup tools = new ButtonGroup();
    /** Moves the image; the others change the ink. */
    private final JToggleButton handTool;
    private final JSpinner diameterSpinner;
    /** The diameter on a logarithmic scale. */
    private final JSlider diameterSlider = new JSlider(0, 100);

    private BiPredicate<? super Component, Ink> confirmation = (window, marked) -> true;
    private boolean confirmed = false;
    private final JButton transcribe = new JButton("Transcribe selection…");
    private Consumer<String> transcriptionTarget;



    /**
     * @param settings Choices of binarising, kept from one region to the next.
     * @param what Whose ink it is, e.g. "birth of #1 Person".
     * @param marked The value's ink so far, {@code null} if none.
     * @param others The other values' ink, shown for orientation.
     * @param shown The image pixels to show first, e.g. those shown beside
     *        the value; {@code null}: the whole image.
     */
    public InkEditor(final Window owner, final BufferedImage image, final BinarizationSettings settings,
            final String what, final Ink marked, final Collection<Ink> others, final Rectangle shown) {
        super(owner, "Ink of " + what);
        this.image = image;
        this.settings = settings;
        this.what = what;
        ink = new Bitmap(image.getWidth(), image.getHeight());
        if(marked != null) {
            draw(marked);
        }
        inkBefore = ink.copy();

        viewer = new LayeredImagePanel(image);
        final InkLayer otherLayer = new InkLayer();
        otherLayer.setName("Other values");
        otherLayer.setInk(others, null);
        viewer.addOverlay(otherLayer);
        inkLayer = new Layer("Ink", ink.createImage(InkLayer.SELECTED_COLOR));
        inkLayer.setOpacity(settings.getOpacity());
        viewer.addOverlay(inkLayer);
        recorder = new BitmapRecorder(ink, inkLayer::contentChanged, this::addEdit);

        final Consumer<String> showStatus = text -> status.setText(" " + text);
        final DefaultBoundedRangeModel tolerance =
                new DefaultBoundedRangeModel(WandTool.DEFAULT_TOLERANCE, 0, 0, WandTool.MAX_TOLERANCE);
        selection = new Selection(viewer, this::addEdit, this::selectionChanged);
        final SelectionTool rectangle = new ShapeSelector(viewer, selection, false);
        final SelectionTool oval = new ShapeSelector(viewer, selection, true);
        final SelectionTool lasso = new LassoSelector(viewer, selection);
        final SelectionTool wand = new WandTool(viewer, selection, this::getWandValues, tolerance, showStatus);
        selectors = Arrays.asList(rectangle, oval, lasso, wand);
        brush = new BrushTool(viewer, recorder, inkLayer, selection, showStatus);

        final JSpinner toleranceSpinner = new JSpinner(new SpinnerNumberModel(tolerance.getValue(),
                tolerance.getMinimum(), tolerance.getMaximum(), 1));
        toleranceSpinner.addChangeListener(e -> tolerance.setValue((Integer)toleranceSpinner.getValue()));
        tolerance.addChangeListener(e -> toleranceSpinner.setValue(tolerance.getValue()));

        diameterSpinner = new JSpinner(new SpinnerNumberModel(brush.getDiameter(),
                BrushTool.MIN_DIAMETER, BrushTool.MAX_DIAMETER, 1));
        diameterSpinner.addChangeListener(e -> diameterChanged());
        diameterSlider.addChangeListener(e -> {
            if(diameterSlider.getValue() != toSlider(brush.getDiameter())) {
                diameterSpinner.setValue(toDiameter(diameterSlider.getValue()));
            }
        });
        diameterChanged();

        handTool = tool("Hand", ToolIcon.HAND, 'H',
                "Drag to move the image, turn the wheel to zoom.<br>"
                + "With any other tool: hold Space and drag, or drag with the middle button.",
                "Drag to move the image · wheel: zoom · to start, select the writing, then Detect ink",
                on -> viewer.getView().setCursor(on ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) : null));
        final Ribbon ribbon = new Ribbon();
        ribbon.addGroup("History", undoButton, redoButton);
        ribbon.addGroup("View", handTool);
        final String combine = "<br>Shift adds to the selection, Alt subtracts, both keep what is in both.";
        final String equalSides = "<br>If something is selected, press Shift only while dragging,"
                + "<br>as Shift held from the start adds.";
        ribbon.addGroup("Select",
                tool("Rectangle", ToolIcon.RECTANGLE, 'R',
                        "Drag to select a rectangle, with Shift a square." + equalSides + combine,
                        "Drag to select a rectangle · Shift: square, or add · Alt: subtract · click: deselect",
                        rectangle::setActive),
                tool("Oval", ToolIcon.OVAL, 'O',
                        "Drag to select an oval, with Shift a circle." + equalSides + combine,
                        "Drag to select an oval · Shift: circle, or add · Alt: subtract · click: deselect",
                        oval::setActive),
                tool("Lasso", ToolIcon.LASSO, 'L',
                        "Draw around what to select by hand, e.g. where words of other lines<br>reach into it."
                        + combine,
                        "Draw around what to select, the outline closes itself · Shift: add · Alt: subtract",
                        lasso::setActive),
                tool("Wand", ToolIcon.WAND, 'W',
                        "Click to select what is connected and of a similar shade, e.g. a faint stroke.<br>"
                        + "Keep the button pressed and drag right for a higher tolerance." + combine,
                        "Click a stroke to select it · drag → for a higher tolerance · Shift: add · Alt: subtract",
                        wand::setActive),
                numberPanel("Tolerance", null, toleranceSpinner, new JSlider(tolerance),
                        "<html><b>Tolerance</b><br>How much the shade may differ from the clicked one for the wand:<br>"
                        + "0 the same only, 255 anything.</html>"),
                Ribbon.stack(
                        command("All", ToolIcon.ALL.small(), "Select all (Ctrl + A)", () -> select(selection::selectAll)),
                        command("None", ToolIcon.NONE.small(), "Deselect: the tools work everywhere again (Ctrl + D)",
                                () -> select(selection::deselect)),
                        command("Invert", ToolIcon.INVERT.small(), "Select what isn't selected (Ctrl + Shift + I)",
                                () -> select(selection::invert))));
        final JButton detectButton = command("Detect ink", ToolIcon.DETECT, Ribbon.toolTip("Detect ink", "D",
                "Opens a window finding the ink in the selection, or in the whole image if nothing is selected."
                + "<br>It replaces what was marked there."), this::detect);
        fillButton = command("Fill", ToolIcon.FILL_AREA, Ribbon.toolTip("Fill", "F",
                "Makes all of the selection ink, e.g. a faint stroke selected with the wand."),
                () -> changeSelected(true));
        eraseButton = command("Erase", ToolIcon.ERASE_AREA, Ribbon.toolTip("Erase", "Delete",
                "Erases the ink in the selection, e.g. a neighbouring word or a stain."),
                () -> changeSelected(false));
        ribbon.addGroup("Selected area", detectButton, fillButton, eraseButton);
        ribbon.addGroup("Draw",
                tool("Pen", ToolIcon.PEN, 'P',
                        "Draws ink, only within the selection if there is one; the right button erases.<br>"
                        + "Shift + click: a straight line from the last stroke.",
                        "Drag to draw ink · right button: erase · Shift + click: straight line · [ ]: size",
                        on -> setBrushMode(BrushTool.Mode.PEN, on)),
                tool("Eraser", ToolIcon.ERASER, 'E',
                        "Erases ink, only within the selection if there is one; the right button draws.<br>"
                        + "Shift + click: a straight line from the last stroke.",
                        "Drag to erase ink · right button: draw · Shift + click: straight line · [ ]: size",
                        on -> setBrushMode(BrushTool.Mode.ERASER, on)),
                numberPanel("Size", "px", diameterSpinner, diameterSlider, Ribbon.toolTip("Size", "[ smaller, ] larger",
                        "Diameter of pen & eraser in pixels of the image.")));
        ribbon.addGroup("Check", command("Verify", ToolIcon.VERIFY,
                "<html><b>Verify</b><br>Counts the ink's pieces by size, to find and remove specks,"
                + "<br>or the holes in it, to fill small gaps.</html>", this::verify));
        undoButton.addActionListener(e -> undo());
        redoButton.addActionListener(e -> redo());
        viewer.setToolBarBelow();

        final JButton okButton = new JButton("OK");
        okButton.setToolTipText("Take this ink for " + what);
        okButton.addActionListener(e -> confirm());
        final JButton cancelButton = new JButton("Cancel");
        cancelButton.setToolTipText("Discard the changes");
        cancelButton.addActionListener(e -> cancel());
        final JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        transcribe.setVisible(false);
        transcribe.setToolTipText("Select handwriting first, then preview and send it to OpenAI");
        transcribe.addActionListener(e -> transcribeSelection());
        buttons.add(transcribe);
        buttons.add(okButton);
        buttons.add(cancelButton);
        final JPanel south = new JPanel(new BorderLayout());
        south.setBorder(BorderFactory.createEmptyBorder(0, 4, 0, 4));
        south.add(status, BorderLayout.CENTER);
        south.add(buttons, BorderLayout.EAST);

        final JPanel content = new JPanel(new BorderLayout());
        content.add(Help.corner(ribbon, Help.Topic.INK), BorderLayout.NORTH);
        content.add(viewer, BorderLayout.CENTER);
        content.add(south, BorderLayout.SOUTH);
        setContentPane(content);
        installKeys();

        setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(final WindowEvent e) {
                if(shown != null && !shown.isEmpty()) {
                    final Rectangle size = viewer.getView().getVisibleRect();
                    viewer.setZoom(Math.min((double)size.width / shown.width, (double)size.height / shown.height));
                    viewer.centerOn(shown.getCenterX(), shown.getCenterY());
                }
                viewer.getView().requestFocusInWindow();
            }

            @Override
            public void windowClosing(final WindowEvent e) {
                cancel();
            }
        });
        history.setLimit(1000);
        updateUndo();
        selectionChanged();
        handTool.setSelected(true);

        final Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        addNotify(); //its borders are known then
        final int ribbonWidth = ribbon.getPreferredSize().width
                + Help.button(Help.Topic.INK).getPreferredSize().width //beside it, not over it
                + getInsets().left + getInsets().right;
        setSize(Math.min(screen.width, Math.max(ribbonWidth, (int)(screen.width * 90L / 100))),
                (int)(screen.height * 90L / 100));
        setLocationRelativeTo(owner);
    }

    /** @param target receives the reviewed text for an editable field, null for a locked value */
    public void setTranscriptionTarget(final Consumer<String> target) {
        transcriptionTarget = target;
        transcribe.setVisible(target != null);
    }

    private void transcribeSelection() {
        if(transcriptionTarget==null || !isIdle() || selection.isEmpty()) {
            return;
        }
        final Bitmap area = selection.getLimit();
        final String result = Transcription.show(transcribe, image, area.bounds(), area, "Replace text and accept ink");
        if(result != null) {
            confirm();
            if(confirmed) {
                transcriptionTarget.accept(result.replaceAll("\\R+", " "));
            }
        }
    }

    /** Sets the ink's pixels within the image. */
    private void draw(final Ink marked) {
        final Rectangle bounds = marked.getBounds();
        final Bitmap pixels = marked.toBitmap();
        for(int y=Math.max(0, -bounds.y); y<pixels.getHeight() && bounds.y + y < ink.getHeight(); y++) {
            for(int x=Math.max(0, -bounds.x); x<pixels.getWidth() && bounds.x + x < ink.getWidth(); x++) {
                if(pixels.get(x, y)) {
                    ink.set(bounds.x + x, bounds.y + y, true);
                }
            }
        }
    }



    /**
     * @param confirmation Asked at OK if the ink was changed, with this window
     *        and the ink marked, {@code null} if none: if not, it stays open.
     */
    public void setConfirmation(final BiPredicate<? super Component, Ink> confirmation) {
        this.confirmation = Objects.requireNonNull(confirmation);
    }

    /** @return If OK was chosen. */
    public boolean isConfirmed() {
        return confirmed;
    }

    /** @return The ink marked, {@code null} if none. */
    public Ink getInk() {
        return Ink.of(ink, 0, 0);
    }



    /**
     * @param key Selects the tool while the image has the focus.
     * @param hint Shown in the status line while it's selected.
     * @param activate Gets if the tool is in use; the one before is told
     *        first, so it releases the image before this one takes it.
     */
    private JToggleButton tool(final String name, final Icon icon, final char key, final String description,
            final String hint, final Consumer<Boolean> activate) {
        final JToggleButton button = Ribbon.tool(name, icon);
        button.setToolTipText(Ribbon.toolTip(name, String.valueOf(key), description));
        button.addItemListener(e -> {
            activate.accept(button.isSelected());
            if(button.isSelected()) {
                status.setText(" " + hint);
            }
        });
        tools.add(button);
        bindKey(name, () -> button.setSelected(true), key, Character.toLowerCase(key));
        return button;
    }

    private static JButton command(final String name, final Icon icon, final String toolTip, final Runnable runnable) {
        final JButton button = Ribbon.command(name, icon);
        button.setToolTipText(toolTip);
        button.addActionListener(e -> runnable.run());
        return button;
    }

    /**
     * A setting of a tool, as a number and with a slider below.
     *
     * @param unit Behind the number, {@code null} if none.
     */
    private static JPanel numberPanel(final String name, final String unit, final JSpinner spinner,
            final JSlider slider, final String toolTip) {
        final JFormattedTextField field = ((JSpinner.DefaultEditor)spinner.getEditor()).getTextField();
        // While typing already: the image is clicked next
        ((DefaultFormatter)field.getFormatter()).setCommitsOnValidEdit(true);
        final JPanel number = new JPanel(new FlowLayout(FlowLayout.CENTER, 4, 0));
        number.setOpaque(false);
        number.add(new JLabel(name));
        number.add(spinner);
        if(unit != null) {
            number.add(new JLabel(unit));
        }
        field.setToolTipText(toolTip);
        spinner.setToolTipText(toolTip);
        slider.setToolTipText(toolTip);
        slider.setOpaque(false);
        slider.setFocusable(false);
        slider.setPreferredSize(new Dimension(number.getPreferredSize().width, slider.getPreferredSize().height));
        final JPanel panel = new JPanel(new BorderLayout(0, 4));
        panel.setOpaque(false);
        panel.setBorder(BorderFactory.createEmptyBorder(4, 2, 0, 2));
        panel.add(number, BorderLayout.NORTH);
        panel.add(slider, BorderLayout.CENTER);
        return panel;
    }

    private void diameterChanged() {
        brush.setDiameter((Integer)diameterSpinner.getValue());
        if(toDiameter(diameterSlider.getValue()) != brush.getDiameter()) {
            diameterSlider.setValue(toSlider(brush.getDiameter()));
        }
    }

    private int toDiameter(final int slider) {
        return (int)Math.round(Math.pow(BrushTool.MAX_DIAMETER, slider / (double)diameterSlider.getMaximum()));
    }

    private int toSlider(final int diameter) {
        return (int)Math.round(diameterSlider.getMaximum() * Math.log(diameter) / Math.log(BrushTool.MAX_DIAMETER));
    }

    private void setBrushMode(final BrushTool.Mode mode, final boolean on) {
        if(on) {
            brush.setMode(mode);
        } else if(brush.getMode() == mode) {
            brush.setMode(null);
        }
    }

    /**
     * On the image: [ and ] change the brush size, D, F and Delete (or
     * Backspace) detect, fill and erase the selected area. In the whole
     * window: Escape goes back to the hand, then closes; Ctrl + A, Ctrl + D
     * and Ctrl + Shift + I select all, nothing and the inverse; Ctrl + Z
     * undoes, Ctrl + Y and Ctrl + Shift + Z redo.
     */
    private void installKeys() {
        bindKey("smallerBrush", () -> stepDiameter(-1), '[');
        bindKey("largerBrush", () -> stepDiameter(+1), ']');
        bindKey("detect", this::detect, 'D', 'd');
        bindKey("fillSelected", () -> changeSelected(true), 'F', 'f');
        bindKey("eraseSelected", () -> changeSelected(false));
        final InputMap imageKeys = viewer.getView().getInputMap(JComponent.WHEN_FOCUSED);
        imageKeys.put(KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0), "eraseSelected");
        imageKeys.put(KeyStroke.getKeyStroke(KeyEvent.VK_BACK_SPACE, 0), "eraseSelected");
        installUndoKeys(getRootPane());
        final InputMap keys = getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
        keys.put(KeyStroke.getKeyStroke(KeyEvent.VK_A, InputEvent.CTRL_DOWN_MASK), "selectAll");
        keys.put(KeyStroke.getKeyStroke(KeyEvent.VK_D, InputEvent.CTRL_DOWN_MASK), "deselect");
        keys.put(KeyStroke.getKeyStroke(KeyEvent.VK_I, InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK),
                "invertSelection");
        final ActionMap actions = getRootPane().getActionMap();
        actions.put("selectAll", LayeredImagePanel.createAction("selectAll", null, () -> select(selection::selectAll)));
        actions.put("deselect", LayeredImagePanel.createAction("deselect", null, () -> select(selection::deselect)));
        actions.put("invertSelection",
                LayeredImagePanel.createAction("invertSelection", null, () -> select(selection::invert)));
        keys.put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "escape");
        getRootPane().getActionMap().put("escape", LayeredImagePanel.createAction("escape", null, () -> {
            if(!isIdle()) {
                return;
            }
            if(handTool.isSelected()) {
                cancel();
            } else {
                handTool.setSelected(true);
            }
        }));
    }

    /** Ctrl + Z, Ctrl + Y and Ctrl + Shift + Z anywhere in a window. */
    private void installUndoKeys(final JRootPane rootPane) {
        final InputMap keys = rootPane.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
        keys.put(KeyStroke.getKeyStroke(KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK), "undo");
        keys.put(KeyStroke.getKeyStroke(KeyEvent.VK_Y, InputEvent.CTRL_DOWN_MASK), "redo");
        keys.put(KeyStroke.getKeyStroke(KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK), "redo");
        rootPane.getActionMap().put("undo", LayeredImagePanel.createAction("undo", null, this::undo));
        rootPane.getActionMap().put("redo", LayeredImagePanel.createAction("redo", null, this::redo));
    }

    /** Runs it when one of the characters is typed on the image. */
    private void bindKey(final String name, final Runnable runnable, final char... typed) {
        for(final char c : typed) {
            viewer.getView().getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(c), name);
        }
        viewer.getView().getActionMap().put(name, LayeredImagePanel.createAction(name, null, runnable));
    }

    /** Steps the diameter by about 10 %, at least 1 px. */
    private void stepDiameter(final int direction) {
        final int diameter = (Integer)diameterSpinner.getValue();
        final int step = Math.max(1, diameter / 10);
        diameterSpinner.setValue(Math.max(BrushTool.MIN_DIAMETER,
                Math.min(BrushTool.MAX_DIAMETER, diameter + direction * step)));
    }

    /** @return The image's values as binarised (channel or ink colours), for the wand; cached. */
    private byte[] getWandValues() {
        final ValueSource source = settings.getSource();
        if(wandValues == null || !source.equals(wandSource)) {
            setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
            try {
                wandValues = Thresholder.values(image, source);
                wandSource = source;
            } finally {
                setCursor(null);
            }
        }
        return wandValues;
    }



    /** @return If nothing is changing the ink right now (e.g. a brush stroke). */
    private boolean isIdle() {
        return !recorder.isRecording() && !brush.isStroking()
                && selectors.stream().noneMatch(SelectionTool::isDragging);
    }

    /** Changes the selection with a command. */
    private void select(final Runnable change) {
        if(isIdle()) {
            change.run();
        }
    }

    private void undo() {
        if(isIdle() && history.canUndo()) {
            history.undo();
            updateUndo();
        }
    }

    private void redo() {
        if(isIdle() && history.canRedo()) {
            history.redo();
            updateUndo();
        }
    }

    private void addEdit(final UndoableEdit edit) {
        history.addEdit(edit);
        updateUndo();
    }

    private void updateUndo() {
        undoButton.setEnabled(history.canUndo());
        redoButton.setEnabled(history.canRedo());
        undoButton.setToolTipText(history.getUndoPresentationName() + " (Ctrl + Z)");
        redoButton.setToolTipText(history.getRedoPresentationName() + " (Ctrl + Y)");
    }

    /** Shows what can be done now. */
    private void selectionChanged() {
        transcribe.setEnabled(!selection.isEmpty());
        fillButton.setEnabled(!selection.isEmpty());
        eraseButton.setEnabled(!selection.isEmpty());
        status.setText(selection.isEmpty() ? " Nothing selected: the tools work everywhere"
                : String.format(Locale.ROOT, " Selected %,d px · D: detect ink · F: fill · Delete: erase"
                        + " · pen & eraser work inside only · Ctrl + D: deselect", selection.count()));
    }

    /**
     * Detects the ink in the selection, or in the whole image if nothing is
     * selected, in a modal dialog; on OK it replaces the ink marked there
     * (one undoable edit).
     */
    private void detect() {
        if(!isIdle()) {
            return;
        }
        recorder.begin();
        try {
            final BinarizeDialog dialog;
            setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
            try {
                final Bitmap area = selection.getArea();
                final Rectangle region = area.bounds();
                dialog = new BinarizeDialog(this, image, region, area.crop(region), ink, settings, what);
            } finally {
                setCursor(null);
            }
            dialog.setVisible(true);
            if(dialog.isConfirmed()) {
                inkLayer.setOpacity(settings.getOpacity());
                inkLayer.setVisible(true);
                inkLayer.contentChanged();
            }
        } finally {
            recorder.end("Detect ink");
        }
    }

    /**
     * Makes all of the selection ink or paper, as one undoable edit; nothing
     * if nothing is selected.
     */
    private void changeSelected(final boolean value) {
        if(!isIdle() || selection.isEmpty()) {
            return;
        }
        final long before = ink.count();
        recorder.begin();
        if(value) {
            ink.or(selection.getLimit());
        } else {
            ink.andNot(selection.getLimit());
        }
        recorder.end(value ? "Fill" : "Erase");
        inkLayer.contentChanged();
        status.setText(String.format(Locale.ROOT, value ? " Filled %,d px" : " Erased %,d px",
                Math.abs(ink.count() - before)));
    }

    private void verify() {
        if(regionsDialog == null) {
            regionsDialog = new RegionsDialog(this, viewer, recorder, inkLayer);
            installUndoKeys(regionsDialog.getRootPane());
            // Top right of the image, covering as little of it as possible
            regionsDialog.setLocation(getX() + getWidth() - regionsDialog.getWidth() - 24,
                    viewer.getLocationOnScreen().y + 8);
        }
        regionsDialog.setVisible(true);
        regionsDialog.toFront();
    }

    private void confirm() {
        if(!isIdle() || !ink.contentEquals(inkBefore) && !confirmation.test(this, getInk())) {
            return;
        }
        confirmed = true;
        close();
    }

    /** Closes without taking the ink, after asking if it was changed. */
    private void cancel() {
        if(!isIdle()) {
            return;
        }
        if(ink.contentEquals(inkBefore) || Question.confirmDiscard(this, "Ink of " + what)) {
            close();
        }
    }

    private void close() {
        if(regionsDialog != null) {
            regionsDialog.dispose();
        }
        dispose();
    }
}
