package ahnung;

import ahnung.graph.Decision;
import ahnung.graph.InstanceKey;
import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;



public class DecisionsPanelTest {

    @Test
    public void notesCanBeChanged() throws Exception {
        try(final Project project = new Project()) {
            final InstanceKey a = new InstanceKey("1", 1), b = new InstanceKey("2", 1), c = new InstanceKey("3", 1);
            final Decision same = new Decision(Decision.Kind.SAME, a, b, "same house");
            final Decision distinct = new Decision(Decision.Kind.DISTINCT, a, c);
            final DecisionsPanel panel = new DecisionsPanel(project);
            panel.set(Arrays.asList(same, distinct));
            assertFalse(panel.isDirty());
            panel.setNote(new int[]{0, 1}, "see the census");
            assertTrue(panel.isDirty());
            assertEquals(Arrays.asList(same.withNote("see the census"), distinct.withNote("see the census")), panel.get());
            panel.setNote(new int[]{0}, "same house");
            panel.setNote(new int[]{1}, null);
            assertFalse("as before", panel.isDirty());
            assertEquals(Collections.emptyList(), project.getDecisions());
        }
    }
}
