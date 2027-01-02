package ahnung.evidence;

import ahnung.Buttons;
import ahnung.Help;
import ahnung.Question;
import ahnung.TextRenderer;
import ahnung.graph.GraphPreview;
import ahnung.ink.Ink;
import ahnung.ink.InkEditor;
import ahnung.schema.Attribute;
import ahnung.schema.Schema;
import ahnung.schema.Type;
import betterswing.collections.ListModifications;
import betterswing.collections.lists.ArrayListModel;
import betterswing.editor.EditorComponent;
import betterswing.editor.InvalidInputException;
import betterswing.text.NullableTextField;
import java.awt.BorderLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.FocusListener;
import java.awt.event.HierarchyEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.StringJoiner;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JSeparator;
import javax.swing.JSplitPane;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;



/**
 * Builds the local knowledge of one evidence: objects with their values and
 * references to each other. The schema's object types suggest types and
 * attributes, but objects may have any. The ink stating a value can
 * be marked on the image: ✒ opens the evidence panel's {@link InkEditor},
 * the evidence panel shows the ink.
 */
public class SnippetPanel extends JPanel implements EditorComponent<Snippet> {

    /** attribute, value, ? and ✒, － */
    private static final int FORM_COLUMNS = 4;

    private static final Object NONE = new Object() {
        @Override
        public String toString() {
            return "<null>";
        }
    };

    /** Value type of a new attribute: refers to objects of a type not listed. */
    private static final String OTHER_TYPE = "Other type…";



    /** Mutable working copy of an instance. */
    private static final class Draft {
        /** id in the snippet that was set, -1 if new */
        final int originalId;
        int id;
        String typeName;
        final Map<String, Object> values = new LinkedHashMap<>();
        /** attributes the type hasn't got, shown also while they're empty: whether they refer to objects */
        final Map<String, Boolean> added = new LinkedHashMap<>();
        /** type of the objects an added attribute refers to */
        final Map<String, String> targets = new LinkedHashMap<>();
        /** the ink stating a value, kept while the value is being retyped */
        final Map<String, Ink> ink = new LinkedHashMap<>();
        /** null if there is none */
        String note = null;

        Draft(final int originalId, final int id, final String typeName) {
            this.originalId = originalId;
            this.id = id;
            this.typeName = typeName;
        }

        Instance toInstance() {
            return new Instance(id, typeName, values, ink, note);
        }

        void put(final String attribute, final Object value) {
            if(value != null) {
                values.put(attribute, value);
            } else {
                values.remove(attribute);
            }
        }
    }



    private final Schema schema;
    private final ArrayListModel<Draft> drafts = new ArrayListModel<>();
    /** write the fields of the shown form into its draft */
    private final List<Runnable> editors = new ArrayList<>();
    private Snippet initial = Snippet.EMPTY;
    private Draft shown = null;
    /** attribute whose editor gets the focus when the form is shown next */
    private String focusAttribute = null;
    private int nextId = 1;
    private boolean editable = true;
    private boolean adjusting = false;

    /** the object of the selected ink: of the focused field, or the one edited */
    private Draft inkDraft = null;
    /** the attribute of the selected ink, null if none */
    private String inkAttribute = null;
    private Runnable inkListener = () -> { };
    private Runnable inkSelectionListener = () -> { };
    /** null if there is no image to mark ink on */
    private InkEditing inkEditing = null;
    /** the ✒ buttons of the shown form, by attribute */
    private final Map<String, InkButton> inkButtons = new LinkedHashMap<>();
    /** the value editors of the shown form, by attribute */
    private final Map<String, JComponent> fields = new LinkedHashMap<>();

    private final JList<Draft> lObjects = new JList<>(drafts);
    private final JButton btAdd = Buttons.small("＋", "Add object");
    private final JButton btUp = Buttons.small("˄", "Up");
    private final JButton btDown = Buttons.small("˅", "Down");
    private final JButton btRemove = Buttons.small("－", "Remove object");
    /** the buttons below the objects, only when editable */
    private final JComponent pControls = Buttons.row(Arrays.asList(btAdd, btRemove), Arrays.asList(btUp, btDown));
    private final JPanel pForm = new JPanel(new GridBagLayout());
    private final GraphPreview pPreview = new GraphPreview();



    public SnippetPanel(final Schema schema) throws NullPointerException {
        super(new BorderLayout(0, 6));
        this.schema = Objects.requireNonNull(schema);

        //objects
        lObjects.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        lObjects.setCellRenderer(new TextRenderer<Draft>(this::describe));
        lObjects.addListSelectionListener(e -> {
            if(!e.getValueIsAdjusting()) {
                onSelection();
            }
        });
        lObjects.registerKeyboardAction(e -> {
            if(editable) {
                onRemove();
            }
        }, KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0), JComponent.WHEN_FOCUSED);
        final JPanel pTitle = new JPanel(new BorderLayout());
        pTitle.setBorder(BorderFactory.createEmptyBorder(3, 4, 0, 0));
        pTitle.add(new JLabel("<html><b>Objects deduced from this evidence</b></html>"), BorderLayout.CENTER);
        pTitle.add(Help.button(Help.Topic.DESCRIBING), BorderLayout.EAST);
        final JPanel pObjects = new JPanel(new BorderLayout(0, 4));
        pObjects.add(pTitle, BorderLayout.NORTH);
        pObjects.add(new JScrollPane(lObjects), BorderLayout.CENTER);
        pObjects.add(pControls, BorderLayout.SOUTH);
        btAdd.addActionListener(e -> onAdd());
        btUp.addActionListener(e -> onMove(true));
        btDown.addActionListener(e -> onMove(false));
        btRemove.addActionListener(e -> onRemove());

        //form
        final JScrollPane spForm = new JScrollPane(pForm);
        spForm.setBorder(BorderFactory.createTitledBorder("Selected object"));
        spForm.getVerticalScrollBar().setUnitIncrement(16);

        final JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, pObjects, spForm);
        split.setResizeWeight(0.4);
        split.setBorder(null);

        //what it states, click a box to select its object
        pPreview.setSelectionListener(this::setSelectedId);
        pPreview.setBorder(BorderFactory.createEtchedBorder());

        final JSplitPane outer = new JSplitPane(JSplitPane.VERTICAL_SPLIT, split, pPreview);
        outer.setResizeWeight(0.7);
        outer.setBorder(null);
        add(outer, BorderLayout.CENTER);

        showForm(null);
    }



    private String summary(final Draft draft) {
        return Describer.summary(schema, draft.toInstance(), id -> {
            final Draft target = draft(id);
            return target!=null ? target.toInstance() : null;
        });
    }

    private String describe(final Draft draft) {
        final StringJoiner incoming = new StringJoiner(", ");
        for(final Draft other : drafts) {
            for(final Map.Entry<String, Object> entry : other.values.entrySet()) {
                if(entry.getValue() instanceof Reference
                        && ((Reference)entry.getValue()).getTarget() == draft.id) {
                    incoming.add("#" + other.id + "." + entry.getKey());
                }
            }
        }
        final String summary = summary(draft);
        return incoming.length()==0 ? summary : summary + "   ← " + incoming;
    }

    private Draft draft(final int id) {
        for(final Draft draft : drafts) {
            if(draft.id == id) {
                return draft;
            }
        }
        return null;
    }

    /** @return the object type of the draft, null if the schema hasn't got it */
    private Type objectType(final Draft draft) {
        return schema.getObjectType(draft.typeName);
    }

    /** @return the object type's attributes, then the others of the draft */
    private Set<String> attributes(final Draft draft) {
        final Set<String> result = new LinkedHashSet<>();
        final Type objectType = objectType(draft);
        if(objectType != null) {
            for(final Attribute defined : objectType.getAttributes()) {
                result.add(defined.getName());
            }
        }
        result.addAll(draft.values.keySet());
        result.addAll(draft.added.keySet());
        return result;
    }

    /** @return the object type's attribute of that name, null if there is none */
    private Attribute typeAttribute(final Draft draft, final String attribute) {
        final Type objectType = objectType(draft);
        return objectType!=null ? objectType.getAttribute(attribute) : null;
    }

    /** @return whether the attribute refers to an object, else it's a text: as its value, else as declared */
    private boolean isReference(final Draft draft, final String attribute) {
        final Object value = draft.values.get(attribute);
        if(value != null) {
            return value instanceof Reference;
        }
        final Attribute defined = typeAttribute(draft, attribute);
        return draft.added.getOrDefault(attribute, defined!=null && defined.isReference());
    }

    /**
     * @return the type of the objects the attribute refers to: as its
     *         object type says, as chosen when it was added, else the type of
     *         the object it refers to; null if unknown
     */
    private String targetType(final Draft draft, final String attribute) {
        final Attribute defined = typeAttribute(draft, attribute);
        if(defined!=null && defined.isReference()) {
            return defined.getValueType();
        }
        final String chosen = draft.targets.get(attribute);
        if(chosen != null) {
            return chosen;
        }
        final Object value = draft.values.get(attribute);
        final Draft target = value instanceof Reference ? draft(((Reference)value).getTarget()) : null;
        return target!=null ? target.typeName : null;
    }

    /** @return the object types, then the other types of this evidence */
    private List<String> typeNames() {
        final Set<String> names = new LinkedHashSet<>();
        for(final Type objectType : schema.getObjectTypes()) {
            names.add(objectType.getName());
        }
        for(final Draft draft : drafts) {
            names.add(draft.typeName);
        }
        return new ArrayList<>(names);
    }

    /** @return the name of a type, null if cancelled */
    private String askTypeName(final String title, final String message) {
        return Question.askName(this, title, message, name -> Schema.isTypeName(name) ? null : Schema.NAME_RULE);
    }

    /**
     * Lets the user pick a type from a menu below the component: an object
     * type, one of this evidence or any other.
     *
     * @param title of the dialog asking for another type, e.g. "New object"
     */
    private void chooseType(final JComponent anchor, final String title, final Consumer<String> chosen) {
        final JPopupMenu menu = new JPopupMenu();
        final List<String> names = typeNames();
        for(int i=0; i<names.size(); ++i) {
            if(i>0 && i==schema.getObjectTypes().size()) {
                menu.addSeparator(); //types the schema hasn't got
            }
            final String name = names.get(i);
            final Type objectType = schema.getObjectType(name);
            final JMenuItem item = new JMenuItem(name);
            item.setToolTipText(objectType!=null ? objectType.describe()
                    : "Used in this evidence, the schema hasn't got it");
            item.addActionListener(e -> chosen.accept(name));
            menu.add(item);
        }
        if(!names.isEmpty()) {
            menu.addSeparator();
        }
        final JMenuItem other = new JMenuItem("Other type…");
        other.setToolTipText("An object of a type the schema hasn't got");
        other.addActionListener(e -> {
            final String name = askTypeName(title, "Type:");
            if(name != null) {
                chosen.accept(name);
            }
        });
        menu.add(other);
        menu.show(anchor, 0, anchor.getHeight());
    }

    private Snippet current() {
        final List<Instance> instances = new ArrayList<>();
        for(final Draft draft : drafts) {
            instances.add(draft.toInstance());
        }
        return new Snippet(instances);
    }

    /** Shows what the objects state now in the graph. */
    private void updatePreview() {
        pPreview.setSnippet(schema, current());
        pPreview.setSelectedInstance(getSelectedId());
    }

    private void updateButtons() {
        final boolean selected = lObjects.getSelectedIndex() >= 0;
        pControls.setVisible(editable);
        btUp.setEnabled(selected);
        btDown.setEnabled(selected);
        btRemove.setEnabled(selected);
    }



    private void commitForm() {
        editors.forEach(Runnable::run);
    }

    /** While typing. */
    private void commitLive() {
        commitForm();
        lObjects.repaint();
        updatePreview();
    }

    private void select(final Draft draft) {
        lObjects.setSelectedValue(draft, true);
    }

    private void onSelection() {
        updateButtons();
        if(adjusting) {
            return;
        }
        final Draft selected = lObjects.getSelectedValue();
        if(selected == shown) {
            return;
        }
        commitForm();
        showForm(selected);
        updatePreview();
    }

    private void createAndSelect(final String typeName,
                                 final Draft owner, final String attribute) {
        commitForm();
        final Draft draft = new Draft(-1, nextId++, typeName);
        drafts.add(draft);
        if(owner != null) {
            owner.put(attribute, new Reference(draft.id));
        }
        renumber();
        select(draft);
        updatePreview();
    }

    private void onAdd() {
        chooseType(btAdd, "New object", name -> createAndSelect(name, null, null));
    }

    /** Attributes the type hasn't got stay in the form when they're emptied, like added ones. */
    private void keepOthers(final Draft draft, final String typeName) {
        final Type type = schema.getObjectType(typeName);
        final Set<String> attributes = new LinkedHashSet<>(draft.values.keySet());
        attributes.addAll(draft.ink.keySet());
        for(final String attribute : attributes) {
            if(type==null || type.getAttribute(attribute)==null) {
                draft.added.putIfAbsent(attribute, isReference(draft, attribute));
            }
        }
    }

    /** The values stay, those not in the new object type as extra attributes. */
    private void onChangeType(final Draft draft, final JComponent anchor) {
        commitForm();
        chooseType(anchor, "Change type of #" + draft.id, name -> {
            if(!name.equals(draft.typeName)) {
                keepOthers(draft, name);
                draft.typeName = name;
                showForm(draft);
                lObjects.repaint();
                updatePreview();
            }
        });
    }

    private void onAddAttribute(final Draft draft) {
        commitForm();
        final JTextField tfName = new JTextField(18);
        final JComboBox<String> cbValue = new JComboBox<>();
        cbValue.addItem(Attribute.TEXT);
        typeNames().forEach(cbValue::addItem);
        cbValue.addItem(OTHER_TYPE);
        cbValue.setMaximumRowCount(16);
        cbValue.setToolTipText("Text, or a reference to another object of this evidence, of a type");
        cbValue.setRenderer(new TextRenderer<String>(item -> Attribute.TEXT.equals(item) ? item : "→ " + item));
        final JPanel panel = new JPanel(new GridBagLayout());
        final GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(2, 2, 2, 6);
        c.anchor = GridBagConstraints.LINE_START;
        panel.add(new JLabel("Name"), c);
        c.gridx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        panel.add(tfName, c);
        c.gridx = 0;
        c.gridy = 1;
        c.fill = GridBagConstraints.NONE;
        panel.add(new JLabel("Value"), c);
        c.gridx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        panel.add(cbValue, c);
        tfName.addHierarchyListener(e -> { //JOptionPane focuses its buttons
            if((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED)!=0 && tfName.isShowing()) {
                SwingUtilities.invokeLater(tfName::requestFocusInWindow);
            }
        });

        final String title = "Add attribute to #" + draft.id + " " + draft.typeName;
        String name, type;
        while(true) {
            if(JOptionPane.showConfirmDialog(this, panel, title, JOptionPane.OK_CANCEL_OPTION,
                    JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) {
                return;
            }
            name = tfName.getText().trim();
            type = (String)cbValue.getSelectedItem();
            final String problem = !Schema.isAttributeName(name) ? Schema.NAME_RULE
                    : attributes(draft).contains(name)
                      ? "#" + draft.id + " already has an attribute " + name + "."
                      : null;
            if(problem != null) {
                JOptionPane.showMessageDialog(this, problem, title, JOptionPane.WARNING_MESSAGE);
                continue;
            }
            if(OTHER_TYPE.equals(type)) {
                type = askTypeName(title, "Type of the objects " + name + " refers to:");
                if(type == null) {
                    continue;
                }
            }
            break;
        }
        final boolean reference = !Attribute.TEXT.equals(type);
        draft.added.put(name, reference);
        if(reference) {
            draft.targets.put(name, type);
        }
        focusAttribute = name;
        showForm(draft);
    }

    private void onRemoveAttribute(final Draft draft, final String attribute) {
        commitForm();
        draft.values.remove(attribute);
        draft.added.remove(attribute);
        draft.targets.remove(attribute);
        draft.ink.remove(attribute);
        if(draft==inkDraft && attribute.equals(inkAttribute)) {
            inkAttribute = null;
        }
        showForm(draft);
        lObjects.repaint();
        updatePreview();
    }

    private void onMove(final boolean up) {
        final int[] indices = lObjects.getSelectedIndices();
        if(indices.length == 0) {
            return;
        }
        commitForm();
        adjusting = true;
        try {
            if(up) {
                ListModifications.moveDown(drafts, indices);
            } else {
                ListModifications.moveUp(drafts, indices);
            }
            lObjects.setSelectedIndices(indices);
        } finally {
            adjusting = false;
        }
        renumber();
        updatePreview();
    }

    private void onRemove() {
        final int index = lObjects.getSelectedIndex();
        if(index < 0) {
            return;
        }
        final Draft removed = drafts.get(index);
        for(final Draft other : drafts) {
            other.values.entrySet().removeIf(entry ->
                    entry.getValue() instanceof Reference
                    && ((Reference)entry.getValue()).getTarget() == removed.id);
        }
        adjusting = true;
        try {
            drafts.remove(index);
            editors.clear();
            shown = null;
        } finally {
            adjusting = false;
        }
        renumber();
        if(drafts.isEmpty()) {
            showForm(null);
        } else {
            lObjects.setSelectedIndex(Math.min(index, drafts.size()-1));
        }
        updateButtons();
        updatePreview();
    }

    /**
     * Numbers the objects #1, #2, … in list order after the list changed,
     * references follow. Loaded objects keep their numbers until then.
     */
    private void renumber() {
        final List<Instance> renumbered = current().renumbered().getInstances();
        boolean changed = false;
        for(int i=0; i<drafts.size(); ++i) {
            final Draft draft = drafts.get(i);
            changed |= draft.id != renumbered.get(i).getId();
            draft.id = renumbered.get(i).getId();
            draft.values.clear();
            renumbered.get(i).getValues().forEach(draft::put);
        }
        nextId = drafts.size() + 1;
        if(changed) {
            if(shown != null) {
                showForm(shown); //title and reference choices show the numbers
            }
            lObjects.repaint();
        }
    }



    private void showForm(final Draft draft) {
        if(draft != inkDraft) { //the ink of another object's field
            inkDraft = null;
            inkAttribute = null;
        }
        shown = draft;
        editors.clear();
        inkButtons.clear();
        fields.clear();
        pForm.removeAll();

        final GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 0;
        c.insets = new Insets(3, 6, 3, 6);
        c.anchor = GridBagConstraints.LINE_START;
        if(draft != null) {
            final Type objectType = objectType(draft);
            final JLabel lTitle = new JLabel("#" + draft.id + " " + draft.typeName);
            lTitle.setFont(lTitle.getFont().deriveFont(Font.BOLD, lTitle.getFont().getSize2D() + 2));
            lTitle.setToolTipText(objectType!=null ? objectType.describe()
                    : "The schema hasn't got " + draft.typeName);
            final JPanel pTitle = new JPanel(new BorderLayout(6, 0));
            pTitle.add(lTitle, BorderLayout.CENTER);
            if(editable) {
                final JButton btType = Buttons.small("✎", "Change the type of this object");
                btType.addActionListener(e -> onChangeType(draft, btType));
                pTitle.add(btType, BorderLayout.EAST);
            }
            c.gridwidth = FORM_COLUMNS;
            pForm.add(pTitle, c);
            c.gridwidth = 1;

            JComponent focus = null;
            boolean inType = false, separated = false;
            for(final String attribute : attributes(draft)) {
                if(!editable && draft.values.get(attribute)==null) {
                    continue; //a summary: what the evidence states
                }
                final Attribute defined = typeAttribute(draft, attribute);
                inType |= defined != null;
                if(defined==null && inType && !separated) { //the others below a line
                    separated = true;
                    ++c.gridy;
                    c.gridx = 0;
                    c.gridwidth = FORM_COLUMNS;
                    c.fill = GridBagConstraints.HORIZONTAL;
                    pForm.add(new JSeparator(), c);
                    c.gridwidth = 1;
                }
                final boolean reference = isReference(draft, attribute);
                ++c.gridy;
                c.gridx = 0;
                c.weightx = 0;
                c.fill = GridBagConstraints.NONE;
                final String target = reference ? targetType(draft, attribute) : null;
                final JLabel label = new JLabel(attribute);
                label.setToolTipText(defined!=null ? defined.describe() + ", from the type"
                        : (target!=null ? "→ " + target : reference ? "Object" : "Text") + ", not in the type");
                pForm.add(label, c);
                c.gridx = 1;
                c.weightx = 1;
                c.fill = GridBagConstraints.HORIZONTAL;
                final JComponent editor = reference ? createReferenceEditor(draft, attribute, target)
                        : createTextEditor(draft, attribute);
                pForm.add(editor, c);
                fields.put(attribute, editor instanceof JPanel ? (JComponent)editor.getComponent(0) : editor);
                if(attribute.equals(focusAttribute)) {
                    focus = fields.get(attribute);
                }
                if(editable && !reference) {
                    final InkButton btInk = new InkButton(attribute, true, () -> onEditInk(draft, attribute));
                    inkButtons.put(attribute, btInk);
                    c.gridx = 2;
                    c.weightx = 0;
                    c.fill = GridBagConstraints.NONE;
                    pForm.add(btInk, c);
                }
                if(defined==null && editable) {
                    c.gridx = 3;
                    c.weightx = 0;
                    c.fill = GridBagConstraints.NONE;
                    final JButton btRemoveAttribute = Buttons.small("－", "Remove the attribute " + attribute);
                    btRemoveAttribute.addActionListener(e -> onRemoveAttribute(draft, attribute));
                    pForm.add(btRemoveAttribute, c);
                }
            }
            focusAttribute = null;

            ++c.gridy;
            c.gridx = 0;
            c.gridwidth = FORM_COLUMNS;
            c.weightx = 0;
            c.fill = GridBagConstraints.NONE;
            if(editable) {
                final JButton btAttribute = Buttons.small("＋ Attribute…",
                        "Add an attribute the type hasn't got");
                btAttribute.addActionListener(e -> onAddAttribute(draft));
                pForm.add(btAttribute, c);
                ++c.gridy;
            }
            if(editable || draft.note!=null) {
                c.gridwidth = 1;
                pForm.add(new JLabel("Note"), c);
                c.gridx = 1;
                c.gridwidth = FORM_COLUMNS - 1;
                c.weightx = 1;
                c.fill = GridBagConstraints.HORIZONTAL;
                pForm.add(noteArea(draft), c);
                ++c.gridy;
            }
            c.weighty = 1;
            pForm.add(Box.createGlue(), c);
            if(focus != null) {
                SwingUtilities.invokeLater(focus::requestFocusInWindow);
            }
        }
        pForm.revalidate();
        pForm.repaint();
        inkChanged();
    }

    private NoteArea noteArea(final Draft draft) {
        final NoteArea area = new NoteArea(3, 12);
        area.set(draft.note);
        area.setEditable(editable);
        area.addDocumentListener(liveListener());
        editors.add(() -> draft.note = area.get());
        return area;
    }

    private DocumentListener liveListener() {
        return new DocumentListener() {
            @Override
            public void insertUpdate(final DocumentEvent e) {
                SwingUtilities.invokeLater(SnippetPanel.this::commitLive);
            }
            @Override
            public void removeUpdate(final DocumentEvent e) {
                SwingUtilities.invokeLater(SnippetPanel.this::commitLive);
            }
            @Override
            public void changedUpdate(final DocumentEvent e) { }
        };
    }

    private JComponent createTextEditor(final Draft draft, final String name) {
        final NullableTextField tf = new NullableTextField((String)draft.values.get(name), 12); //as wide as there is space
        tf.setEditable(editable);
        tf.addFocusListener(inkFocus(draft, name));
        tf.getDocument().addDocumentListener(liveListener());
        tf.addKeyListener(new KeyAdapter() { //null toggles aren't edits
            @Override
            public void keyReleased(final KeyEvent e) {
                commitLive();
            }
        });
        editors.add(() -> draft.put(name, tf.get()));
        return tf;
    }

    /**
     * The other objects of the type can be chosen, and the one referred to.
     *
     * @param targetType type of the objects, null if unknown: any then
     */
    private JComponent createReferenceEditor(final Draft draft, final String name,
                                             final String targetType) {
        if(!editable) { //the object referred to, to go to it
            final Object value = draft.values.get(name);
            final Draft target = value instanceof Reference ? draft(((Reference)value).getTarget()) : null;
            final JTextField tf = new JTextField(target!=null
                    ? summary(target) : String.valueOf(value));
            tf.setEditable(false);
            tf.addFocusListener(inkFocus(draft, name));
            final JButton btGo = Buttons.small("→", "Go to the referenced object");
            btGo.setEnabled(target != null);
            btGo.addActionListener(e -> select(target));
            final JPanel panel = new JPanel(new BorderLayout(4, 0));
            panel.add(tf, BorderLayout.CENTER);
            panel.add(btGo, BorderLayout.EAST);
            return panel;
        }
        if(targetType != null) { //stays when the reference is cleared
            draft.targets.putIfAbsent(name, targetType);
        }
        final DefaultComboBoxModel<Object> model = new DefaultComboBoxModel<>();
        model.addElement(NONE);
        Object selected = NONE;
        final Object value = draft.values.get(name);
        for(final Draft other : drafts) {
            final boolean referred = value instanceof Reference
                    && ((Reference)value).getTarget() == other.id;
            if(other!=draft && (targetType==null || other.typeName.equals(targetType)) || referred) {
                model.addElement(other);
            }
            if(referred) {
                selected = other;
            }
        }
        model.setSelectedItem(selected);

        final JComboBox<Object> combo = new JComboBox<>(model);
        combo.addFocusListener(inkFocus(draft, name));
        combo.setRenderer(new TextRenderer<>(item -> item instanceof Draft ? summary((Draft)item) : String.valueOf(item)));
        final JButton btNew = Buttons.small("＋", "New " + (targetType!=null ? targetType : "object")
                + " as " + name);
        btNew.addActionListener(e -> {
            if(targetType != null) {
                createAndSelect(targetType, draft, name);
            } else {
                chooseType(btNew, "New object", typeName -> createAndSelect(typeName, draft, name));
            }
        });
        final JButton btGo = Buttons.small("→", "Go to the referenced object");
        btGo.setEnabled(selected != NONE);
        btGo.addActionListener(e -> {
            if(combo.getSelectedItem() instanceof Draft) {
                select((Draft)combo.getSelectedItem());
            }
        });
        combo.addActionListener(e -> {
            final Object item = combo.getSelectedItem();
            draft.put(name, item instanceof Draft ? new Reference(((Draft)item).id) : null);
            if(targetType==null && item instanceof Draft) {
                draft.targets.put(name, ((Draft)item).typeName);
            }
            btGo.setEnabled(item instanceof Draft);
            lObjects.repaint();
            updatePreview();
        });

        final JPanel pButtons = new JPanel(new GridLayout(1, 0, 2, 0));
        pButtons.add(btNew);
        pButtons.add(btGo);
        final JPanel panel = new JPanel(new BorderLayout(4, 0));
        panel.add(combo, BorderLayout.CENTER);
        panel.add(pButtons, BorderLayout.EAST);
        return panel;
    }



    @Override
    public void setEditable(final boolean editable) {
        commitLive();
        this.editable = editable;
        updateButtons();
        showForm(shown);
    }

    @Override
    public boolean isDirty() {
        try {
            return !get().equals(initial);
        } catch(final InvalidInputException ex) {
            return true;
        }
    }

    @Override
    public Snippet get() throws InvalidInputException {
        commitForm();
        for(final Draft draft : drafts) {
            for(final String attribute : draft.ink.keySet()) {
                if(!draft.values.containsKey(attribute)) {
                    throw new InvalidInputException("The ink of " + attribute + " of #" + draft.id + " "
                            + draft.typeName + " is marked, but it has no value:"
                            + " enter it, or erase its ink with ✒.", lObjects, null);
                }
            }
        }
        return current();
    }

    @Override
    public void set(final Snippet snippet) {
        initial = snippet!=null ? snippet : Snippet.EMPTY;
        adjusting = true;
        try {
            drafts.clear();
            editors.clear();
            shown = null;
            nextId = 1;
            for(final Instance instance : initial.getInstances()) {
                final Draft draft = new Draft(instance.getId(), instance.getId(),
                        instance.getType());
                draft.values.putAll(instance.getValues());
                draft.ink.putAll(instance.getInk());
                draft.note = instance.getNote();
                keepOthers(draft, draft.typeName);
                drafts.add(draft);
                nextId = Math.max(nextId, instance.getId() + 1);
            }
        } finally {
            adjusting = false;
        }
        if(drafts.isEmpty()) {
            showForm(null);
        } else {
            lObjects.setSelectedIndex(0);
        }
        updateButtons();
        updatePreview();
    }

    private FocusListener inkFocus(final Draft draft, final String attribute) {
        return new FocusAdapter() {
            @Override
            public void focusGained(final FocusEvent e) {
                if(draft == shown) {
                    selectInk(draft, attribute);
                }
            }
        };
    }

    /** The field got the focus: its ink is selected. */
    private void selectInk(final Draft draft, final String attribute) {
        if(draft==inkDraft && attribute.equals(inkAttribute)) {
            return;
        }
        inkDraft = draft;
        inkAttribute = attribute;
        inkSelectionListener.run();
        inkChanged();
    }

    /** Ink elsewhere is selected instead. The listener isn't told. */
    void deselectInk() {
        inkDraft = null;
        inkAttribute = null;
    }

    /** ✒: edits the value's ink. */
    private void onEditInk(final Draft draft, final String attribute) {
        if(inkEditing == null) {
            return;
        }
        selectInk(draft, attribute);
        inkEditing.edit(attribute + " of #" + draft.id + " " + draft.typeName, draft.ink.get(attribute),
                (window, ink) -> true, text -> {
            ((NullableTextField)fields.get(attribute)).set(text);
            commitLive();
        }, ink -> {
            if(ink != null) {
                draft.ink.put(attribute, ink);
            } else {
                draft.ink.remove(attribute);
            }
            inkChanged();
        });
        //back in this window, the value's field has the focus and its ink stays selected
        if(draft == shown) {
            focus(attribute);
        }
    }

    private void inkChanged() {
        inkButtons.forEach((attribute, button) ->
                button.showMarked(inkEditing != null, shown!=null && shown.ink.containsKey(attribute)));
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

    /** @return all ink marked, also of values being retyped */
    List<Ink> getAllInk() {
        final List<Ink> all = new ArrayList<>();
        for(final Draft draft : drafts) {
            all.addAll(draft.ink.values());
        }
        return all;
    }

    /** @param editing edits ink on the image, null if there is no image */
    void setInkEditing(final InkEditing editing) {
        inkEditing = editing;
        inkChanged();
    }

    /** @return the ink of the focused value or the one edited last, null if none */
    Ink getSelectedInk() {
        return inkDraft!=null && inkAttribute!=null ? inkDraft.ink.get(inkAttribute) : null;
    }

    /** @return the objects and their attributes whose ink is at the pixel of the image */
    private List<Map.Entry<Draft, String>> getInkAt(final int x, final int y) {
        final List<Map.Entry<Draft, String>> there = new ArrayList<>();
        for(final Draft draft : drafts) {
            draft.ink.forEach((attribute, ink) -> {
                if(ink.contains(x, y)) {
                    there.add(new AbstractMap.SimpleEntry<>(draft, attribute));
                }
            });
        }
        return there;
    }

    /**
     * Goes to the value whose ink is at the pixel of the image, to the next
     * one if several share it and one of them is selected.
     *
     * @param again whether the first one follows the last one
     * @return whether there is ink, of a next one
     */
    boolean selectInkAt(final int x, final int y, final boolean again) {
        final List<Map.Entry<Draft, String>> there = getInkAt(x, y);
        final int next = there.indexOf(new AbstractMap.SimpleEntry<>(inkDraft, inkAttribute)) + 1;
        if(there.isEmpty() || next==there.size() && !again) {
            return false;
        }
        final Draft draft = there.get(next % there.size()).getKey();
        final String attribute = there.get(next % there.size()).getValue();
        if(draft != shown) {
            select(draft);
        }
        if(draft == shown) { //else the form before is invalid
            selectInk(draft, attribute);
            focus(attribute);
        }
        return true;
    }

    /**
     * The value of the field used last takes the ink at the pixel of the
     * image, marked for another one: a word may state several, e.g. the
     * surname of a child and its father. An unknown value becomes the same too.
     * Both have their own ink from then on.
     *
     * @param page the evidence itself, whose ink can be taken too
     */
    void takeInkAt(final int x, final int y, final Page page) {
        final Draft draft = inkDraft;
        final String attribute = inkAttribute;
        if(inkEditing==null || draft==null || draft!=shown || !inkButtons.containsKey(attribute)) {
            return; //nothing that could have ink
        }
        commitForm();
        final List<Map.Entry<Draft, String>> there = getInkAt(x, y);
        there.remove(new AbstractMap.SimpleEntry<>(draft, attribute));
        if(!there.isEmpty()) {
            final Draft other = there.get(0).getKey();
            final String taken = there.get(0).getValue();
            takeInk(draft, attribute, other.values.get(taken), other.ink.get(taken));
            return;
        }
        for(final Map.Entry<String, Ink> entry : page.getInk().entrySet()) {
            if(entry.getValue().contains(x, y)) {
                takeInk(draft, attribute, page.getValues().get(entry.getKey()), entry.getValue());
                return;
            }
        }
    }

    /** @param value the one the ink was marked for, null if it isn't known yet */
    private void takeInk(final Draft draft, final String attribute, final Object value, final Ink ink) {
        final Ink before = draft.ink.get(attribute);
        if(before!=null && !before.equals(ink) && !Question.confirm(this, "Replace ink",
                "Ink is marked already for " + attribute + " of #" + draft.id + " " + draft.typeName
                + ".\nReplace it by the ink clicked?", "Replace")) {
            return;
        }
        draft.ink.put(attribute, ink);
        if(draft.values.get(attribute)==null && value instanceof String) {
            ((NullableTextField)fields.get(attribute)).set((String)value);
            commitLive();
        }
        inkChanged();
        focus(attribute);
    }

    /** @param attribute of the object shown */
    private void focus(final String attribute) {
        final JComponent field = fields.get(attribute);
        if(field != null) {
            field.requestFocusInWindow();
        }
    }

    /**
     * @return id in the set snippet to id now, for the objects not removed
     */
    Map<Integer, Integer> getIdMapping() {
        final Map<Integer, Integer> mapping = new LinkedHashMap<>();
        for(final Draft draft : drafts) {
            if(draft.originalId >= 0) {
                mapping.put(draft.originalId, draft.id);
            }
        }
        return mapping;
    }

    /** @return the id of the selected object, -1 if none is */
    int getSelectedId() {
        final Draft draft = lObjects.getSelectedValue();
        return draft!=null ? draft.id : -1;
    }

    void setSelectedId(final int id) {
        final Draft draft = draft(id);
        if(draft != null) {
            select(draft);
        }
    }
}
