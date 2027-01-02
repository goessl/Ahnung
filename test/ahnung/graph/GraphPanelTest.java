package ahnung.graph;

import ahnung.Project;
import ahnung.Search;
import ahnung.db.AhnungDatabase;
import ahnung.evidence.Instance;
import ahnung.evidence.NoteArea;
import ahnung.evidence.Page;
import ahnung.evidence.Reference;
import ahnung.evidence.Snippet;
import betterswing.blobs.ImmutableFileBlob;
import java.awt.Component;
import java.awt.Container;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.swing.JButton;
import javax.swing.JList;
import javax.swing.SwingUtilities;
import org.junit.Test;
import static org.junit.Assert.*;



public class GraphPanelTest {

    @Test
    public void hiddenTypesAreNotSearchedUntilShownAgain() throws Exception {
        try(final Project project = new Project()) {
            project.open(new AhnungDatabase(DriverManager.getConnection(
                    "jdbc:hsqldb:mem:graphpanel;shutdown=true", "SA", ""), "test"));
            final Map<String, Object> paul = new HashMap<>();
            paul.put("forename", "Paul");
            paul.put("birth", new Reference(2));
            project.addEvidence(new Page(new ImmutableFileBlob("a", new byte[]{1}))
                    .withSnippet(new Snippet(Arrays.asList(new Instance(1, "Person", paul),
                            new Instance(2, "Event", Collections.singletonMap("place", "Paulsdorf"))))));

            SwingUtilities.invokeAndWait(() -> {
                final GraphPanel panel = new GraphPanel();
                panel.setProject(project);
                panel.setSearch(Search.of("paul"));
                assertEquals(2, panel.getMatchCount());

                assertEquals("Show…", showButton(panel).getText());
                panel.hideTypes(Collections.singleton("Event"));
                assertEquals("Show: 1 of 2 types", showButton(panel).getText());
                assertEquals("only the person", 1, panel.getMatchCount());
                assertEquals(1, panel.revealMatch(1));
                assertEquals("Person", panel.getSelectedEntities().get(0).getType());

                //following a link to it shows its type again
                final Entity event = project.merge().getEntities().stream()
                        .filter(entity -> entity.getType().equals("Event")).findFirst().get();
                panel.hideTypes(Collections.singleton("Event"));
                panel.reveal(panel.getSelectedEntities().get(0).getReferences(
                        panel.getSelectedEntities().get(0).getAttributes().indexOf("birth")).get(0));
                assertEquals(event.getKey(), panel.getSelectedEntities().get(0).getKey());
                assertEquals(2, panel.getMatchCount());

                panel.hideTypes(Collections.singleton("Person"));
                assertEquals("still selected", 1, panel.getSelectedEntities().size());
                panel.hideTypes(Collections.singleton("Event"));
                assertTrue("hidden ones aren't selected", panel.getSelectedEntities().isEmpty());
                panel.setProject(null);
            });
        }
    }

    @Test
    public void notesAreStoredAndMatchesDecided() throws Exception {
        try(final Project project = new Project()) {
            project.open(new AhnungDatabase(DriverManager.getConnection(
                    "jdbc:hsqldb:mem:graphpanelreview;shutdown=true", "SA", ""), "test"));
            for(final String surname : new String[]{"Huber", "Hueber", "Moser"}) {
                final Map<String, Object> paul = new HashMap<>();
                paul.put("forename", "Paul");
                paul.put("surname", surname);
                project.addEvidence(new Page(new ImmutableFileBlob(surname, new byte[]{1}))
                        .withSnippet(new Snippet(Collections.singletonList(new Instance(1, "Person", paul)))));
            }
            final GraphPanel[] panel = new GraphPanel[1];
            SwingUtilities.invokeAndWait(() -> {
                panel[0] = new GraphPanel();
                panel[0].setProject(project);
            });
            assertEquals(1, matches(panel[0]));

            SwingUtilities.invokeAndWait(() -> {
                try {
                    project.setNote(new InstanceKey(project.getEvidence().get(1).getId(), 1), "seen in the index too");
                } catch(final SQLException ex) {
                    throw new AssertionError(ex);
                }
            });
            assertEquals("seen in the index too",
                    ((Page)project.getEvidence().get(1)).getSnippet().getInstances().get(0).getNote());
            assertEquals("a note changes no match", 1, matches(panel[0]));

            note(panel[0], "another trade");
            decide(panel[0], "Different");
            assertEquals("decided", 0, matches(panel[0]));
            assertEquals("another trade", project.getDecisions().get(0).getNote());
            assertEquals("not for the next one", null, note(panel[0]).get());
            assertEquals(3, project.merge().getEntities().size());
            assertEquals(Decision.Kind.DISTINCT, project.getDecisions().get(0).getKind());

            SwingUtilities.invokeAndWait(() -> {
                try {
                    project.decide(new ArrayList<>(project.getDecisions()), Collections.<Decision>emptyList());
                } catch(final SQLException ex) {
                    throw new AssertionError(ex);
                }
            });
            assertEquals("taken back", 1, matches(panel[0]));
            decide(panel[0], "Same");
            assertEquals(0, matches(panel[0]));
            assertEquals(2, project.merge().getEntities().size());
            assertEquals("the evidence differs", 1, panel[0].getConflictCount());
            assertNull("nothing written", project.getDecisions().get(0).getNote());
            SwingUtilities.invokeAndWait(() -> panel[0].setProject(null));
        }
    }

    @Test
    public void listsToReviewAreShownIndependently() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            final GraphPanel panel = new GraphPanel();
            final int[] changes = new int[1];
            panel.setChangeListener(() -> ++changes[0]);
            assertFalse(panel.isConflictsShown());
            assertFalse(panel.isPossibleMatchesShown());
            panel.setPossibleMatchesShown(true);
            assertFalse(panel.isConflictsShown());
            panel.setConflictsShown(true);
            assertTrue(panel.isPossibleMatchesShown());
            assertEquals("told, as the lists have a button to hide them", 2, changes[0]);
            panel.setPossibleMatchesShown(false);
            assertTrue(panel.isConflictsShown());
        });
    }

    @Test
    public void aNoteStaysWithItsMatchUntilDecided() throws Exception {
        try(final Project project = new Project()) {
            project.open(new AhnungDatabase(DriverManager.getConnection(
                    "jdbc:hsqldb:mem:graphpanelnotes;shutdown=true", "SA", ""), "test"));
            for(final String name : new String[]{"Paul Huber", "Paul Hueber", "Anna Moser", "Anna Mooser"}) {
                final Map<String, Object> person = new HashMap<>();
                person.put("forename", name.split(" ")[0]);
                person.put("surname", name.split(" ")[1]);
                project.addEvidence(new Page(new ImmutableFileBlob(name, new byte[]{1}))
                        .withSnippet(new Snippet(Collections.singletonList(new Instance(1, "Person", person)))));
            }
            final GraphPanel[] panel = new GraphPanel[1];
            SwingUtilities.invokeAndWait(() -> {
                panel[0] = new GraphPanel();
                panel[0].setProject(project);
            });
            assertEquals(2, matches(panel[0]));
            SwingUtilities.invokeAndWait(() -> {
                final JList<?> list = matchList(panel[0]);
                list.setSelectedIndex(0);
                note(panel[0]).set("look at the index");
                list.setSelectedIndex(1);
                assertNull("the other one has none", note(panel[0]).get());
                list.clearSelection();
                assertNull(note(panel[0]).get());
                list.setSelectedIndex(0);
                assertEquals("look at the index", note(panel[0]).get());
                assertEquals("not stored yet", Collections.singletonList(undecided(list, 0)),
                        panel[0].getUndecidedNotes());
                list.setSelectedIndex(1);
                assertEquals("also while another one is shown", 1, panel[0].getUndecidedNotes().size());
            });
            decide(panel[0], "Different");
            assertEquals(1, matches(panel[0]));
            SwingUtilities.invokeAndWait(() -> {
                assertTrue("stored", panel[0].getUndecidedNotes().isEmpty());
                panel[0].setProject(null);
            });
        }
    }

    private static String undecided(final JList<?> matches, final int row) {
        final PossibleMatch match = (PossibleMatch)matches.getModel().getElementAt(row);
        return match.getFirst() + " / " + match.getSecond() + ": look at the index";
    }

    /** Opening another database changes everything at once: that's one graph, laid out completely. */
    @Test
    public void openingMergesOnce() throws Exception {
        final int[] merges = new int[1];
        try(final Project project = new Project() {
            @Override
            public KnowledgeGraph merge() {
                ++merges[0];
                return super.merge();
            }
        }) {
            final AhnungDatabase database = new AhnungDatabase(DriverManager.getConnection(
                    "jdbc:hsqldb:mem:graphpanelopening;shutdown=true", "SA", ""), "test");
            database.insert(new Page(new ImmutableFileBlob("a", new byte[]{1})).withSnippet(new Snippet(
                    Collections.singletonList(new Instance(1, "Person", Collections.singletonMap("forename", "Paul"))))), 0);
            SwingUtilities.invokeAndWait(() -> {
                new GraphPanel().setProject(project);
                merges[0] = 0;
                try {
                    project.open(database);
                } catch(final SQLException ex) {
                    throw new AssertionError(ex);
                }
            });
            SwingUtilities.invokeAndWait(() -> assertEquals(1, merges[0]));
            SwingUtilities.invokeAndWait(() -> {
                try {
                    project.setNote(new InstanceKey(project.getEvidence().get(0).getId(), 1), "changed");
                } catch(final SQLException ex) {
                    throw new AssertionError(ex);
                }
            });
            SwingUtilities.invokeAndWait(() -> assertEquals("shown again after a change", 2, merges[0]));
        }
    }

    private static NoteArea note(final GraphPanel panel) {
        return all(panel, NoteArea.class).get(0);
    }

    /** Selects the first possible match and writes a note on it. */
    private static void note(final GraphPanel panel, final String note) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            matchList(panel).setSelectedIndex(0);
            note(panel).set(note);
        });
    }

    private static JList<?> matchList(final GraphPanel panel) {
        for(final JList<?> list : all(panel, JList.class)) {
            if(list.getModel().getSize()>0 && list.getModel().getElementAt(0) instanceof PossibleMatch) {
                return list;
            }
        }
        throw new AssertionError("no matches listed");
    }

    /** Selects the first possible match and clicks the button. */
    private static void decide(final GraphPanel panel, final String button) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            matchList(panel).setSelectedIndex(0);
            assertEquals("both are selected", 2, panel.getSelectedEntities().size());
            for(final JButton b : all(panel, JButton.class)) {
                if(button.equals(b.getText())) {
                    b.doClick();
                }
            }
        });
    }

    /** @return the button above the graph to choose the types shown */
    private static JButton showButton(final GraphPanel panel) {
        return all(panel, JButton.class).stream()
                .filter(button -> String.valueOf(button.getText()).startsWith("Show")).findFirst().get();
    }

    private static <T> List<T> all(final Container root, final Class<T> type) {
        final List<T> found = new ArrayList<>();
        for(final Component component : root.getComponents()) {
            if(type.isInstance(component)) {
                found.add(type.cast(component));
            }
            if(component instanceof Container) {
                found.addAll(all((Container)component, type));
            }
        }
        return found;
    }

    /** @return the number of possible matches once they are found */
    private static int matches(final GraphPanel panel) throws Exception {
        final int[] count = {-1};
        for(int i=0; i<200 && count[0]<0; ++i) {
            Thread.sleep(20);
            SwingUtilities.invokeAndWait(() -> count[0] = panel.getPossibleMatchCount());
        }
        return count[0];
    }
}
