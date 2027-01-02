package ahnung.matricula;

import ahnung.evidence.Describer;
import ahnung.evidence.Document;
import ahnung.evidence.Page;
import java.awt.Component;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.ButtonGroup;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;



/**
 * Asks what a scan is added to: a new document of its book, one that is there
 * already, or none. It lists the attributes the document has then: a new one
 * those of the book, one that is there keeps its own and gets those it hasn't
 * got. Those that are new can be edited.
 */
public final class BookPanel extends JPanel {

    private final MatriculaBook book;
    private final Map<JRadioButton, Document> documents = new LinkedHashMap<>();
    private final JRadioButton rbNew = new JRadioButton("Create a document"),
                               rbNone = new JRadioButton("Add the scan on its own");
    private final Map<String, JTextField> fields = new LinkedHashMap<>();
    private final Map<String, JLabel> remarks = new LinkedHashMap<>();
    /** what new attributes get, also while others are shown */
    private final Map<String, String> entered = new LinkedHashMap<>();
    private JRadioButton shown = null;



    /**
     * @param documents those of the book, may be empty if it's known
     * @param preferred chosen first if it's one of them, nullable
     */
    BookPanel(final MatriculaBook book, final List<Document> documents, final Document preferred) {
        super(new GridBagLayout());
        this.book = book;
        final GridBagConstraints c = new GridBagConstraints();
        c.gridy = 0;
        c.gridwidth = 3;
        c.anchor = GridBagConstraints.LINE_START;
        c.insets = new Insets(0, 0, 6, 0);
        add(new JLabel(documents.isEmpty() ? "There is no document of this book yet."
                : documents.size()==1 ? "There is already a document of this book."
                : "There are several documents of this book."), c);

        final ButtonGroup group = new ButtonGroup();
        c.insets = new Insets(0, 0, 0, 0);
        for(final Document document : documents) {
            final String pages = Describer.count(document.getPages().size(), "page", "pages");
            final JRadioButton button = new JRadioButton(document.getLabel()==null ? "Add to the document of " + pages
                    : "Add to “" + shortened(document.getLabel()) + "”, " + pages);
            this.documents.put(button, document);
            addChoice(button, group, c);
        }
        if(!book.isUnknown()) {
            addChoice(rbNew, group, c);
        }
        addChoice(rbNone, group, c);

        if(!book.isUnknown()) {
            c.gridwidth = 1;
            for(final String attribute : MatriculaBook.ATTRIBUTES) {
                final JTextField field = new JTextField(30);
                fields.put(attribute, field);
                remarks.put(attribute, new JLabel(" "));
                entered.put(attribute, book.get(attribute));
                ++c.gridy;
                c.insets = new Insets(fields.size()==1 ? 10 : 2, 0, 2, 6);
                add(new JLabel(attribute), c);
                add(field, c);
                add(remarks.get(attribute), c);
            }
        }

        JRadioButton first = documents.isEmpty() ? rbNew : this.documents.keySet().iterator().next();
        for(final Map.Entry<JRadioButton, Document> choice : this.documents.entrySet()) {
            first = choice.getValue()==preferred ? choice.getKey() : first;
        }
        first.setSelected(true);
    }

    private void addChoice(final JRadioButton button, final ButtonGroup group, final GridBagConstraints c) {
        button.addItemListener(e -> {
            if(button.isSelected()) {
                show(button);
            }
        });
        group.add(button);
        ++c.gridy;
        add(button, c);
    }

    private static String shortened(final String name) {
        return name.length()>50 ? name.substring(0, 49) + "…" : name;
    }

    /**
     * Asks in a dialog.
     *
     * @param documents those of the book, may be empty if it's known
     * @param preferred chosen first if it's one of them, nullable
     * @return what was chosen, null if cancelled
     */
    public static BookPanel ask(final Component parent, final MatriculaBook book, final List<Document> documents,
                                final Document preferred) {
        final BookPanel panel = new BookPanel(book, documents, preferred);
        return JOptionPane.showConfirmDialog(parent, panel, "Book of the scan", JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION ? panel : null;
    }



    /** Shows the attributes the document has if this is chosen. */
    private void show(final JRadioButton choice) {
        remember();
        shown = choice;
        final Document document = documents.get(choice);
        fields.forEach((attribute, field) -> {
            final String kept = document!=null ? MatriculaBook.value(document, attribute) : null;
            field.setText(choice==rbNone ? "" : kept!=null ? kept : entered.get(attribute));
            field.setCaretPosition(0);
            field.setEditable(choice!=rbNone && kept==null);
            final String known = book.get(attribute);
            remarks.get(attribute).setText(document==null || known==null || book.isSame(document, attribute) ? " "
                    : kept==null ? "is added" : "stays, “" + shortened(known) + "” on Matricula Online");
        });
        final Window dialog = SwingUtilities.getWindowAncestor(this);
        if(dialog != null) {
            dialog.pack(); //the remarks may be longer
        }
    }

    /** Keeps what was typed. */
    private void remember() {
        fields.forEach((attribute, field) -> {
            if(shown!=null && field.isEditable()) {
                entered.put(attribute, field.getText());
            }
        });
    }

    /**
     * @return the document to add the scan to, as it's to be stored: without
     *         pages if it's a new one, else with the attributes added; null if
     *         the scan is on its own
     */
    public Document getDocument() {
        if(rbNone.isSelected()) {
            return null;
        }
        remember();
        final Document chosen = documents.get(shown);
        final Map<String, String> values = new LinkedHashMap<>();
        if(chosen != null) {
            values.putAll(chosen.getValues());
        }
        fields.forEach((attribute, field) -> {
            if(field.isEditable() && !field.getText().trim().isEmpty()) {
                values.put(attribute, field.getText().trim());
            }
        });
        return chosen!=null ? chosen.withType(chosen.getType(), values)
                : new Document(Collections.<Page>emptyList()).withType(MatriculaBook.EVIDENCE_TYPE, values);
    }
}
