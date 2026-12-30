package ahnung.evidence;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
import static ahnung.evidence.Describer.count;
import static ahnung.evidence.Describer.escape;
import static ahnung.evidence.Describer.noteHtml;
import static ahnung.evidence.Describer.plain;



/**
 * Evidence with a preview, its title if it has one, its type with its other
 * attributes and what was deduced from it, one line each, cut with "…" in a
 * narrow list. Evidence contributing to the
 * entities selected in the graph is marked: on yellow, or in a yellow frame if
 * it's selected in the list too. A document has the preview of its first page
 * and what was deduced from all of them; if the list has {@link EvidenceRows},
 * a sign to expand it, and its pages are indented. While evidence is dragged a
 * line shows where it gets, or a frame the document it gets into.
 */
public class EvidenceCellRenderer extends JPanel implements ListCellRenderer<Object> {

    private static final Color HIGHLIGHT = new Color(255, 236, 179);
    static final Icon NOTE = new NoteIcon(11);
    private static final Border EMPTY = BorderFactory.createEmptyBorder(4, 4, 4, 4);
    private static final Border FRAME = BorderFactory.createMatteBorder(4, 4, 4, 4, HIGHLIGHT);

    /** Evidence with every line, to measure the cells' height. */
    public static final Evidence PROTOTYPE = new Page("prototype", Image.NONE,
            "Type", Collections.singletonMap(Evidence.FILE_NAME, "prototype.jpg"),
            new Snippet(Collections.singletonList(new Instance(1, "Type"))));

    private static final int SIGN = 12, GAP = 4, INDENT = 24, LINE = 3;

    /** of all lists */
    private static final ThumbnailCache THUMBNAILS = new ThumbnailCache();
    private Set<String> highlighted = Collections.emptySet();
    /** where evidence dragged gets, null if none is */
    private DropPlace dropPlace = null;
    /** how the cell is marked for it, null if it isn't */
    private DropPlace.Mark mark = null;
    /** where the line of the mark starts */
    private int markStart = 0;

    private final JLabel lSign = new JLabel();
    private final JLabel lImage = new JLabel();
    private final JLabel lTitle = new JLabel();
    private final JLabel lType = new JLabel();
    private final JLabel lObjects = new JLabel();
    private Font plain, italic;



    public EvidenceCellRenderer() {
        super(new BorderLayout(8, 0));
        setBorder(EMPTY);
        for(final JLabel line : new JLabel[]{lTitle, lType, lObjects}) {
            line.setHorizontalTextPosition(JLabel.LEADING); //the sign of a note after it
        }
        updateFonts();
        final JPanel pText = new JPanel();
        pText.setOpaque(false);
        pText.setLayout(new BoxLayout(pText, BoxLayout.Y_AXIS));
        pText.add(Box.createVerticalGlue());
        pText.add(lTitle);
        pText.add(lType);
        pText.add(lObjects);
        pText.add(Box.createVerticalGlue());
        final JPanel pImage = new JPanel(new BorderLayout(GAP, 0));
        pImage.setOpaque(false);
        pImage.add(lSign, BorderLayout.WEST);
        pImage.add(lImage, BorderLayout.CENTER);
        add(pImage, BorderLayout.WEST);
        add(pText, BorderLayout.CENTER);
    }



    /** A triangle to the right, or down if the pages are shown; as wide as there is none. */
    private static final class Sign implements Icon {
        private final int width;
        /** null for no triangle */
        private final Boolean expanded;

        Sign(final int width, final Boolean expanded) {
            this.width = width;
            this.expanded = expanded;
        }

        @Override
        public void paintIcon(final Component c, final Graphics g, final int x, final int y) {
            if(expanded == null) {
                return;
            }
            final Graphics2D g2 = (Graphics2D)g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(c.getForeground());
                g2.translate(x + width/2.0, y + SIGN/2.0);
                g2.rotate(expanded ? Math.PI/2 : 0);
                g2.fill(new Polygon(new int[]{-3, 4, -3}, new int[]{-5, 0, 5}, 3));
            } finally {
                g2.dispose();
            }
        }

        @Override
        public int getIconWidth() {
            return width;
        }

        @Override
        public int getIconHeight() {
            return SIGN;
        }
    }

    private static final Icon COLLAPSED = new Sign(SIGN, false), EXPANDED = new Sign(SIGN, true),
            NO_SIGN = new Sign(SIGN, null), INDENTED = new Sign(SIGN + INDENT, null);

    /**
     * @param x in the cell of a document
     * @return whether the sign to expand it is there
     */
    public static boolean isOnSign(final int x) {
        return x < 4 + SIGN + GAP;
    }

    /**
     * @param x in the cell of a page
     * @return whether it's left of where pages of documents are
     */
    public static boolean isOutdented(final int x) {
        return x < 4 + SIGN + INDENT + GAP;
    }



    private void updateFonts() {
        plain = UIManager.getFont("Label.font");
        italic = plain.deriveFont(Font.ITALIC);
        lTitle.setFont(plain.deriveFont(Font.BOLD));
    }

    /** The look and feel changed: its fonts are used. */
    @Override
    public void updateUI() {
        super.updateUI();
        if(lTitle != null) { //else called by the constructor of JPanel
            updateFonts();
        }
    }

    /**
     * @param evidenceIds ids of the evidence to mark
     */
    public void setHighlighted(final Set<String> evidenceIds) {
        highlighted = new HashSet<>(evidenceIds);
    }

    /** @param place where evidence dragged gets, null if none is dragged */
    void setDropPlace(final DropPlace place) {
        dropPlace = place;
    }

    DropPlace getDropPlace() {
        return dropPlace;
    }

    @Override
    protected void paintChildren(final Graphics g) {
        super.paintChildren(g);
        if(mark == null) {
            return;
        }
        g.setColor(getForeground());
        if(mark == DropPlace.Mark.AROUND) {
            g.drawRect(0, 0, getWidth() - 1, getHeight() - 1);
            g.drawRect(1, 1, getWidth() - 3, getHeight() - 3);
        } else {
            g.fillRect(markStart, mark==DropPlace.Mark.ABOVE ? 0 : getHeight() - LINE, getWidth() - markStart, LINE);
        }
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
        mark = dropPlace!=null && dropPlace.getRow()==index ? dropPlace.getMark() : null;
        setForeground(list.getForeground()); //of the mark, seen on the selection too
        if(!(value instanceof Evidence)) {
            return this;
        }
        final Evidence evidence = (Evidence)value;
        final EvidenceRows rows = list.getModel() instanceof EvidenceRows
                && index>=0 && index<list.getModel().getSize() ? (EvidenceRows)list.getModel() : null;
        final Document document = rows!=null ? rows.getDocument(index) : null;
        lSign.setVisible(rows!=null && rows.hasDocuments());
        lSign.setIcon(document!=null ? INDENTED : !(evidence instanceof Document) ? NO_SIGN
                : rows!=null && rows.isExpanded(index) ? EXPANDED : COLLAPSED);
        lSign.setForeground(foreground);
        markStart = rows!=null && mark!=null && dropPlace.getDocumentId()!=null ? 4 + SIGN + INDENT + GAP : 0;

        final String title = evidence.getTitle();
        lTitle.setVisible(title != null);
        lTitle.setText(plain(title));
        lTitle.setForeground(foreground);

        final String type = evidence.getType();
        final String values = Describer.values(evidence);
        final StringBuilder toolTip = new StringBuilder();
        if(title != null) {
            toolTip.append("<br><b>").append(escape(title)).append("</b>");
        }
        if(document != null) {
            toolTip.append("<br>Page ").append(document.getPages().indexOf(evidence) + 1).append(" of ")
                   .append(document.getPages().size()).append(" in ").append(escape(document.toString()));
        }
        lType.setVisible(type!=null || !values.isEmpty());
        if(type!=null || !values.isEmpty()) {
            lType.setText(plain(type==null ? values : type + (values.isEmpty() ? "" : ": " + values)));
            lType.setForeground(foreground);
            toolTip.append("<br>").append(type!=null ? escape(type) : "No type");
            for(final Map.Entry<String, String> entry : evidence.getValues().entrySet()) {
                if(!entry.getKey().equals(evidence.getTitleAttribute())) {
                    toolTip.append("<br>&nbsp;&nbsp;").append(escape(entry.getKey())).append(": ")
                           .append(escape(entry.getValue()));
                }
            }
        }

        if(evidence.getNote() != null) {
            toolTip.append("<br><i>").append(noteHtml(evidence.getNote())).append("</i>");
        }

        final List<Page> pages = evidence.getPages();
        int objects = 0;
        final Set<String> types = new LinkedHashSet<>();
        for(final Page page : pages) {
            for(final Instance instance : page.getSnippet().getInstances()) {
                types.add(instance.getType());
                ++objects;
            }
        }
        final int found = rows!=null && evidence instanceof Document ? rows.getFoundCount(index) : -1;
        lObjects.setText((evidence instanceof Page ? "" : count(pages.size(), "page", "pages")
                          + (found>=0 ? " (" + found + " found), " : ", "))
                + (objects==0 ? "nothing deduced yet"
                : count(objects, "object", "objects") + ": " + String.join(", ", types)));
        lObjects.setFont(objects==0 ? italic : plain);
        lObjects.setForeground(foreground);
        final JLabel first = lTitle.isVisible() ? lTitle : lType.isVisible() ? lType : lObjects;
        for(final JLabel line : new JLabel[]{lTitle, lType, lObjects}) {
            line.setIcon(line==first && evidence.getNote()!=null ? NOTE : null);
        }

        lImage.setIcon(THUMBNAILS.get(pages.isEmpty() ? Image.NONE : pages.get(0).getImage(), list::repaint));
        setToolTipText(toolTip.length()==0 ? null
                : "<html>" + toolTip.substring("<br>".length()) + "</html>"); //each line begins with one
        return this;
    }
}
