package ahnung.db;



/** The kinds of things a database stores, to check whether a report has all of them. */
public enum Stored {
    DOCUMENTS("Documents of several pages", "evidence WHERE kind = 'document'"),
    PAGES("Pages, in documents or on their own", "evidence WHERE kind = 'page'"),
    EVIDENCE_TYPES("Types of evidence", "evidence WHERE type_name IS NOT NULL"),
    EVIDENCE_VALUES("Attributes of evidence", "evidence_value"),
    EVIDENCE_INK("Attributes of evidence with marked ink", "evidence_ink"),
    EVIDENCE_NOTES("Notes on evidence", "evidence WHERE note IS NOT NULL"),
    IMAGES("Images", "evidence WHERE image IS NOT NULL"),
    OBJECTS("Objects", "instance"),
    VALUES("Texts of objects", "instance_value WHERE reference IS NULL"),
    REFERENCES("References to other objects", "instance_value WHERE reference IS NOT NULL"),
    INK("Values of objects with marked ink", "instance_ink"),
    OBJECT_NOTES("Notes on objects", "instance WHERE note IS NOT NULL"),
    DECISIONS("Manual decisions", "decision"),
    DECISION_NOTES("Notes on decisions", "decision WHERE note IS NOT NULL");

    private final String title, rows;

    Stored(final String title, final String rows) {
        this.title = title;
        this.rows = rows;
    }

    /** @return the query for how many there are */
    String getQuery() {
        return "SELECT COUNT(*) FROM " + rows;
    }

    /** @return its name for the user */
    @Override
    public String toString() {
        return title;
    }
}
