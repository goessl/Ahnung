package ahnung.evidence;

import ahnung.db.AhnungDatabase;
import betterswing.editor.InvalidInputException;
import betterswing.localdate.NullableLocalDateField;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;



public class DateFieldsTest {

    private static LocalDate get(final LocalDate date) throws InvalidInputException {
        return DateFields.get(new NullableLocalDateField(date), "birth");
    }

    /** Exactly those the database can't store. */
    @Test
    public void refusesWhatCannotBeStored() throws Exception {
        final LocalDate[] dates = {LocalDate.of(0, 12, 31), LocalDate.of(1, 1, 1), LocalDate.of(1582, 10, 4),
            LocalDate.of(1582, 10, 5), LocalDate.of(1582, 10, 14), LocalDate.of(1582, 10, 15),
            LocalDate.of(9999, 12, 31)};
        try(final AhnungDatabase database = new AhnungDatabase(DriverManager.getConnection(
                "jdbc:hsqldb:mem:dates" + System.nanoTime() + ";shutdown=true", "SA", ""), "dates")) {
            for(int i=0; i<dates.length; ++i) {
                boolean stored, accepted;
                try {
                    database.insert(new Evidence("x", "scan", Image.NONE, null, Collections.<String, Object>emptyMap(),
                            new Snippet(Collections.singletonList(new Instance(1, "Event",
                                    Collections.singletonMap("timestamp", dates[i]))))), i);
                    stored = true;
                } catch(final SQLException ex) {
                    stored = false;
                }
                try {
                    accepted = dates[i].equals(get(dates[i]));
                } catch(final InvalidInputException ex) {
                    assertTrue(ex.getMessage(), ex.getMessage().contains("date for birth"));
                    accepted = false;
                }
                assertEquals(dates[i].toString(), stored, accepted);
            }
        }
        assertNull(get(null));
    }
}
