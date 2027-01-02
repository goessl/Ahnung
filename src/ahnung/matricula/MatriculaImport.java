package ahnung.matricula;

import ahnung.Project;
import ahnung.Storing;
import ahnung.evidence.Document;
import ahnung.evidence.Page;
import ahnung.schema.Schema;
import java.awt.Component;
import java.io.IOException;
import java.net.URI;
import java.sql.SQLException;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import javax.swing.JDialog;
import javax.swing.JOptionPane;
import javax.swing.JProgressBar;
import javax.swing.SwingWorker;



/**
 * Gets scans from Matricula Online for the project, one at a time: asks for
 * the address of a page, downloads its scan, and finds the document of its
 * book. What the page is has to be entered before it's stored.
 */
public final class MatriculaImport {

    private static final String TITLE = "Add from Matricula Online";

    private final Project project;
    /** the address asked for last, to go on with the next page */
    private String lastAddress = "";



    public MatriculaImport(final Project project) {
        this.project = project;
        project.addPropertyChangeListener(e -> {
            if(Project.DATABASE_PROPERTY.equals(e.getPropertyName())) {
                lastAddress = "";
            }
        });
    }



    /** A scan to add, with the document it gets into. */
    public final class Added {
        private final URI address;
        private final Page page;
        private final Document document;
        private final boolean isNew;

        private Added(final URI address, final Page page, final Document document, final boolean isNew) {
            this.address = address;
            this.page = page;
            this.document = document;
            this.isNew = isNew;
        }

        /** @return the page of the scan, not stored yet */
        public Page getPage() {
            return page;
        }

        /** @return the document it gets into as it will be, maybe a new one; null if the page is on its own */
        public Document getDocument() {
            return document;
        }

        /** @return the schema with the types of the page and of a new document, they're added when it's stored */
        public Schema getSchema() {
            final Schema schema = MatriculaOnline.withEvidenceType(project.getSchema());
            return isNew ? MatriculaBook.withEvidenceType(schema) : schema;
        }

        /**
         * Stores the page in the document, at its place there, and what's new of the document.
         *
         * @param entered the page with what was entered about it
         * @return the stored page
         */
        public Page store(final Page entered) throws SQLException {
            project.setSchema(getSchema());
            if(document == null) {
                return project.addEvidence(entered);
            }
            final List<Page> pages = Collections.singletonList(entered);
            if(isNew) {
                return project.addEvidence(document.withPages(pages)).getPages().get(0);
            }
            project.setDocument(document);
            return project.addPages(document.getId(), MatriculaOnline.placeIn(document, address), pages).get(0);
        }
    }

    /**
     * Asks for the address of a page and gets its scan.
     *
     * @param preferred document proposed first if there are several of the book, nullable
     * @return the scan, null if cancelled or failed: the user was told why
     */
    public Added ask(final Component parent, final Document preferred) {
        final URI address = askAddress(parent);
        final MatriculaOnline.Scan scan = address!=null ? download(parent, address) : null;
        return scan==null ? null
                : place(parent, MatriculaOnline.evidence(scan.getImage(), address), address, scan.getBook(), preferred);
    }

    private URI askAddress(final Component parent) {
        String text = lastAddress;
        while(true) {
            text = (String)JOptionPane.showInputDialog(parent, "Address of a Matricula Online page showing a scan, e.g.\n"
                    + MatriculaOnline.EXAMPLE, TITLE, JOptionPane.PLAIN_MESSAGE, null, null, text);
            if(text == null) {
                return null;
            }
            try {
                final URI address = MatriculaOnline.parsePage(text);
                lastAddress = address.toString();
                return address;
            } catch(final IllegalArgumentException ex) {
                JOptionPane.showMessageDialog(parent, ex.getMessage(), TITLE, JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    /**
     * Downloads in the background while a dialog lets the user cancel.
     *
     * @return the scan, null if cancelled or failed: the user was told why
     */
    private static MatriculaOnline.Scan download(final Component parent, final URI address) {
        final JProgressBar progress = new JProgressBar();
        progress.setIndeterminate(true);
        final JOptionPane pane = new JOptionPane(new Object[]{"Downloading " + address + " …", progress},
                JOptionPane.PLAIN_MESSAGE, JOptionPane.DEFAULT_OPTION, null, new Object[]{"Cancel"});
        final JDialog dialog = pane.createDialog(parent, TITLE);
        final SwingWorker<MatriculaOnline.Scan, Void> worker = new SwingWorker<MatriculaOnline.Scan, Void>() {
            @Override
            protected MatriculaOnline.Scan doInBackground() throws IOException {
                return MatriculaOnline.download(address);
            }

            @Override
            protected void done() {
                dialog.dispose();
            }
        };
        worker.execute();
        dialog.setVisible(true); //until downloaded or cancelled
        if(!worker.isDone()) {
            worker.cancel(true);
            return null;
        }
        try {
            return worker.get();
        } catch(final ExecutionException ex) {
            Storing.showError(parent, "Downloading failed",
                    ex.getCause() instanceof Exception ? (Exception)ex.getCause() : ex);
        } catch(final InterruptedException | CancellationException ex) {
            //cancelled
        }
        return null;
    }

    /**
     * Finds the document of the scan's book. The user is asked if there is
     * none yet, if attributes would be added to it, or if it isn't certain
     * which one it is.
     *
     * @param preferred proposed first if there are several, nullable
     * @return the scan with its document, null if cancelled
     */
    public Added place(final Component parent, final Page scan, final URI address, final MatriculaBook book,
                       final Document preferred) {
        final List<Document> documents = MatriculaOnline.documentsOf(address, book, project.getEvidence());
        final Document document;
        if(documents.size()==1 && MatriculaOnline.isLinked(documents.get(0), address)
                && book.getMissing(documents.get(0)).isEmpty()) {
            document = documents.get(0);
        } else if(documents.isEmpty() && book.isUnknown()) {
            document = null;
        } else {
            final BookPanel chosen = BookPanel.ask(parent, book, documents, preferred);
            if(chosen == null) {
                return null;
            }
            document = chosen.getDocument();
        }
        return new Added(address, scan, document, document!=null
                && documents.stream().noneMatch(d -> d.getId().equals(document.getId())));
    }
}
