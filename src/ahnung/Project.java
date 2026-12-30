package ahnung;

import ahnung.db.AhnungDatabase;
import ahnung.db.DatabaseFiles;
import ahnung.evidence.Describer;
import ahnung.evidence.Document;
import ahnung.evidence.Evidence;
import ahnung.evidence.Instance;
import ahnung.evidence.Page;
import ahnung.evidence.Snippet;
import ahnung.graph.Decision;
import ahnung.graph.Decisions;
import ahnung.graph.InstanceKey;
import ahnung.graph.KnowledgeGraph;
import ahnung.graph.Merger;
import ahnung.schema.Schema;
import ahnung.schema.SchemaMigration;
import betterswing.collections.ListModifications;
import betterswing.collections.lists.ArrayListModel;
import java.beans.PropertyChangeListener;
import java.beans.PropertyChangeSupport;
import java.io.IOException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;



/**
 * What the user works on: the schema, the evidence list and the manual merge
 * decisions of the open database.
 * <p>
 * Changes go through this class: they are written to the database first and
 * only then shown in the models, so the models always show what's stored. If
 * writing fails nothing changes. Don't modify {@link #getEvidence()} or
 * {@link #getDecisions()} directly.
 */
public class Project implements AutoCloseable {

    public static final String SCHEMA_PROPERTY = "schema";
    /** another database, not the same one {@link #reopen opened again} */
    public static final String DATABASE_PROPERTY = "database";
    public static final String VIEWING_PROPERTY = "viewing";



    private final PropertyChangeSupport changes = new PropertyChangeSupport(this);
    private final ArrayListModel<Evidence> evidence = new ArrayListModel<>();
    private final ArrayListModel<Decision> decisions = new ArrayListModel<>();
    private Schema schema = Schema.EMPTY;
    private AhnungDatabase database = null;



    public void addPropertyChangeListener(final PropertyChangeListener listener) {
        changes.addPropertyChangeListener(listener);
    }

    public void removePropertyChangeListener(final PropertyChangeListener listener) {
        changes.removePropertyChangeListener(listener);
    }



    /** @return the open database, null if none */
    public AhnungDatabase getDatabase() {
        return database;
    }

    private AhnungDatabase requireOpen() throws IllegalStateException {
        if(database == null) {
            throw new IllegalStateException("No database open");
        }
        return database;
    }

    private AhnungDatabase requireEditable() throws IllegalStateException, SQLException {
        if(requireOpen().isReadOnly()) {
            throw new SQLException("The database is only open to look at it.");
        }
        return database;
    }

    /** @return whether the database is only open to look at it: nothing can be changed */
    public boolean isViewing() {
        return database!=null && database.isReadOnly();
    }

    public Schema getSchema() {
        return schema;
    }

    /** @return the evidence in list order, to observe; change it with this class */
    public ArrayListModel<Evidence> getEvidence() {
        return evidence;
    }

    /** @return the manual decisions, to observe; change them with this class */
    public ArrayListModel<Decision> getDecisions() {
        return decisions;
    }



    private void show(final Schema schema) {
        final Schema old = this.schema;
        this.schema = schema;
        if(!old.equals(schema)) {
            changes.firePropertyChange(SCHEMA_PROPERTY, old, schema);
        }
    }

    private void show(final AhnungDatabase.Content content) {
        show(content.getSchema());
        evidence.clear();
        evidence.addAll(content.getEvidence());
        showDecisions(content.getDecisions());
    }

    private void showDecisions(final List<Decision> list) {
        if(!decisions.equals(list)) {
            final List<Decision> copy = new ArrayList<>(list);
            decisions.clear();
            decisions.addAll(copy);
        }
    }

    /** Shows it with as few changes as possible: unchanged rows keep their state. */
    private void show(final List<Evidence> list) {
        final Set<String> ids = new HashSet<>();
        list.forEach(e -> ids.add(e.getId()));
        for(int i=evidence.size()-1; i>=0; --i) {
            if(!ids.contains(evidence.get(i).getId())) {
                evidence.remove(i);
            }
        }
        for(int i=0; i<list.size(); ++i) {
            int old = i;
            while(old<evidence.size() && !evidence.get(old).getId().equals(list.get(i).getId())) {
                ++old;
            }
            if(old==i && i<evidence.size()) {
                if(evidence.get(i) != list.get(i)) {
                    evidence.set(i, list.get(i));
                }
                continue;
            }
            if(old < evidence.size()) {
                evidence.remove(old);
            }
            evidence.add(i, list.get(i));
        }
    }

    /**
     * Shows the content of a database, closing the previous one.
     *
     * @param database database to own
     * @return the evidence whose type the schema hasn't got, shown without it
     * @throws SQLException if loading fails, then it's closed and nothing
     *         changed; or if closing the previous database failed, then the
     *         new one is open
     */
    public List<String> open(final AhnungDatabase database) throws SQLException {
        final AhnungDatabase.Content content = load(database);
        final AhnungDatabase old = this.database;
        final boolean viewing = isViewing();
        this.database = database;
        show(content);
        changes.firePropertyChange(DATABASE_PROPERTY, old, database);
        changes.firePropertyChange(VIEWING_PROPERTY, viewing, isViewing());
        if(old != null) {
            old.close();
        }
        return content.getWarnings();
    }

    /** Loads its content, or closes it. */
    private static AhnungDatabase.Content load(final AhnungDatabase database) throws SQLException {
        try {
            return database.load();
        } catch(final SQLException | RuntimeException ex) {
            database.closeAfter(ex);
            throw ex;
        }
    }

    /**
     * Opens the same database again, to edit it or only to look at it, with
     * what others changed meanwhile. It's closed before: it can't be open for
     * both. What's shown stays as far as it's still there.
     *
     * @return as {@link #open}
     * @throws IOException if someone else edits it
     * @throws SQLException if closing, opening or loading fails. In both cases
     *         it's open as before; if that's impossible the project is closed
     */
    public List<String> reopen(final boolean viewing) throws IllegalStateException, IOException, SQLException {
        final AhnungDatabase old = requireOpen();
        try {
            old.close();
            return replace(old.getFiles(), viewing);
        } catch(final IOException | SQLException | RuntimeException ex) {
            if(database == old) { //else it's open
                try {
                    replace(old.getFiles(), old.isReadOnly());
                } catch(final IOException | SQLException | RuntimeException again) {
                    ex.addSuppressed(again);
                    old.closeAfter(ex); //maybe that failed
                    clear();
                }
            }
            throw ex;
        }
    }

    private List<String> replace(final DatabaseFiles files, final boolean viewing) throws IOException, SQLException {
        final AhnungDatabase opened = viewing ? AhnungDatabase.view(files) : AhnungDatabase.open(files);
        final AhnungDatabase.Content content = load(opened);
        final boolean before = isViewing();
        database = opened;
        show(content.getSchema());
        show(content.getEvidence());
        showDecisions(content.getDecisions());
        changes.firePropertyChange(VIEWING_PROPERTY, before, isViewing());
        return content.getWarnings();
    }

    /** Closes the database, the project is empty afterwards. */
    @Override
    public void close() throws SQLException {
        final AhnungDatabase old = database;
        if(old != null) {
            clear();
            old.close();
        }
    }

    /** Shows nothing, without a database. */
    private void clear() {
        final AhnungDatabase old = database;
        final boolean viewing = isViewing();
        database = null;
        evidence.clear();
        decisions.clear();
        show(Schema.EMPTY);
        changes.firePropertyChange(DATABASE_PROPERTY, old, null);
        changes.firePropertyChange(VIEWING_PROPERTY, viewing, false);
    }



    /**
     * Replaces the schema, fitting the evidence to it.
     *
     * @see SchemaMigration#check to tell the user what loses its type
     */
    public void setSchema(final Schema newSchema) throws NullPointerException, SQLException {
        if(!newSchema.equals(schema)) {
            rewrite(newSchema, SchemaMigration.apply(newSchema, evidence));
        }
    }

    /**
     * Replaces schema and evidence at once, e.g. after renaming a type in
     * both. Objects keep their ids, so decisions stay.
     *
     * @param newSchema the schema afterwards, maybe the same
     * @param updated all evidence afterwards, in list order with the same ids
     *        and pages; the unchanged as they were
     */
    public void rewrite(final Schema newSchema, final List<Evidence> updated)
            throws NullPointerException, IllegalArgumentException, SQLException {
        final List<Evidence> old = new ArrayList<>(evidence);
        final List<Decision> kept = Decisions.about(updated, decisions);
        requireEditable().replaceSchema(newSchema, old, updated, kept);
        show(newSchema);
        show(updated);
        showDecisions(kept);
    }

    /**
     * Appends a page on its own to the evidence.
     *
     * @return the stored page, with its database id
     */
    public Page addEvidence(final Page added) throws SQLException {
        final Page stored = requireEditable().insert(added, evidence.size());
        evidence.add(stored);
        return stored;
    }

    /**
     * Appends a document with its pages, all new, to the evidence.
     *
     * @return the stored document, it and its pages with their database ids
     */
    public Document addEvidence(final Document added) throws SQLException {
        final Document stored = requireEditable().insert(added, evidence.size());
        evidence.add(stored);
        return stored;
    }

    /**
     * Replaces a page, on its own or in a document.
     *
     * @param updated new version of the page with the same id
     * @param idMapping old instance id to new one for the instances that
     *        survived, e.g. after renumbering; decisions follow, those about
     *        other instances of this page are dropped. Null if the ids
     *        didn't change.
     */
    public void setPage(final Page updated, final Map<Integer, Integer> idMapping)
            throws IllegalArgumentException, SQLException {
        final int index = indexOf(updated.getId());
        final Page old = getPage(updated.getId());
        if(old == null) {
            throw new IllegalArgumentException("Unknown page " + updated);
        }
        if(old.equals(updated)) {
            return;
        }
        final List<Evidence> after = new ArrayList<>(evidence);
        after.set(index, with(evidence.get(index), updated));
        //equal objects that only changed places: nothing changed for the decisions
        final boolean changed = !old.getSnippet().equals(updated.getSnippet());
        final List<Decision> kept = Decisions.about(after, idMapping!=null && changed
                ? Decisions.remap(decisions, updated.getId(), idMapping) : decisions);
        final Page stored = requireEditable().update(old, updated, kept);
        evidence.set(index, with(evidence.get(index), stored));
        showDecisions(kept);
    }

    /** @return the evidence with the page instead of the one with the same id */
    private static Evidence with(final Evidence evidence, final Page updated) {
        return evidence instanceof Document ? ((Document)evidence).withPages(
                page -> page.getId().equals(updated.getId()) ? updated : page) : updated;
    }

    /**
     * Replaces the note on an object.
     *
     * @param key the object, one of a page of the project
     * @param note null for none
     */
    public void setNote(final InstanceKey key, final String note) throws SQLException {
        final Page page = getPage(key.getPageId());
        final List<Instance> instances = new ArrayList<>(page.getSnippet().getInstances());
        instances.replaceAll(instance -> instance.getId()==key.getInstanceId() ? instance.withNote(note) : instance);
        setPage(page.withSnippet(new Snippet(instances)), null);
    }

    /**
     * Adds new pages to a document.
     *
     * @param index position of the first of them in the document
     * @return the stored pages, with their database ids
     */
    public List<Page> addPages(final String documentId, final int index, final List<Page> added)
            throws IllegalArgumentException, IndexOutOfBoundsException, SQLException {
        final Document document = getDocument(documentId);
        final List<Page> stored = requireEditable().insert(added, document, index);
        final List<Page> pages = new ArrayList<>(document.getPages());
        pages.addAll(index, stored);
        evidence.set(evidence.indexOf(document), document.withPages(pages));
        return stored;
    }

    /**
     * Replaces what a document is: type and values, ink, note, and the
     * order of its pages.
     *
     * @param updated new version of the document with the same id and pages,
     *        see {@link #setPage} to change them
     */
    public void setDocument(final Document updated) throws IllegalArgumentException, SQLException {
        final Document old = getDocument(updated.getId());
        if(!new HashSet<>(old.getPages()).equals(new HashSet<>(updated.getPages()))) {
            throw new IllegalArgumentException("Different pages");
        }
        if(!old.equals(updated)) {
            final List<Evidence> after = new ArrayList<>(evidence);
            after.set(after.indexOf(old), updated);
            arrange(after);
        }
    }

    /**
     * Makes a document of pages of the project. It takes the place of the
     * first of them, or is beside the document it was in.
     *
     * @param added the document, with pages as they are in the project
     * @return the stored document, with its database id
     */
    public Document combine(final Document added) throws IllegalArgumentException, SQLException {
        final Set<String> ids = new HashSet<>();
        added.getPages().forEach(page -> ids.add(page.getId()));
        final List<Evidence> after = new ArrayList<>();
        int place = -1;
        for(final Evidence e : evidence) {
            final boolean affected = hasPageOf(e, ids);
            if(!affected || e instanceof Document) {
                after.add(without(e, ids));
            }
            if(affected && place<0) {
                place = after.size();
                after.add(added);
            }
        }
        if(place < 0) {
            throw new IllegalArgumentException("No page of the evidence");
        }
        arrange(after);
        return (Document)evidence.get(place);
    }

    /**
     * Moves pages to the end of a document, on their own or from others.
     *
     * @param pageIds ids of the pages, those of the document stay where they are
     */
    public void moveToDocument(final String documentId, final Collection<String> pageIds)
            throws IllegalArgumentException, SQLException {
        final Document document = getDocument(documentId);
        final Set<String> ids = new HashSet<>(pageIds);
        final List<Page> pages = new ArrayList<>(document.getPages());
        pages.forEach(page -> ids.remove(page.getId()));
        final List<Evidence> after = new ArrayList<>();
        for(final Evidence e : evidence) {
            e.getPages().stream().filter(page -> ids.contains(page.getId())).forEach(pages::add);
            if(e instanceof Document || !ids.contains(e.getId())) {
                after.add(without(e, ids));
            }
        }
        after.set(after.indexOf(document), document.withPages(pages));
        arrange(after);
    }

    /**
     * Puts pages of documents on their own, after their document.
     *
     * @param ids ids of the pages; of documents to put all their pages in
     *        their place, what the document itself was is lost then
     */
    public void takeOut(final Collection<String> ids) throws SQLException {
        final List<Evidence> after = new ArrayList<>();
        for(final Evidence e : evidence) {
            final boolean dissolved = e instanceof Document && ids.contains(e.getId());
            if(!dissolved) {
                after.add(without(e, ids));
            }
            if(e instanceof Document) {
                e.getPages().stream().filter(page -> dissolved || ids.contains(page.getId())).forEach(after::add);
            }
        }
        arrange(after);
    }

    /**
     * Removes evidence with everything deduced from it.
     *
     * @param ids ids of documents, removed with their pages, and of pages, also of documents that stay
     */
    public void removeEvidence(final Collection<String> ids) throws SQLException {
        final List<Evidence> after = new ArrayList<>();
        for(final Evidence e : evidence) {
            if(!ids.contains(e.getId())) {
                after.add(without(e, ids));
            }
        }
        arrange(after);
    }

    /**
     * Moves evidence one step: pages of a document in it, unless it's moved
     * itself, everything else in the list. What is at the end stays there.
     *
     * @param towardsStart whether to move it up, else down
     */
    public void moveEvidence(final Collection<String> ids, final boolean towardsStart) throws SQLException {
        final List<Evidence> after = new ArrayList<>();
        for(final Evidence e : evidence) {
            after.add(!ids.contains(e.getId()) && hasPageOf(e, ids)
                    ? ((Document)e).withPages(moved(e.getPages(), ids, towardsStart)) : e);
        }
        arrange(moved(after, ids, towardsStart));
    }

    /** @return the evidence with those moved one step */
    private static <E extends Evidence> List<E> moved(final List<E> list, final Collection<String> ids,
                                                      final boolean towardsStart) {
        final List<E> order = new ArrayList<>(list);
        final int[] indices = IntStream.range(0, order.size())
                .filter(i -> ids.contains(order.get(i).getId())).toArray();
        if(towardsStart) {
            ListModifications.moveDown(order, indices);
        } else {
            ListModifications.moveUp(order, indices);
        }
        return order;
    }

    /**
     * Moves a page or a document to a place in the list, or a page to one in
     * a document.
     *
     * @param id id of the page, on its own or in a document, or of the document
     * @param documentId id of the document the page gets into, maybe the one
     *        it's in; null to be on its own in the list
     * @param index before which one there it gets, counted as they are now;
     *        their number to be the last
     */
    public void moveEvidenceTo(final String id, final String documentId, final int index)
            throws IllegalArgumentException, IndexOutOfBoundsException, SQLException {
        final Evidence moved = evidence.stream().flatMap(e -> e.getParts().stream())
                .filter(part -> part.getId().equals(id)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown evidence " + id));
        final Document document = documentId!=null ? getDocument(documentId) : null;
        if(document!=null && !(moved instanceof Page)) {
            throw new IllegalArgumentException(moved + " can't be in a document");
        }
        final List<Evidence> order = document==null ? placed(evidence, moved, index) : new ArrayList<>(evidence);
        final Document filled = document==null ? null
                : document.withPages(placed(document.getPages(), (Page)moved, index));
        final List<Evidence> after = new ArrayList<>();
        for(final Evidence e : order) {
            if(e == document) {
                after.add(filled);
            } else if(document==null || e!=moved) {
                after.add(without(e, Collections.singleton(id)));
            }
        }
        arrange(after);
    }

    /** @return the list with the evidence, in it or not, before the one now at the index */
    private static <E extends Evidence> List<E> placed(final List<? extends E> list, final E moved, final int index)
            throws IndexOutOfBoundsException {
        final List<E> before = new ArrayList<>(list.subList(0, index));
        final List<E> after = new ArrayList<>(list.subList(index, list.size()));
        before.removeIf(e -> e.getId().equals(moved.getId()));
        after.removeIf(e -> e.getId().equals(moved.getId()));
        before.add(moved);
        before.addAll(after);
        return before;
    }

    private static boolean hasPageOf(final Evidence e, final Collection<String> pageIds) {
        return e.getPages().stream().anyMatch(page -> pageIds.contains(page.getId()));
    }

    /** @return the evidence, a document without the pages; itself if it hasn't got them */
    private static Evidence without(final Evidence e, final Collection<String> pageIds) {
        if(e instanceof Page || !hasPageOf(e, pageIds)) {
            return e;
        }
        return ((Document)e).withPages(e.getPages().stream().filter(page -> !pageIds.contains(page.getId()))
                .collect(Collectors.toList()));
    }

    /**
     * Stores and shows the evidence arranged differently. Decisions about
     * what isn't there any more are gone.
     *
     * @see AhnungDatabase#arrange
     */
    private void arrange(final List<Evidence> after) throws SQLException {
        if(!after.equals(evidence)) {
            final List<Evidence> stored = requireEditable().arrange(new ArrayList<>(evidence), after);
            show(stored);
            showDecisions(Decisions.about(stored, decisions));
        }
    }

    /**
     * What is lost if pages leave their documents: ink stating a document's
     * values is on its own pages.
     *
     * @param pageIds ids of the pages
     * @return the marked values for the user, e.g. "title of Taufbuch 1820 on cover.jpg"
     */
    public List<String> getInkOnlyIn(final Collection<String> pageIds) {
        final List<String> lost = new ArrayList<>();
        for(final Evidence e : evidence) {
            if(e instanceof Document) {
                e.getPageInk().forEach((attribute, ink) -> {
                    if(pageIds.contains(ink.getPageId())) {
                        lost.add(attribute + " of " + e + " on " + e.shortNameOf(e.getPage(ink.getPageId())));
                    }
                });
            }
        }
        return lost;
    }



    /** @return the document with the id */
    private Document getDocument(final String id) throws IllegalArgumentException {
        for(final Evidence e : evidence) {
            if(e instanceof Document && e.getId().equals(id)) {
                return (Document)e;
            }
        }
        throw new IllegalArgumentException("Unknown document " + id);
    }

    /** @return where the page, or the document it's in, is in the evidence list, -1 if it isn't */
    public int indexOf(final String pageId) {
        for(int i=0; i<evidence.size(); ++i) {
            if(evidence.get(i).getPage(pageId) != null) {
                return i;
            }
        }
        return -1;
    }

    /** @return the document the page is in, null if it's on its own or there is no such page */
    public Document getDocumentOf(final String pageId) {
        final int index = indexOf(pageId);
        return index>=0 && evidence.get(index) instanceof Document ? (Document)evidence.get(index) : null;
    }

    /** @return the page, on its own or in a document, null if there is none */
    public Page getPage(final String id) {
        final int index = indexOf(id);
        return index>=0 ? evidence.get(index).getPage(id) : null;
    }

    /** @return what to call an existing page for the user, with its document */
    public String getPageName(final String id) {
        final Evidence e = evidence.get(indexOf(id));
        return e.nameOf(e.getPage(id));
    }

    /**
     * @param key instance key
     * @return the instance, null if there is none
     */
    public Instance getInstance(final InstanceKey key) {
        final Page page = getPage(key.getPageId());
        return page!=null ? page.getSnippet().getInstance(key.getInstanceId()) : null;
    }

    /** @return the object for the user with its page, e.g. "#1 Person: Paul Huber in 12.jpg" */
    public String describe(final InstanceKey key) {
        final Instance instance = getInstance(key);
        return instance==null ? "(missing)" : Describer.summary(schema, instance,
                getPage(key.getPageId()).getSnippet()::getInstance) + " in " + getPageName(key.getPageId());
    }

    /**
     * Adds decisions, replacing earlier ones about the same pairs.
     */
    public void decide(final Collection<Decision> added) throws SQLException {
        decide(Collections.<Decision>emptySet(), added);
    }

    /**
     * Changes decisions at once.
     *
     * @param withdrawn decisions to take back
     * @param added decisions to add, replacing earlier ones about the same pairs
     */
    public void decide(final Collection<Decision> withdrawn, final Collection<Decision> added)
            throws SQLException {
        final List<Decision> result = new ArrayList<>();
        for(final Decision old : decisions) {
            boolean replaced = withdrawn.contains(old);
            for(final Decision decision : added) {
                replaced |= old.isAboutSamePair(decision);
            }
            if(!replaced) {
                result.add(old);
            }
        }
        result.addAll(added);
        setDecisions(result);
    }

    /**
     * @param newDecisions all decisions, about existing objects and at most
     *        one per pair
     */
    public void setDecisions(final List<Decision> newDecisions) throws SQLException {
        final List<Decision> unique = new ArrayList<>(new LinkedHashSet<>(newDecisions));
        if(decisions.equals(unique)) {
            return;
        }
        final Set<Decision> withdrawn = new LinkedHashSet<>(decisions);
        withdrawn.removeAll(unique);
        final Set<Decision> added = new LinkedHashSet<>(unique);
        added.removeAll(decisions);
        requireEditable().changeDecisions(withdrawn, added);
        showDecisions(unique);
    }

    public KnowledgeGraph merge() {
        return Merger.merge(schema, Collections.unmodifiableList(evidence), decisions);
    }
}
