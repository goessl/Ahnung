package ahnung.evidence;

import betterswing.editor.InvalidInputException;
import betterswing.localdate.LocalDateFormatter;
import betterswing.localdate.NullableLocalDateField;
import java.time.LocalDate;



/** Reads entered dates, refusing those the database can't store. */
final class DateFields {

    /** the days skipped when the Gregorian calendar began */
    private static final LocalDate SKIPPED_FIRST = LocalDate.of(1582, 10, 5),
                                   SKIPPED_LAST = LocalDate.of(1582, 10, 14);



    private DateFields() { }



    /**
     * @param what whose date it is, for the message
     * @return null if nothing is entered
     */
    static LocalDate get(final NullableLocalDateField field, final String what) throws InvalidInputException {
        final LocalDate date;
        try {
            date = field.get();
        } catch(final InvalidInputException ex) {
            throw new InvalidInputException("Invalid date for " + what + ", use dd.MM.yyyy", field, ex);
        }
        if(date == null) {
            return null;
        }
        if(!date.isBefore(SKIPPED_FIRST) && !date.isAfter(SKIPPED_LAST)) {
            throw new InvalidInputException("The date for " + what + " can't be stored:\n"
                    + "the Gregorian calendar skipped the days from "
                    + LocalDateFormatter.FORMATTER.format(SKIPPED_FIRST) + " to "
                    + LocalDateFormatter.FORMATTER.format(SKIPPED_LAST) + ".\n"
                    + "Leave it empty and write the date into the note.", field, null);
        }
        if(date.getYear()<1 || date.getYear()>9999) {
            throw new InvalidInputException("Invalid date for " + what
                    + ", the year must be from 0001 to 9999", field, null);
        }
        return date;
    }
}
