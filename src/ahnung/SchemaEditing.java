package ahnung;

import ahnung.schema.SchemaChange;
import ahnung.schema.SchemaEditor;
import ahnung.schema.SchemaMigration;
import betterswing.editor.Confirmed;
import java.awt.Component;
import java.util.List;
import javax.swing.JOptionPane;



/** Edits the schema of a project, and fits its evidence to it. */
final class SchemaEditing {
    private SchemaEditing() { }



    /** Edits until it's stored or cancelled. */
    static void edit(final Component parent, final Project project) {
        final SchemaEditor editor = new SchemaEditor(project.getSchema(), project.getEvidence());
        Storing.storeEntered(parent, "Storing the schema failed", () -> ask(parent, project, editor), change ->
                project.rewrite(change.getSchema(),
                        SchemaMigration.apply(change.getSchema(), change.rename(project.getEvidence()))));
    }

    /** @return the change the user accepts with all that comes with it, empty if none */
    private static Confirmed<SchemaChange> ask(final Component parent, final Project project, final SchemaEditor editor) {
        while(true) { //the same editor again: it knows what was renamed
            final Confirmed<SchemaChange> edited = EditorDialog.showEditDialog(parent, "Edit schema", editor);
            if(edited.isEmpty() || edited.get().changesNothing(project.getSchema())) {
                return new Confirmed<>();
            }
            final SchemaChange change = edited.get();
            final Answer answer = confirm(parent, change.describe(project.getEvidence()),
                    SchemaMigration.check(change.getSchema(), change.rename(project.getEvidence())));
            if(answer != Answer.EDIT) {
                return answer==Answer.APPLY ? edited : new Confirmed<SchemaChange>();
            }
        }
    }

    private enum Answer { APPLY, EDIT, CANCEL }

    /**
     * Tells what else changes, if something does.
     *
     * @param renames what is renamed in the evidence too
     * @param problems the evidence that would lose its type
     */
    private static Answer confirm(final Component parent, final List<String> renames, final List<String> problems) {
        if(renames.isEmpty() && problems.isEmpty()) {
            return Answer.APPLY;
        }
        final StringBuilder intro = new StringBuilder();
        if(!renames.isEmpty()) {
            intro.append("Renamed in the evidence too:");
            if(!problems.isEmpty()) {
                renames.forEach(line -> intro.append("\n• ").append(line));
                intro.append("\n\n");
            }
        }
        if(!problems.isEmpty()) {
            intro.append("This evidence would lose its type:");
        }
        final Object[] options = {"Apply", "Edit schema", "Cancel"};
        final int answer = JOptionPane.showOptionDialog(parent,
                Question.list(intro.toString(), problems.isEmpty() ? renames : problems),
                "Schema change", JOptionPane.YES_NO_CANCEL_OPTION,
                problems.isEmpty() ? JOptionPane.QUESTION_MESSAGE : JOptionPane.WARNING_MESSAGE,
                null, options, options[problems.isEmpty() ? 0 : 1]);
        return answer==0 ? Answer.APPLY : answer==1 ? Answer.EDIT : Answer.CANCEL;
    }
}
