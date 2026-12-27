package ahnung.evidence;

import ahnung.schema.Attribute;
import ahnung.schema.Schema;
import ahnung.schema.SchemaMigration;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.StringJoiner;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.ListCellRenderer;
import javax.swing.UIManager;
import javax.swing.border.Border;
import static ahnung.evidence.Describer.escape;
import static ahnung.evidence.Describer.noteHtml;



/**
 * Evidence with a preview, its name, its type and what was deduced from it,
 * one line each, cut with "…" in a narrow list. Evidence contributing to the
 * entities selected in the graph is marked: on yellow, or in a yellow frame if
 * it's selected in the list too.
 */
public class EvidenceCellRenderer extends JPanel implements ListCellRenderer<Object> {

    private static final Color HIGHLIGHT = new Color(255, 236, 179);
    private static final Color MISSING = new Color(176, 0, 0);
    private static final Icon NOTE = new NoteIcon(11);
    private static final Border EMPTY = BorderFactory.createEmptyBorder(4, 4, 4, 4);
    private static final Border FRAME = BorderFactory.createMatteBorder(4, 4, 4, 4, HIGHLIGHT);

    /** Evidence with every line, to measure the cells' height. */
    public static final Evidence PROTOTYPE = new Evidence("prototype", "prototype.jpg", Image.NONE,
            "Type", Collections.singletonMap("attribute", "value"),
            new Snippet(Collections.singletonList(new Instance(1, "Type"))));

    private final ThumbnailCache thumbnails = new ThumbnailCache();
    private Set<String> highlighted = Collections.emptySet();
    private Schema schema = null;

    private final JLabel lImage = new JLabel();
    private final JLabel lName = new JLabel();
    private final JLabel lType = new JLabel();
    private final JLabel lObjects = new JLabel();
    private Font plain, italic;



    public EvidenceCellRenderer() {
        super(new BorderLayout(8, 0));
        setBorder(EMPTY);
        lName.setHorizontalTextPosition(JLabel.LEADING);
        updateFonts();
        final JPanel pText = new JPanel();
        pText.setOpaque(false);
        pText.setLayout(new BoxLayout(pText, BoxLayout.Y_AXIS));
        pText.add(Box.createVerticalGlue());
        pText.add(lName);
        pText.add(lType);
        pText.add(lObjects);
        pText.add(Box.createVerticalGlue());
        add(lImage, BorderLayout.WEST);
        add(pText, BorderLayout.CENTER);
    }



    private void updateFonts() {
        plain = UIManager.getFont("Label.font");
        italic = plain.deriveFont(Font.ITALIC);
        lName.setFont(plain.deriveFont(Font.BOLD));
    }

    /** The look and feel changed: its fonts are used. */
    @Override
    public void updateUI() {
        super.updateUI();
        if(lName != null) { //else called by the constructor of JPanel
            updateFonts();
        }
    }

    /**
     * @param evidenceIds ids of the evidence to mark
     */
    public void setHighlighted(final Set<String> evidenceIds) {
        highlighted = new HashSet<>(evidenceIds);
    }

    /** @param schema says which attributes are required, nullable */
    public void setSchema(final Schema schema) {
        this.schema = schema;
    }

    @Override
    public Component getListCellRendererComponent(final JList<?> list,
            final Object value, final int index,
            final boolean isSelected, final boolean cellHasFocus) {
        final Color foreground = isSelected ? list.getSelectionForeground() : list.getForeground();
        final boolean marked = value instanceof Evidence && highlighted.contains(((Evidence)value).getId());
        setBackground(isSelected ? list.getSelectionBackground() : HIGHLIGHT);
        setOpaque(isSelected || marked); //else the list's background
        setBorder(isSelected && marked ? FRAME : EMPTY);
        if(!(value instanceof Evidence)) {
            return this;
        }
        final Evidence evidence = (Evidence)value;

        lName.setText(evidence.toString());
        lName.setForeground(foreground);
        lName.setIcon(evidence.getNote()==null ? null : NOTE);

        final String type = evidence.getType();
        final String values = Describer.values(evidence);
        final StringBuilder toolTip = new StringBuilder("<html><b>")
                .append(escape(Objects.toString(evidence.getName(), "<unnamed>"))).append("</b>");
        lType.setVisible(type!=null || !values.isEmpty());
        if(type!=null || !values.isEmpty()) {
            final List<Attribute> missing = schema!=null
                    ? SchemaMigration.missing(schema, evidence) : Collections.<Attribute>emptyList();
            if(missing.isEmpty()) {
                lType.setText(type==null ? values : type + (values.isEmpty() ? "" : ": " + values));
                lType.setForeground(foreground);
            } else { //first: the line is cut in a narrow list
                final StringJoiner names = new StringJoiner(", ");
                missing.forEach(attribute -> names.add(attribute.getName()));
                lType.setText("⚠ " + type + " without " + names);
                lType.setForeground(isSelected ? foreground : MISSING);
            }
            toolTip.append("<br>").append(type!=null ? escape(type) : "No type");
            for(final Map.Entry<String, Object> entry : evidence.getValues().entrySet()) {
                toolTip.append("<br>&nbsp;&nbsp;").append(escape(entry.getKey())).append(": ")
                       .append(escape(Describer.formatValue(entry.getValue())));
            }
        }

        if(evidence.getNote() != null) {
            toolTip.append("<br><i>").append(noteHtml(evidence.getNote())).append("</i>");
        }

        final Snippet snippet = evidence.getSnippet();
        final Set<String> types = new LinkedHashSet<>();
        for(final Instance instance : snippet.getInstances()) {
            types.add(instance.getType());
        }
        lObjects.setText(snippet.isEmpty() ? "nothing deduced yet"
                : snippet.size() + (snippet.size()==1 ? " object: " : " objects: ") + String.join(", ", types));
        lObjects.setFont(snippet.isEmpty() ? italic : plain);
        lObjects.setForeground(foreground);

        lImage.setIcon(thumbnails.get(evidence.getImage(), list::repaint));
        setToolTipText(toolTip.append("</html>").toString());
        return this;
    }
}
