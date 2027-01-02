package ahnung.evidence;

import ahnung.Buttons;
import ahnung.EditorDialog;
import ahnung.Help;
import ahnung.Question;
import ahnung.TextRenderer;
import ahnung.ink.Ink;
import ahnung.schema.Attribute;
import ahnung.schema.Schema;
import ahnung.schema.SchemaMigration;
import ahnung.schema.Type;
import betterswing.blobs.ImmutableFileBlob;
import betterswing.editor.Confirmed;
import betterswing.editor.EditorComponent;
import betterswing.editor.InvalidInputException;
import betterswing.text.NullableTextField;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GraphicsConfiguration;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSeparator;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;



/**
 * What an evidence is, a page or a document: a page's image, and its
 * evidence type with the type's values, a form like the object form; the image
 * is shown in the evidence dialog. Any of them may be left out.
 * Below them the evidence's own attributes, those its type hasn't got, e.g.
 * who took the photo: added with "＋ Attribute…", without changing the schema.
 * Nothing is filled in or suggested but the name of an image's file: everything
 * else is read from the evidence.
 * <p>
 * They are entered completely when the evidence is added and corrected later
 * only on purpose ({@link #showCorrectDialog}): the knowledge deduced from the
 * evidence relies on them. So the evidence dialog shows them locked, only the
 * note below them can always be written. The ink stating a value is marked on
 * the image, ✒ beside it, like that of objects; if they're locked, every change
 * of it is confirmed too. That of a document is marked on the page shown.
 */
public class TypePanel<E extends Evidence> extends JPanel implements EditorComponent<E> {

    private static final Object NONE = new Object() {
        @Override
        public String toString() {
            return "None";
        }
    };



    private static final class ValueRow {
        final String name;
        /** whether it's one of the evidence's own attributes, not its type's */
        final boolean own;
        final NullableTextField field;

        ValueRow(final String name, final boolean own, final NullableTextField field) {
            this.name = name;
            this.own = own;
            this.field = field;
        }
    }



    private final Schema schema;
    /** in the evidence dialog, not in one of its own */
    private final boolean embedded;
    private E initial = null;
    /** a page's, null until {@link #set} */
    private Image image = null;
    /** id of the page shown, null if there is none; only its ink can be marked and selected */
    private String shownPage = null;
    private Consumer<Image> imageListener = loaded -> { };

    private final JButton btLoad = new JButton("📂");
    private final JButton btSave = new JButton("💾");
    private final JComboBox<Object> cbType;
    private final JPanel pForm = new JPanel(new GridBagLayout());
    private final List<ValueRow> rows = new ArrayList<>();
    /** values entered per type while the dialog is open: switching back keeps them */
    private final Map<String, Map<String, String>> entered = new HashMap<>();
    /** the evidence's own attributes, those the shown type hasn't got, in their order: name to value, null if unknown */
    private final Map<String, String> own = new LinkedHashMap<>();
    /** the ink stating the values entered per type, kept while a value is being retyped */
    private final Map<String, Map<String, PageInk>> enteredInk = new HashMap<>();
    /** the ink stating the own attributes' values */
    private final Map<String, PageInk> ownInk = new HashMap<>();
    /** the attribute of the selected ink: of the focused field, or the one edited; null if none */
    private String inkAttribute = null;
    private Runnable inkListener = () -> { };
    private Runnable inkSelectionListener = () -> { };
    /** null if there is no image to mark ink on */
    private InkEditing inkEditing = null;
    /** the ✒ buttons of the shown form, by attribute; only when embedded */
    private final Map<String, InkButton> inkButtons = new HashMap<>();
    /** only shown when embedded */
    private final NoteArea taNote = new NoteArea(3, 12);
    /** attribute whose field gets the focus when the form is shown next */
    private String focusAttribute = null;
    /** a {@link Type} or {@link #NONE} */
    private Object shownType = NONE;
    private boolean editable = true;
    /** only the note can be edited */
    private boolean locked = false;



    /**
     * In a dialog of its own, without the note.
     *
     * @param schema schema with the evidence types
     */
    public TypePanel(final Schema schema) throws NullPointerException {
        this(schema, false);
    }

    /**
     * @param schema schema with the evidence types
     * @param embedded whether it's part of the evidence dialog, with the note
     */
    TypePanel(final Schema schema, final boolean embedded) throws NullPointerException {
        super(new BorderLayout());
        this.schema = Objects.requireNonNull(schema);
        this.embedded = embedded;

        btLoad.setToolTipText("Load another image");
        btLoad.addActionListener(e -> {
            final ImmutableFileBlob file = ImageFiles.chooseImage(this);
            if(file != null) {
                setFileName(file.getFileName());
                image = Image.of(file);
                imageListener.accept(image);
            }
        });
        btSave.setToolTipText("Save the image as file");
        btSave.addActionListener(e -> ImageFiles.save(this, getShown().getValues().get(Evidence.FILE_NAME), image));

        final DefaultComboBoxModel<Object> model = new DefaultComboBoxModel<>();
        model.addElement(NONE);
        for(final Type type : schema.getEvidenceTypes()) {
            model.addElement(type);
        }
        cbType = new JComboBox<>(model);
        cbType.setRenderer(new TextRenderer<>(item -> item instanceof Type ? ((Type)item).getName() : String.valueOf(item)));
        cbType.setToolTipText(schema.getEvidenceTypes().isEmpty()
                ? "Define evidence types in the schema to describe what evidence is"
                : "What this evidence is");
        cbType.addActionListener(e -> showType(cbType.getSelectedItem()));
        add(pForm, BorderLayout.NORTH);
        showType(NONE);
    }



    /** Adds a label and its component as the next row of the form. */
    private static void addRow(final JPanel form, final GridBagConstraints c,
                               final JComponent label, final JComponent component) {
        c.gridx = 0;
        c.weightx = 0;
        c.fill = GridBagConstraints.NONE;
        form.add(label, c);
        c.gridx = 1;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        form.add(component, c);
        ++c.gridy;
    }

    /** Keeps the shown values for switching back and for the own attributes. */
    private void remember() {
        final Map<String, String> typeValues = new HashMap<>();
        for(final ValueRow row : rows) {
            final String value = row.field.get();
            if(row.own) {
                own.put(row.name, value);
            } else if(value != null) {
                typeValues.put(row.name, value);
            }
        }
        if(shownType instanceof Type) {
            entered.put(((Type)shownType).getName(), typeValues);
        }
    }

    /** Shows the type chosen: own attributes it has are its attributes now. */
    private void showType(final Object typeItem) {
        remember();
        shownType = typeItem;
        if(typeItem instanceof Type) {
            final Type type = (Type)typeItem;
            final Map<String, String> values = entered.computeIfAbsent(type.getName(), t -> new HashMap<>());
            for(final String attribute : new ArrayList<>(own.keySet())) {
                if(type.getAttribute(attribute) != null) {
                    final String value = own.remove(attribute);
                    if(!isBlank(value)) {
                        values.put(attribute, value);
                    }
                    final PageInk ink = ownInk.remove(attribute);
                    if(ink != null) {
                        typeInk().put(attribute, ink);
                    }
                }
            }
        }
        showForm();
    }

    /** @param fileName that of another image loaded, nullable */
    private void setFileName(final String fileName) {
        remember();
        if(shownType instanceof Type && ((Type)shownType).getAttribute(Evidence.FILE_NAME)!=null) {
            entered.get(((Type)shownType).getName()).put(Evidence.FILE_NAME, fileName);
        } else {
            own.put(Evidence.FILE_NAME, fileName);
        }
        showForm();
    }

    /**
     * Shows the image's button and the form of the shown type: one row per
     * attribute, then the evidence's own attributes and the note. If they
     * can't be entered only the values the evidence has, like the object form.
     */
    private void showForm() {
        final boolean entering = isEntering();
        rows.clear();
        inkButtons.clear();
        pForm.removeAll();
        final GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(3, 6, 3, 6);
        c.anchor = GridBagConstraints.LINE_START;
        c.gridy = 0;
        if(!isDocument()) {
            final JPanel pImage = new JPanel(new BorderLayout());
            pImage.add(entering ? btLoad : btSave, BorderLayout.WEST);
            addRow(pForm, c, new JLabel("Image"), pImage);
        }
        final JPanel pType = new JPanel(new BorderLayout(4, 0));
        if(entering) {
            pType.add(cbType, BorderLayout.CENTER);
        } else {
            final JTextField tfType = new JTextField(shownType instanceof Type
                    ? ((Type)shownType).getName() : String.valueOf(shownType));
            tfType.setEditable(false);
            pType.add(tfType, BorderLayout.CENTER);
        }
        if(!embedded) {
            pType.add(Help.button(Help.Topic.ADDING), BorderLayout.EAST);
        }
        addRow(pForm, c, new JLabel("Type"), pType);
        if(shownType instanceof Type) {
            final Type type = (Type)shownType;
            final Map<String, String> values = entered.getOrDefault(type.getName(), Collections.emptyMap());
            for(final Attribute attribute : type.getAttributes()) {
                final String value = values.get(attribute.getName());
                if(!entering && isBlank(value)) {
                    continue; //a summary: what the evidence states
                }
                final JLabel label = new JLabel(attribute.getName());
                final ValueRow row = createRow(attribute.getName(), value, false);
                label.setLabelFor(row.field);
                rows.add(row);
                addRow(pForm, c, label, withButtons(row, null));
            }
        }

        JComponent focus = null;
        boolean separated = rows.isEmpty();
        for(final Map.Entry<String, String> entry : own.entrySet()) {
            final String name = entry.getKey(), value = entry.getValue();
            if(!entering && isBlank(value)) {
                continue;
            }
            if(!separated) { //the type's attributes above a line
                separated = true;
                c.gridx = 0;
                c.gridwidth = 2;
                c.fill = GridBagConstraints.HORIZONTAL;
                pForm.add(new JSeparator(), c);
                c.gridwidth = 1;
                ++c.gridy;
            }
            final JLabel label = new JLabel(name);
            label.setToolTipText("This evidence's own: its type hasn't got it");
            final ValueRow row = createRow(name, value, true);
            label.setLabelFor(row.field);
            rows.add(row);
            JButton btRemove = null;
            if(entering) {
                btRemove = Buttons.small("－", "Remove the attribute " + name);
                btRemove.addActionListener(e -> onRemoveAttribute(name));
            }
            addRow(pForm, c, label, withButtons(row, btRemove));
            if(name.equals(focusAttribute)) {
                focus = row.field;
            }
        }
        focusAttribute = null;
        if(entering) {
            final JButton btAttribute = Buttons.small("＋ Attribute…",
                    "Add an attribute the type hasn't got, to this evidence only");
            btAttribute.addActionListener(e -> onAddAttribute());
            c.gridx = 1;
            c.fill = GridBagConstraints.NONE;
            pForm.add(btAttribute, c);
            ++c.gridy;
        }
        if(embedded && (editable || taNote.get()!=null)) {
            addRow(pForm, c, new JLabel("Note"), taNote);
        }
        pForm.revalidate();
        pForm.repaint();
        if(!getPageInk().containsKey(inkAttribute) && !inkButtons.containsKey(inkAttribute)) {
            inkAttribute = null;
        }
        inkChanged();
        fitWindow();
        if(focus != null) {
            SwingUtilities.invokeLater(focus::requestFocusInWindow);
        }
    }

    /**
     * Beside the image its ink can be marked, whether the value is locked or
     * not. A file's name isn't written on the image.
     *
     * @param btRemove null if there is none
     * @return the row's field with its buttons
     */
    private JComponent withButtons(final ValueRow row, final JButton btRemove) {
        final JPanel pRowButtons = new JPanel(new GridLayout(1, 0, 2, 0));
        if(embedded) {
            row.field.addFocusListener(new FocusAdapter() {
                @Override
                public void focusGained(final FocusEvent e) {
                    selectInk(row.name);
                }
            });
            if(editable && !row.name.equals(Evidence.FILE_NAME)) {
                final InkButton btInk = new InkButton(row.name, false, () -> onEditInk(row));
                inkButtons.put(row.name, btInk);
                pRowButtons.add(btInk);
            }
        }
        if(btRemove != null) {
            pRowButtons.add(btRemove);
        }
        if(pRowButtons.getComponentCount() == 0) {
            return row.field;
        }
        final JPanel panel = new JPanel(new BorderLayout(4, 0));
        panel.add(row.field, BorderLayout.CENTER);
        panel.add(pRowButtons, BorderLayout.EAST);
        return panel;
    }

    /** Asks for the name of an attribute of this evidence only, not of its type. */
    private void onAddAttribute() {
        final String shown = entered().getTitle();
        final String title = "Add attribute to " + (shown!=null ? shown : isDocument() ? "the document" : "the evidence");
        final String name = Question.askName(this, title, "Name:", entered ->
                own.containsKey(entered) || shownType instanceof Type && ((Type)shownType).getAttribute(entered)!=null
                ? "The evidence already has an attribute " + entered + "."
                : Schema.isAttributeName(entered) ? null : Schema.NAME_RULE);
        if(name != null) {
            remember();
            own.put(name, null);
            focusAttribute = name;
            showForm();
        }
    }

    private void onRemoveAttribute(final String attribute) {
        remember();
        own.remove(attribute);
        ownInk.remove(attribute);
        showForm();
    }

    /**
     * The dialog follows the form when another type is chosen: as high as the
     * form, at least as wide, and on the screen.
     */
    private void fitWindow() {
        final Window window = embedded ? null : SwingUtilities.getWindowAncestor(this);
        if(window==null || !window.isShowing()) {
            return;
        }
        final Dimension preferred = window.getPreferredSize();
        final Rectangle bounds = window.getBounds();
        bounds.width = Math.max(bounds.width, preferred.width);
        bounds.height = preferred.height;
        final GraphicsConfiguration screen = window.getGraphicsConfiguration();
        final Insets taskbar = Toolkit.getDefaultToolkit().getScreenInsets(screen);
        final Rectangle usable = screen.getBounds();
        usable.x += taskbar.left;
        usable.y += taskbar.top;
        usable.width -= taskbar.left + taskbar.right;
        usable.height -= taskbar.top + taskbar.bottom;
        bounds.x = Math.max(usable.x, Math.min(bounds.x, usable.x + usable.width - bounds.width));
        bounds.y = Math.max(usable.y, Math.min(bounds.y, usable.y + usable.height - bounds.height));
        window.setBounds(bounds);
        window.validate();
    }

    private ValueRow createRow(final String name, final String value, final boolean own) {
        final NullableTextField tf = new NullableTextField(value, 14);
        tf.setCaretPosition(0); //shows the start of a long one
        tf.setEditable(isEntering());
        tf.setToolTipText(isEntering() ? null : Describer.plain(value)); //the field may be too narrow for it
        return new ValueRow(name, own, tf);
    }

    /** @param value nullable */
    private static boolean isBlank(final String value) {
        return value==null || value.trim().isEmpty();
    }

    /** @return the shown values, unknown ones left out */
    private Map<String, String> read() {
        final Map<String, String> values = new LinkedHashMap<>();
        for(final ValueRow row : rows) {
            final String value = row.field.get();
            if(value != null) {
                values.put(row.name, value);
            }
        }
        return values;
    }

    /** @return whether it's a document, without an image of its own */
    private boolean isDocument() {
        return initial instanceof Document;
    }

    /** What the with… methods of evidence return is of the same class. */
    @SuppressWarnings("unchecked")
    private static <E extends Evidence> E cast(final Evidence evidence) {
        return (E)evidence;
    }

    /** @return the evidence as entered */
    private E entered() {
        final Evidence entered = initial
                .withType(shownType instanceof Type ? ((Type)shownType).getName() : null, read())
                .withPageInk(getPageInk()).withNote(embedded ? taNote.get() : initial.getNote());
        return cast(entered instanceof Page ? ((Page)entered).withImage(image) : entered);
    }

    void appendTranscription(final String text) {
        final String previous = taNote.get();
        taNote.set(previous == null ? text : previous + "\n\n" + text);
        taNote.requestFocusInWindow();
    }

    /** @return the evidence as shown, not checked */
    E getShown() {
        return locked ? cast(initial.withPageInk(getPageInk()).withNote(taNote.get())) : entered();
    }



    /** @return the ink of the shown type's attributes, to change it */
    private Map<String, PageInk> typeInk() {
        return enteredInk.computeIfAbsent(shownType instanceof Type ? ((Type)shownType).getName() : null,
                t -> new HashMap<>());
    }

    /** @return attribute name to the ink marked, also of values being retyped */
    Map<String, PageInk> getPageInk() {
        final Map<String, PageInk> ink = new LinkedHashMap<>(typeInk());
        ink.putAll(ownInk);
        return ink;
    }

    /** @return attribute name to the ink marked on the page shown */
    Map<String, Ink> getInk() {
        return PageInk.on(getPageInk(), shownPage);
    }

    /** @return id of the page shown, null if there is none */
    String getShownPage() {
        return shownPage;
    }

    /**
     * Another page of the document is shown: ink on others isn't selected any more.
     *
     * @param pageId id of the page, null if there is none
     */
    void setShownPage(final String pageId) {
        shownPage = pageId;
        final PageInk selected = getSelectedInk();
        if(selected!=null && !selected.getPageId().equals(pageId)) {
            inkAttribute = null;
        }
    }

    /** The field got the focus: its ink is selected. */
    private void selectInk(final String attribute) {
        if(!attribute.equals(inkAttribute)) {
            inkAttribute = attribute;
            inkSelectionListener.run();
            inkChanged();
        }
    }

    /** Ink elsewhere is selected instead. The listener isn't told. */
    void deselectInk() {
        inkAttribute = null;
    }

    /** ✒: edits the value's ink, on the page it's on if it's marked already. */
    private void onEditInk(final ValueRow row) {
        selectInk(row.name); //the page with its ink is shown then
        if(inkEditing == null) {
            return;
        }
        final Map<String, PageInk> all = row.own ? ownInk : typeInk();
        inkEditing.edit(row.name + " of this " + (isDocument() ? "document" : "evidence"),
                getInk().get(row.name), (window, ink) -> confirmInk(window, row.name, all.get(row.name), ink),
                isEntering() ? row.field::set : null, ink -> {
            if(ink != null) {
                all.put(row.name, new PageInk(shownPage, ink));
            } else {
                all.remove(row.name);
            }
            inkChanged();
        });
        row.field.requestFocusInWindow(); //its ink stays selected
    }

    /** @return whether to take the ink: that of stored evidence is only changed on purpose */
    private boolean confirmInk(final Component parent, final String attribute, final PageInk before, final Ink ink) {
        final String change = inkChange(attribute, before, ink!=null ? new PageInk(shownPage, ink) : null);
        return !locked || change==null || confirm(parent, "Change ink of " + attribute,
                "The ink shows where this was read from " + initial + ",\n"
                + "as entered when it was added. Change it only on purpose:",
                Collections.singletonList(change), "Change", "Back") == 0;
    }

    private void inkChanged() {
        final Map<String, PageInk> ink = getPageInk();
        inkButtons.forEach((attribute, button) -> button.showMarked(inkEditing != null, ink.containsKey(attribute)));
        inkListener.run();
    }

    /** @param listener told when ink or the selected ink changes */
    void setInkListener(final Runnable listener) {
        inkListener = Objects.requireNonNull(listener);
    }

    /** @param listener told when ink here gets selected, before the ink listener */
    void setInkSelectionListener(final Runnable listener) {
        inkSelectionListener = Objects.requireNonNull(listener);
    }

    /** @param editing edits ink on the image, null if there is no image */
    void setInkEditing(final InkEditing editing) {
        inkEditing = editing;
        inkChanged();
    }

    /** @return the ink of the focused value or the one edited last, maybe on another page; null if none */
    PageInk getSelectedInk() {
        return inkAttribute!=null ? getPageInk().get(inkAttribute) : null;
    }

    /** @return the attribute whose ink is at the pixel of the image, null if there is none */
    String getAttributeAt(final int x, final int y) {
        for(final Map.Entry<String, Ink> entry : getInk().entrySet()) {
            if(entry.getValue().contains(x, y)) {
                return entry.getKey();
            }
        }
        return null;
    }

    /** Goes to the value of the attribute and selects its ink. */
    void selectAttribute(final String attribute) {
        selectInk(attribute);
        for(final ValueRow row : rows) {
            if(row.name.equals(attribute)) {
                row.field.requestFocusInWindow();
            }
        }
    }



    /** @return whether what it is can be entered, not only the note */
    private boolean isEntering() {
        return editable && !locked;
    }

    /** Viewing shows only what the evidence has, like the object form. */
    @Override
    public void setEditable(final boolean editable) {
        remember();
        this.editable = editable;
        taNote.setEditable(editable);
        showForm();
    }

    /** @param locked whether only the note can be edited: what it is was entered before */
    void setLocked(final boolean locked) {
        remember();
        this.locked = locked;
        showForm();
    }

    /** @param listener gets the image when another one is loaded */
    void setImageListener(final Consumer<Image> listener) {
        this.imageListener = Objects.requireNonNull(listener);
    }

    /** Puts the focus where to start entering: the type, else the first value missing. */
    void focusStart() {
        JComponent start = cbType;
        if(shownType!=NONE || cbType.getItemCount()==1) {
            for(final ValueRow row : rows) {
                if(isBlank(row.field.get())) {
                    start = row.field;
                    break;
                }
            }
        }
        start.requestFocusInWindow();
    }

    @Override
    public boolean isDirty() {
        return initial!=null && !getShown().equals(initial);
    }

    /**
     * @return the evidence with the entered image, type, values and note, and
     *         the ink marked; its objects as they were set
     * @throws InvalidInputException if a value whose ink is marked beside the
     *         image is missing
     */
    @Override
    public E get() throws InvalidInputException {
        if(locked) {
            return getShown();
        }
        final E evidence = entered();
        for(final ValueRow row : rows) {
            if(embedded && getPageInk().containsKey(row.name) && !evidence.getValues().containsKey(row.name)) {
                throw new InvalidInputException("The ink of the evidence's " + row.name + " is marked, but it has"
                        + " no value: enter it, or erase its ink with ✒.", row.field, null);
            }
        }
        return evidence;
    }

    /** Shows the evidence fitted to the schema's evidence types. */
    @Override
    public void set(final E evidence) {
        initial = Objects.requireNonNull(evidence);
        shownPage = evidence instanceof Page ? evidence.getId() : null;
        image = evidence instanceof Page ? ((Page)evidence).getImage() : null;
        taNote.set(evidence.getNote());
        entered.clear();
        own.clear();
        enteredInk.clear();
        ownInk.clear();
        inkAttribute = null;
        rows.clear();
        shownType = NONE;
        final Evidence fitted = SchemaMigration.conform(schema, evidence);
        final Type type = fitted.getType()!=null ? schema.getEvidenceType(fitted.getType()) : null;
        final Map<String, String> typeValues = new HashMap<>();
        fitted.getValues().forEach((attribute, value) ->
                (type!=null && type.getAttribute(attribute)!=null ? typeValues : own).put(attribute, value));
        if(type != null) {
            entered.put(type.getName(), typeValues);
        }
        for(final Map.Entry<String, PageInk> ink : fitted.getPageInk().entrySet()) {
            (own.containsKey(ink.getKey()) ? ownInk
                    : enteredInk.computeIfAbsent(type.getName(), t -> new HashMap<>()))
                    .put(ink.getKey(), ink.getValue());
        }
        cbType.setSelectedItem(type!=null ? type : NONE); //shows it
    }



    /**
     * @return the differences for the user besides the note, e.g.
     *         "page: 12 → 13" or "page: ink marked", empty if there are none
     */
    public static List<String> changes(final Evidence before, final Evidence after) {
        return changes(before, after, before.getPageInk().keySet());
    }

    /** @param marked the attributes whose ink is lost with their value */
    private static List<String> changes(final Evidence before, final Evidence after, final Set<String> marked) {
        final List<String> changes = new ArrayList<>();
        if(before instanceof Page && !((Page)before).getImage().equals(((Page)after).getImage())) {
            changes.add("Image: replaced by another one");
        }
        if(!Objects.equals(before.getType(), after.getType())) {
            changes.add("Type: " + text(before.getType()) + " → " + text(after.getType()));
        }
        final Set<String> attributes = new LinkedHashSet<>(before.getValues().keySet());
        attributes.addAll(after.getValues().keySet());
        for(final String attribute : attributes) {
            final String a = before.getValues().get(attribute);
            final String b = after.getValues().get(attribute);
            if(!Objects.equals(a, b)) {
                changes.add(attribute + ": " + value(a) + " → " + value(b)
                        + (b==null && marked.contains(attribute) ? ", its marked ink is lost" : ""));
            }
            final String ink = inkChange(attribute, before.getPageInk().get(attribute), after.getPageInk().get(attribute));
            if(b!=null && ink!=null) {
                changes.add(ink);
            }
        }
        return changes;
    }

    /** @return the difference for the user, null if there is none */
    private static String inkChange(final String attribute, final PageInk before, final PageInk after) {
        return Objects.equals(before, after) ? null
               : attribute + ": ink " + (before==null ? "marked" : after==null ? "erased" : "changed");
    }

    private static String text(final String s) {
        return s!=null && !s.isEmpty() ? s : "—";
    }

    private static String value(final String value) {
        return value!=null ? "\"" + value + '"' : "—";
    }

    /**
     * Lets the user correct image, type and values, and makes them
     * confirm every change: it was entered from the evidence when it was
     * added.
     *
     * @param parent the dialog is centred on it, e.g. beside the image
     * @param stored the evidence as stored
     * @param shown what to show, e.g. an earlier correction
     * @return the corrected evidence, with the note of what was shown and
     *         the ink of the values it still has; empty if cancelled
     */
    public static <E extends Evidence> Confirmed<E>
        showCorrectDialog(final Component parent, final Schema schema,
                          final E stored, final E shown) {
        E current = shown;
        while(true) {
            final TypePanel<E> panel = new TypePanel<>(schema);
            panel.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));
            Help.install(panel, Help.Topic.ADDING);
            panel.set(current);
            final Confirmed<E> edited = EditorDialog.showEditDialog(parent,
                    "Correct type and attributes" + (stored.getLabel()!=null ? ": " + stored : ""), panel);
            if(edited.isEmpty()) {
                return edited;
            }
            current = cast(edited.get().withPageInk(shown.getPageInk())); //also of a value emptied before going back
            if(current.equals(shown)) {
                return new Confirmed<>(shown); //what was corrected before is confirmed already
            }
            final Set<String> marked = new LinkedHashSet<>(stored.getPageInk().keySet());
            marked.addAll(shown.getPageInk().keySet());
            final List<String> changes = changes(stored, current, marked);
            if(changes.isEmpty()) {
                return new Confirmed<>(cast(stored.withNote(current.getNote())));
            }
            final int answer = confirm(parent, "Correct type and attributes",
                    "Type and attributes were entered from "
                    + stored.getMention() + " when it was added,\n"
                    + "everything deduced from it relies on them. Correct only mistakes:",
                    changes, "Correct", "Back", "Cancel");
            if(answer == 0) {
                return new Confirmed<>(current);
            } else if(answer != 1) {
                return new Confirmed<>();
            }
        }
    }

    /**
     * Makes the user confirm what changed.
     *
     * @param actions the buttons: the first one confirms, the second one is
     *        the harmless one, chosen with Enter
     * @return the index of the one chosen, -1 if it was closed
     */
    private static int confirm(final Component parent, final String title, final String text,
                               final List<String> changes, final String... actions) {
        final StringBuilder list = new StringBuilder();
        for(final String change : changes) {
            list.append("• ").append(change).append('\n');
        }
        final JTextArea taChanges = new JTextArea(list.toString().trim(),
                Math.min(10, changes.size()), 50);
        taChanges.setEditable(false);
        return JOptionPane.showOptionDialog(parent, new Object[]{text, new JScrollPane(taChanges)}, title,
                JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, actions, actions[1]);
    }
}
