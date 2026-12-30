package ahnung.graph;

import ahnung.evidence.Describer;
import ahnung.evidence.Document;
import ahnung.evidence.Evidence;
import ahnung.evidence.Instance;
import ahnung.evidence.Page;
import ahnung.evidence.Reference;
import ahnung.evidence.Snippet;
import ahnung.schema.Schema;
import ahnung.schema.SchemaException;
import betterswing.blobs.ImmutableFileBlob;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import static ahnung.evidence.Titles.document;
import static org.junit.Assert.*;



public class MergerTest {

    private static final List<Decision> NONE = Collections.<Decision>emptyList();

    private static final Schema SCHEMA;
    static {
        try {
            SCHEMA = Schema.parse(
                    "type Location { Text name }\n"
                    + "type Event { Text timestamp, Location location }\n"
                    + "type Person { Text forename, Text surname,"
                    + " Event birth, Event death, Person father }\n"
                    + "type Marriage { Person husband, Person wife }");
        } catch(final SchemaException ex) {
            throw new IllegalStateException(ex);
        }
    }



    private static Instance object(final int id, final String type,
                                   final Object... attributesAndValues) {
        final Map<String, Object> values = new LinkedHashMap<>();
        for(int i=0; i<attributesAndValues.length; i+=2) {
            values.put((String)attributesAndValues[i], attributesAndValues[i+1]);
        }
        return new Instance(id, type, values);
    }

    private static Reference ref(final int id) {
        return new Reference(id);
    }

    private static Page evidence(final String name, final Instance... instances) {
        return new Page(new ImmutableFileBlob(name + ".jpg", new byte[0])).withId(name)
                .withSnippet(new Snippet(Arrays.asList(instances)));
    }

    private static KnowledgeGraph merge(final Collection<Decision> decisions,
                                        final Evidence... evidence) {
        return Merger.merge(SCHEMA, Arrays.asList(evidence), decisions);
    }

    private static KnowledgeGraph merge(final Evidence... evidence) {
        return merge(Collections.<Decision>emptyList(), evidence);
    }

    private static List<Entity> of(final KnowledgeGraph graph, final String type) {
        final List<Entity> result = new ArrayList<>();
        for(final Entity entity : graph.getEntities()) {
            if(entity.getType().equals(type)) {
                result.add(entity);
            }
        }
        return result;
    }

    private static Entity entity(final KnowledgeGraph graph, final String evidenceId, final int id) {
        return graph.getEntity(new InstanceKey(evidenceId, id));
    }

    private static String date(final int year, final int month, final int day) {
        return year + "-" + month + "-" + day;
    }



    @Test
    public void sameLocationsAreMerged() {
        final KnowledgeGraph graph = merge(
                evidence("a", object(1, "Location", "name", "Graz")),
                evidence("b", object(1, "Location", "name", " graz ")),
                evidence("c", object(1, "Location", "name", "Wien")));
        assertEquals(2, graph.getEntities().size());
        assertSame(entity(graph, "a", 1), entity(graph, "b", 1));
        assertEquals(2, entity(graph, "a", 1).getMembers().size());
        assertEquals(2, entity(graph, "a", 1).getValues(0).get(0).getPages().size());
    }

    @Test
    public void eventsSharingAMergedLocation() {
        final KnowledgeGraph graph = merge(
                evidence("a", object(1, "Event", "timestamp", date(2000, 1, 1), "location", ref(2)),
                              object(2, "Location", "name", "Graz")),
                evidence("b", object(1, "Event", "timestamp", date(1950, 5, 5), "location", ref(2)),
                              object(2, "Location", "name", "Graz")));
        assertEquals(1, of(graph, "Location").size());
        assertEquals(2, of(graph, "Event").size());
        final Entity location = of(graph, "Location").get(0);
        for(final Entity event : of(graph, "Event")) {
            assertSame(location, event.getReference(1));
        }
    }

    @Test
    public void partialPersonIsMergedIntoTheComplete() {
        final KnowledgeGraph graph = merge(
                evidence("certificate",
                        object(1, "Person", "forename", "Paul", "surname", "Huber", "birth", ref(2)),
                        object(2, "Event", "timestamp", date(2000, 1, 1), "location", ref(3)),
                        object(3, "Location", "name", "Graz")),
                evidence("mention", object(1, "Person", "forename", "Paul", "surname", "Huber")));
        final List<Entity> persons = of(graph, "Person");
        assertEquals(1, persons.size());
        assertEquals(2, persons.get(0).getMembers().size());
        assertNotNull(persons.get(0).getReference(2));
        assertEquals(date(2000, 1, 1), persons.get(0).getReference(2).getValues(0).get(0).getValue());
    }

    @Test
    public void transitiveCompletion() {
        final KnowledgeGraph graph = merge(
                evidence("birth",
                        object(1, "Person", "forename", "Paul", "surname", "Huber", "birth", ref(2)),
                        object(2, "Event", "timestamp", date(1900, 1, 1))),
                evidence("death",
                        object(1, "Person", "forename", "Paul", "surname", "Huber", "death", ref(2)),
                        object(2, "Event", "timestamp", date(1980, 1, 1))),
                evidence("mention", object(1, "Person", "surname", "Huber", "forename", "paul")));
        final List<Entity> persons = of(graph, "Person");
        assertEquals(1, persons.size());
        assertEquals(3, persons.get(0).getMembers().size());
        assertNotNull(persons.get(0).getReference(2));
        assertNotNull(persons.get(0).getReference(3));
        assertFalse(persons.get(0).hasConflict());
    }

    @Test
    public void conflictingNamesAreNotMerged() {
        final KnowledgeGraph graph = merge(
                evidence("a", object(1, "Person", "forename", "Paul", "surname", "Huber")),
                evidence("b", object(1, "Person", "forename", "Maria", "surname", "Huber")));
        assertEquals(2, of(graph, "Person").size());
    }

    @Test
    public void emptyStringIsAValueButNoAgreement() {
        final KnowledgeGraph graph = merge(
                evidence("a", object(1, "Person", "forename", "")),
                evidence("b", object(1, "Person", "forename", "")),
                evidence("c", object(1, "Person", "forename", "", "surname", "Huber")),
                evidence("d", object(1, "Person", "forename", "Paul", "surname", "Huber")));
        assertEquals(4, of(graph, "Person").size());
    }

    @Test
    public void ambiguousPartialPersonStaysApart() {
        final KnowledgeGraph graph = merge(
                evidence("paul", object(1, "Person", "forename", "Paul", "surname", "Huber")),
                evidence("maria", object(1, "Person", "forename", "Maria", "surname", "Huber")),
                evidence("huber", object(1, "Person", "surname", "Huber")));
        assertEquals(3, of(graph, "Person").size());
    }

    @Test
    public void unambiguousPartialPersonWithDuplicates() {
        final KnowledgeGraph graph = merge(
                evidence("paul1", object(1, "Person", "forename", "Paul", "surname", "Huber")),
                evidence("paul2", object(1, "Person", "forename", "Paul", "surname", "Huber")),
                evidence("huber", object(1, "Person", "surname", "Huber")));
        assertEquals(1, of(graph, "Person").size());
    }

    @Test
    public void instancesOfOneEvidenceAreNeverMerged() {
        final KnowledgeGraph graph = merge(
                evidence("baptism",
                        object(1, "Person", "forename", "Johann", "surname", "Huber"),
                        object(2, "Person", "forename", "Johann", "surname", "Huber")));
        assertEquals(2, of(graph, "Person").size());
    }

    @Test
    public void fatherAndSonOfTheSameName() {
        final KnowledgeGraph graph = merge(
                evidence("son",
                        object(1, "Person", "forename", "Johann", "surname", "Huber",
                                "birth", ref(3), "father", ref(2)),
                        object(2, "Person", "forename", "Johann", "surname", "Huber"),
                        object(3, "Event", "timestamp", date(1850, 3, 1))),
                evidence("father",
                        object(1, "Person", "forename", "Johann", "surname", "Huber", "birth", ref(2)),
                        object(2, "Event", "timestamp", date(1820, 5, 5))));
        assertEquals(2, of(graph, "Person").size());
        final Entity son = entity(graph, "son", 1);
        final Entity father = entity(graph, "son", 2);
        assertSame(father, entity(graph, "father", 1));
        assertSame(father, son.getReference(4));
        assertEquals(date(1820, 5, 5), father.getReference(2).getValues(0).get(0).getValue());
    }

    @Test
    public void mergingPersonsMergesTheirBirths() {
        final KnowledgeGraph graph = merge(
                evidence("a",
                        object(1, "Person", "forename", "Paul", "surname", "Huber", "birth", ref(2)),
                        object(2, "Event", "timestamp", date(2000, 1, 1))),
                evidence("b",
                        object(1, "Person", "forename", "Paul", "surname", "Huber", "birth", ref(2)),
                        object(2, "Event", "location", ref(3)),
                        object(3, "Location", "name", "Graz")));
        assertEquals(1, of(graph, "Person").size());
        final List<Entity> events = of(graph, "Event");
        assertEquals(1, events.size());
        assertEquals(date(2000, 1, 1), events.get(0).getValues(0).get(0).getValue());
        assertNotNull(events.get(0).getReference(1));
    }

    @Test
    public void conflictingBirthsKeepPersonsApart() {
        final KnowledgeGraph graph = merge(
                evidence("a",
                        object(1, "Person", "forename", "Paul", "surname", "Huber", "birth", ref(2)),
                        object(2, "Event", "timestamp", date(2000, 1, 1))),
                evidence("b",
                        object(1, "Person", "forename", "Paul", "surname", "Huber", "birth", ref(2)),
                        object(2, "Event", "timestamp", date(1950, 5, 5))));
        assertEquals(2, of(graph, "Person").size());
        assertEquals(2, of(graph, "Event").size());
    }

    @Test
    public void typesWithoutTextsMergeOnlyByPropagation() {
        final KnowledgeGraph graph = merge(
                evidence("a",
                        object(1, "Marriage", "husband", ref(2)),
                        object(2, "Person", "forename", "Paul", "surname", "Huber")),
                evidence("b",
                        object(1, "Marriage", "husband", ref(2)),
                        object(2, "Person", "forename", "Paul", "surname", "Huber")));
        assertEquals(1, of(graph, "Person").size());
        assertEquals(2, of(graph, "Marriage").size());
        assertSame(of(graph, "Person").get(0), of(graph, "Marriage").get(0).getReference(0));
    }

    @Test
    public void distinctDecisionKeepsApart() {
        final KnowledgeGraph graph = merge(
                Collections.singletonList(new Decision(Decision.Kind.DISTINCT,
                        new InstanceKey("a", 1), new InstanceKey("b", 1))),
                evidence("a", object(1, "Person", "forename", "Paul", "surname", "Huber")),
                evidence("b", object(1, "Person", "forename", "Paul", "surname", "Huber")));
        assertEquals(2, of(graph, "Person").size());
    }

    @Test
    public void distinctBirthsKeepPersonsApart() {
        final KnowledgeGraph graph = merge(
                Collections.singletonList(new Decision(Decision.Kind.DISTINCT,
                        new InstanceKey("a", 2), new InstanceKey("b", 2))),
                evidence("a",
                        object(1, "Person", "forename", "Paul", "birth", ref(2)),
                        object(2, "Event")),
                evidence("b",
                        object(1, "Person", "forename", "Paul", "birth", ref(2)),
                        object(2, "Event")));
        assertEquals(2, of(graph, "Person").size());
    }

    @Test
    public void sameDecisionKeepsConflictsAndPropagates() {
        final KnowledgeGraph graph = merge(
                Collections.singletonList(new Decision(Decision.Kind.SAME,
                        new InstanceKey("a", 1), new InstanceKey("b", 1))),
                evidence("a",
                        object(1, "Person", "forename", "Hans", "surname", "Huber", "birth", ref(2)),
                        object(2, "Event", "timestamp", date(1850, 1, 1))),
                evidence("b",
                        object(1, "Person", "forename", "Johann", "surname", "Huber", "birth", ref(2)),
                        object(2, "Event", "timestamp", date(1851, 1, 1))));
        final List<Entity> persons = of(graph, "Person");
        assertEquals(1, persons.size());
        assertTrue(persons.get(0).hasConflict(0));
        assertEquals("Hans|Johann Huber", persons.get(0).getLabel());
        assertEquals(1, of(graph, "Event").size());
        assertTrue(of(graph, "Event").get(0).hasConflict(0));
    }

    @Test
    public void sameDecisionRespectsDistinctParts() {
        final KnowledgeGraph graph = merge(
                Arrays.asList(
                        new Decision(Decision.Kind.SAME, new InstanceKey("a", 1), new InstanceKey("b", 1)),
                        new Decision(Decision.Kind.DISTINCT, new InstanceKey("a", 2), new InstanceKey("b", 2))),
                evidence("a",
                        object(1, "Person", "forename", "Hans", "birth", ref(2)),
                        object(2, "Event", "timestamp", date(1850, 1, 1))),
                evidence("b",
                        object(1, "Person", "forename", "Johann", "birth", ref(2)),
                        object(2, "Event", "timestamp", date(1851, 1, 1))));
        final List<Entity> persons = of(graph, "Person");
        assertEquals(1, persons.size());
        assertEquals(2, of(graph, "Event").size());
        assertEquals(2, persons.get(0).getReferences(2).size());
        assertTrue(persons.get(0).hasConflict(2));
    }

    @Test
    public void conflictedGroupStillAbsorbsAgreeingEvidence() {
        final KnowledgeGraph graph = merge(
                Collections.singletonList(new Decision(Decision.Kind.SAME,
                        new InstanceKey("a", 1), new InstanceKey("b", 1))),
                evidence("a", object(1, "Person", "forename", "Hans", "surname", "Huber")),
                evidence("b", object(1, "Person", "forename", "Johann", "surname", "Huber")),
                evidence("c", object(1, "Person", "forename", "Johann", "surname", "Huber")),
                evidence("d", object(1, "Person", "forename", "Josef", "surname", "Huber")));
        assertEquals(2, of(graph, "Person").size());
        assertEquals(3, entity(graph, "a", 1).getMembers().size());
    }

    @Test
    public void danglingAndCrossClassDecisionsAreIgnored() {
        final KnowledgeGraph graph = merge(
                Arrays.asList(
                        new Decision(Decision.Kind.SAME, new InstanceKey("x", 1), new InstanceKey("a", 1)),
                        new Decision(Decision.Kind.SAME, new InstanceKey("a", 1), new InstanceKey("a", 2))),
                evidence("a",
                        object(1, "Person", "forename", "Paul"),
                        object(2, "Location", "name", "Paul"),
                        object(3, "Ghost", "name", "Paul")));
        assertEquals(3, graph.getEntities().size());
        assertEquals(3, graph.getInstanceCount());
    }

    @Test
    public void classesWithoutTemplateMerge() {
        final KnowledgeGraph graph = merge(
                evidence("a", object(1, "Occupation", "title", "Weber")),
                evidence("b", object(1, "Occupation", "title", "weber ", "guild", "Graz")),
                evidence("c", object(1, "Occupation", "title", "Bäcker")));
        final List<Entity> occupations = of(graph, "Occupation");
        assertEquals(2, occupations.size());
        final Entity weaver = entity(graph, "a", 1);
        assertSame(weaver, entity(graph, "b", 1));
        assertEquals(Arrays.asList("title", "guild"), weaver.getAttributes());
        assertEquals("Weber Graz", weaver.getLabel());
        assertEquals(Collections.singletonList("title"), entity(graph, "c", 1).getAttributes());
    }

    @Test
    public void attributesBesidesTheTemplateCount() {
        final KnowledgeGraph graph = merge(
                evidence("a", object(1, "Person", "forename", "Paul", "surname", "Huber", "religion", "rk")),
                evidence("b", object(1, "Person", "forename", "Paul", "surname", "Huber", "religion", "ev")),
                evidence("c", object(1, "Person", "surname", "Huber", "religion", "rk")));
        assertEquals("different religions keep them apart", 2, of(graph, "Person").size());
        final Entity paul = entity(graph, "a", 1);
        assertSame(paul, entity(graph, "c", 1));
        assertEquals("template first, then the others",
                Arrays.asList("forename", "surname", "birth", "death", "father", "religion"),
                paul.getAttributes());
        assertEquals("rk", paul.getValues("religion").get(0).getValue());
        assertTrue(paul.getValues("occupation").isEmpty());
    }

    @Test
    public void referencesBesidesTheTemplatePropagate() {
        final KnowledgeGraph graph = merge(
                evidence("a",
                        object(1, "Person", "forename", "Paul", "surname", "Huber", "godfather", ref(2)),
                        object(2, "Person", "forename", "Josef", "surname", "Gruber")),
                evidence("b",
                        object(1, "Person", "forename", "Paul", "surname", "Huber", "godfather", ref(2)),
                        object(2, "Person", "surname", "Gruber", "occupation", ref(3)),
                        object(3, "Occupation", "title", "Weber")));
        assertEquals(2, of(graph, "Person").size());
        final Entity paul = entity(graph, "a", 1), godfather = paul.getReference(paul.indexOf("godfather"));
        assertSame(entity(graph, "a", 2), godfather);
        assertSame(entity(graph, "b", 2), godfather);
        assertSame(of(graph, "Occupation").get(0), godfather.getReference(godfather.indexOf("occupation")));
    }

    @Test
    public void typesMayDifferFromTheTemplate() {
        final KnowledgeGraph graph = merge(
                evidence("a", object(1, "Event", "timestamp", "um 1850")),
                evidence("b", object(1, "Event", "timestamp", "Um 1850")),
                evidence("c", object(1, "Event", "timestamp", ref(2)), object(2, "Date", "year", "1850")));
        assertEquals(2, of(graph, "Event").size());
        assertSame(entity(graph, "a", 1), entity(graph, "b", 1));
    }

    @Test
    public void labelOfObjectsBesidesTheTemplates() {
        final Page baptism = evidence("baptism",
                object(1, "Person", "religion", "rk", "forename", "Paul", "occupation", ref(2)),
                object(2, "Occupation", "title", "Weber"));
        assertEquals("#1 Person: Paul rk",
                Describer.summary(SCHEMA, baptism.getSnippet().getInstance(1), baptism.getSnippet()::getInstance));
        assertEquals("#2 Occupation: Weber",
                Describer.summary(SCHEMA, baptism.getSnippet().getInstance(2), baptism.getSnippet()::getInstance));
    }

    /** One of each isn't enough: the group of both fits neither of the others unambiguously. */
    @Test
    public void allObjectsOfMergedEntitiesStayTogether() {
        final Page[] evidence = {
            evidence("a", object(1, "Person", "forename", "Hans", "surname", "Huber")),
            evidence("b", object(1, "Person", "forename", "Hans", "surname", "Huber")),
            evidence("c", object(1, "Person", "forename", "Johann", "surname", "Huber")),
            evidence("d", object(1, "Person", "forename", "Johann", "surname", "Huber"))};
        final KnowledgeGraph before = merge(evidence);
        assertEquals(2, before.getEntities().size());
        final List<InstanceKey> keys = new ArrayList<>();
        for(final Entity entity : before.getEntities()) {
            for(final Member member : entity.getMembers()) {
                keys.add(member.getKey());
            }
        }
        final KnowledgeGraph merged = merge(Decisions.same(keys, null, NONE), evidence);
        assertEquals(1, merged.getEntities().size());
        assertEquals(4, merged.getEntities().get(0).getMembers().size());
    }

    @Test
    public void separatingOneKeepsTheOthersTogether() {
        final Page[] evidence = {
            evidence("a", object(1, "Person", "forename", "Hans", "surname", "Huber")),
            evidence("b", object(1, "Person", "forename", "Johann", "surname", "Huber")),
            evidence("c", object(1, "Person", "forename", "Josef", "surname", "Huber"))};
        final InstanceKey a = new InstanceKey("a", 1);
        final List<Decision> same = Decisions.same(Arrays.asList(a, new InstanceKey("b", 1), new InstanceKey("c", 1)),
                "written together", NONE);
        final Entity all = entity(merge(same, evidence), "a", 1);
        assertEquals(3, all.getMembers().size());
        for(final Link link : all.getLinks()) {
            assertEquals("written together", link.getNote());
        }

        final List<Decision> decisions = new ArrayList<>(
                Decisions.separate(all, Collections.singleton(a), "another one", same));
        assertEquals(3, decisions.size());
        for(final Decision decision : decisions) { //the others keep the note they had by way of the first
            assertEquals(decision.getKind()==Decision.Kind.SAME ? "written together" : "another one",
                    decision.getNote());
        }
        for(final Decision old : same) { //as the project replaces them
            if(decisions.stream().noneMatch(old::isAboutSamePair)) {
                decisions.add(old);
            }
        }
        final KnowledgeGraph graph = merge(decisions, evidence);
        assertNotSame(entity(graph, "a", 1), entity(graph, "b", 1));
        assertSame(entity(graph, "b", 1), entity(graph, "c", 1));

        //merged automatically: nothing more than what was chosen
        final Entity automatic = entity(merge(evidence[0],
                evidence("e", object(1, "Person", "forename", "Hans", "surname", "Huber"))), "a", 1);
        assertEquals(1, Decisions.separate(automatic, Collections.singleton(a), null,
                Collections.<Decision>emptyList()).size());
    }

    @Test
    public void whatIsSeparatedTogetherStaysTogether() {
        final Page[] evidence = {evidence("a", object(1, "Person", "forename", "Hans")),
            evidence("b", object(1, "Person", "forename", "Johann")),
            evidence("c", object(1, "Person", "forename", "Josef")),
            evidence("d", object(1, "Person", "forename", "Sepp"))};
        final InstanceKey a = new InstanceKey("a", 1), b = new InstanceKey("b", 1),
                c = new InstanceKey("c", 1), d = new InstanceKey("d", 1);
        final List<Decision> decisions = new ArrayList<>(Decisions.same(Arrays.asList(a, b, c, d), null, NONE));
        final List<Decision> added = Decisions.separate(entity(merge(decisions, evidence), "a", 1),
                new LinkedHashSet<>(Arrays.asList(c, d)), null, decisions);
        decisions.removeIf(old -> added.stream().anyMatch(old::isAboutSamePair)); //as the project replaces them
        decisions.addAll(added);
        final KnowledgeGraph graph = merge(decisions, evidence);
        assertEquals(2, graph.getEntities().size());
        assertSame(entity(graph, "a", 1), entity(graph, "b", 1));
        assertSame(entity(graph, "c", 1), entity(graph, "d", 1));
    }

    /** Declaring the sons the same makes their fathers the same: not if one is known to differ. */
    @Test
    public void theOrderOfDecisionsDoesNotMatter() {
        final Page[] evidence = {
            evidence("a", object(1, "Person", "forename", "Paul", "father", ref(2)),
                    object(2, "Person", "forename", "Johann", "surname", "Huber")),
            evidence("b", object(1, "Person", "forename", "Paulus", "father", ref(2)),
                    object(2, "Person", "forename", "Johannes", "surname", "Hueber")),
            evidence("c", object(1, "Person", "forename", "Johanes", "surname", "Hueber"))};
        final InstanceKey johann = new InstanceKey("a", 2), johannes = new InstanceKey("b", 2),
                johanes = new InstanceKey("c", 1);
        final Decision[] decisions = {new Decision(Decision.Kind.DISTINCT, johannes, johanes),
            new Decision(Decision.Kind.SAME, johann, johanes),
            new Decision(Decision.Kind.SAME, new InstanceKey("a", 1), new InstanceKey("b", 1))};
        for(final int[] order : new int[][]{{0, 1, 2}, {0, 2, 1}, {1, 0, 2}, {1, 2, 0}, {2, 0, 1}, {2, 1, 0}}) {
            final KnowledgeGraph graph = merge(Arrays.asList(
                    decisions[order[0]], decisions[order[1]], decisions[order[2]]), evidence);
            assertSame(entity(graph, "a", 1), entity(graph, "b", 1));
            assertSame(entity(graph, "a", 2), entity(graph, "c", 1));
            assertNotSame(entity(graph, "a", 2), entity(graph, "b", 2));
        }
    }

    @Test
    public void separatingTellsWhatIsTakenBack() {
        final Page[] evidence = {evidence("a", object(1, "Person", "surname", "Huber")),
            evidence("b", object(1, "Person", "surname", "Huber")), evidence("c", object(1, "Person", "surname", "Moser"))};
        final InstanceKey a = new InstanceKey("a", 1), c = new InstanceKey("c", 1);
        assertFalse(texts(new SeparatePanel(SCHEMA, entity(merge(evidence), "a", 1))).contains("You decided before"));
        final String without = texts(new SeparatePanel(SCHEMA, entity(merge(
                Decisions.same(Arrays.asList(a, c), null, NONE), evidence), "a", 1)));
        assertTrue(without, without.contains("for those you separate.</html>"));
        final String with = texts(new SeparatePanel(SCHEMA, entity(merge(
                Decisions.same(Arrays.asList(a, c), "his second name", NONE), evidence), "a", 1)));
        assertTrue(with, with.contains("for those you separate:<br>• his second name"));
    }

    private static String texts(final java.awt.Container container) {
        final StringBuilder texts = new StringBuilder();
        for(final java.awt.Component component : container.getComponents()) {
            if(component instanceof javax.swing.JLabel) {
                texts.append(((javax.swing.JLabel)component).getText()).append('\n');
            } else if(component instanceof java.awt.Container) {
                texts.append(texts((java.awt.Container)component));
            }
        }
        return texts.toString();
    }

    @Test
    public void earlierDecisionsKeepTheirNote() {
        final InstanceKey a = new InstanceKey("a", 1), b = new InstanceKey("b", 1), c = new InstanceKey("c", 1);
        final List<Decision> first = Decisions.same(Arrays.asList(a, b), "same house", NONE);
        final List<Decision> second = Decisions.same(Arrays.asList(a, b, c), "same trade", first);
        assertEquals(Arrays.asList(new Decision(Decision.Kind.SAME, a, b, "same house"),
                new Decision(Decision.Kind.SAME, a, c, "same trade")), second);
        assertNull(Decisions.same(Arrays.asList(a, b), null, NONE).get(0).getNote());
    }

    @Test
    public void sameDecisionKeepsReferencesOfDifferentTypes() {
        final Page a = evidence("a", object(1, "Person", "forename", "Hans", "home", ref(2)),
                object(2, "Location", "name", "Graz"));
        final Page b = evidence("b", object(1, "Person", "forename", "Johann", "home", ref(2)),
                object(2, "Residence", "name", "Graz"));
        final KnowledgeGraph graph = merge(
                Decisions.same(Arrays.asList(new InstanceKey("a", 1), new InstanceKey("b", 1)), null, NONE), a, b);
        final Entity person = entity(graph, "a", 1);
        assertSame(person, entity(graph, "b", 1));
        final int home = person.indexOf("home");
        assertTrue(person.hasConflict(home));
        assertEquals(2, person.getReferences(home).size());
        assertEquals(Arrays.asList(a), person.getReferencePages(home, entity(graph, "a", 2)));
        assertEquals(Arrays.asList(b), person.getReferencePages(home, entity(graph, "b", 2)));
    }

    @Test
    public void whatDoesntIdentifyMergesNothingButContradicts() throws SchemaException {
        final Schema schema = Schema.parse("type Person { Text name, Text~ religion }");
        final Page rk = evidence("a", object(1, "Person", "religion", "rk"));
        assertEquals(2, Merger.merge(schema, Arrays.asList(rk, evidence("b", object(1, "Person", "religion", "rk"))),
                Collections.<Decision>emptyList()).getEntities().size());

        final Page paul = evidence("c", object(1, "Person", "name", "Paul", "religion", "rk"));
        assertEquals(1, Merger.merge(schema, Arrays.asList(paul,
                evidence("d", object(1, "Person", "name", "Paul", "religion", "RK"))),
                Collections.<Decision>emptyList()).getEntities().size());
        assertEquals(2, Merger.merge(schema, Arrays.asList(paul,
                evidence("d", object(1, "Person", "name", "Paul", "religion", "ev"))),
                Collections.<Decision>emptyList()).getEntities().size());
    }

    private static Page wedding(final String name, final Object timestamp,
                                    final String bride, final String brideSurname) {
        return evidence(name, object(1, "Marriage", "event", ref(2), "groom", ref(3), "bride", ref(4)),
                object(2, "Event", "timestamp", timestamp),
                object(3, "Person", "forename", "Paul", "surname", "Huber"),
                object(4, "Person", "forename", bride, "surname", brideSurname));
    }

    /** Two marriages of the same groom are one, and so their brides, unless something contradicts. */
    @Test
    public void referencesIdentifyIfMarked() throws SchemaException {
        final String types = "type Event { Text timestamp } type Person { Text forename, Text surname, Person father }"
                + " type Marriage { Event event, Person= groom, Person bride }";
        final Schema schema = Schema.parse(types), without = Schema.parse(types.replace("=", ""));
        final Page first = wedding("a", date(1845, 5, 12), "Theresia", null);
        final Page same = wedding("b", null, null, "Moser");
        final KnowledgeGraph graph = Merger.merge(schema, Arrays.asList(first, same), NONE);
        assertEquals(1, of(graph, "Marriage").size());
        assertEquals(2, of(graph, "Person").size());
        assertEquals("Theresia Moser", entity(graph, "a", 4).getLabel());
        final Link link = of(graph, "Marriage").get(0).getLinks().get(0);
        assertEquals(Link.Reason.VALUES, link.getReason());
        assertEquals("not the bride: they are the same only because of it",
                Collections.singletonList("groom"), link.getAttributes());
        assertEquals(new InstanceKey("a", 3), link.getFirst().getTarget("groom"));
        assertEquals(2, of(Merger.merge(without, Arrays.asList(first, same), NONE), "Marriage").size());

        //another date or bride: he married twice
        for(final Evidence second : new Page[]{wedding("b", date(1860, 1, 1), null, "Moser"),
                wedding("b", null, "Anna", "Moser")}) {
            final KnowledgeGraph twice = Merger.merge(schema, Arrays.asList(first, second), NONE);
            assertEquals(2, of(twice, "Marriage").size());
            assertEquals("the groom is the same", 3, of(twice, "Person").size());
            //which one a third evidence means is for the user to decide
            assertEquals(3, of(Merger.merge(schema, Arrays.asList(first, second, wedding("c", null, null, null)), NONE),
                    "Marriage").size());
        }

        //nearly the same bride
        final List<PossibleMatch> matches = Merger.merge(schema, Arrays.asList(
                wedding("a", null, "Theresia", "Moser"), wedding("b", null, "Theresia", "Mooser")), NONE)
                .getPossibleMatches();
        assertTrue(matches.toString(), matches.stream().anyMatch(match -> match.getFirst().getType().equals("Marriage")));

        //sharing a father says nothing
        assertEquals(3, of(Merger.merge(schema, Arrays.asList(
                evidence("a", object(1, "Person", "father", ref(2)), object(2, "Person", "surname", "Huber")),
                evidence("b", object(1, "Person", "father", ref(2)), object(2, "Person", "surname", "Huber"))), NONE),
                "Person").size());
    }

    @Test
    public void notesAreNeverCompared() {
        final KnowledgeGraph graph = merge(
                evidence("a", object(1, "Person", "surname", "Huber").withNote("illegible corner")).withNote("scan"),
                evidence("b", object(1, "Person", "surname", "Huber").withNote("something else")));
        assertEquals(1, graph.getEntities().size());
        assertFalse(graph.getEntities().get(0).hasConflict());
        assertTrue(graph.getEntities().get(0).hasNote());
        assertEquals("agreeing on a note isn't agreeing", 2, merge(
                evidence("a", object(1, "Person", "surname", "Huber").withNote("same")),
                evidence("b", object(1, "Person", "forename", "Paul").withNote("same"))).getEntities().size());
    }

    @Test
    public void linksSayWhyObjectsWereMerged() {
        final KnowledgeGraph graph = merge(Collections.singletonList(new Decision(Decision.Kind.SAME,
                        new InstanceKey("b", 1), new InstanceKey("c", 1))),
                evidence("a", object(1, "Person", "forename", "Paul", "surname", "Huber", "birth", ref(2)),
                        object(2, "Event", "timestamp", date(1820, 1, 2))),
                evidence("b", object(1, "Person", "forename", "Paul", "surname", "Huber", "birth", ref(2)),
                        object(2, "Event", "location", ref(3)), object(3, "Location", "name", "Graz")),
                evidence("c", object(1, "Person", "surname", "Moser")));
        final Entity person = of(graph, "Person").get(0);
        assertEquals(3, person.getMembers().size());
        assertEquals(2, person.getLinks().size());
        final Link decision = person.getLinks().get(0), values = person.getLinks().get(1);
        assertEquals(Link.Reason.DECISION, decision.getReason());
        assertEquals(Link.Reason.VALUES, values.getReason());
        assertNull("without note", decision.getNote());
        assertNull(values.getNote());
        assertEquals(Arrays.asList("forename", "surname"), values.getAttributes());

        final List<Link> births = of(graph, "Event").get(0).getLinks();
        assertEquals(1, births.size());
        assertEquals(Link.Reason.REFERENCE, births.get(0).getReason());
        assertEquals(Collections.singletonList("birth"), births.get(0).getAttributes());
        assertEquals("Person", births.get(0).getReferring().getInstance().getType());
        assertTrue(of(graph, "Location").get(0).getLinks().isEmpty());
    }

    /** Merging is tried first: what was given up leaves no reason. */
    @Test
    public void linksConnectAllObjectsWithoutCircles() {
        final List<Evidence> evidence = new ArrayList<>();
        for(int i=0; i<12; ++i) {
            evidence.add(evidence("e" + i,
                    object(1, "Person", "forename", i%3==0 ? "Paul" : "Anna", "surname", i%2==0 ? "Huber" : "Moser",
                            "birth", ref(2)),
                    object(2, "Event", "timestamp", date(1820 + i%4, 1, 2), "location", ref(3)),
                    object(3, "Location", "name", "Graz")));
        }
        final KnowledgeGraph graph = merge(evidence.toArray(new Page[0]));
        for(final Entity entity : graph.getEntities()) {
            assertEquals(entity.toString(), entity.getMembers().size() - 1, entity.getLinks().size());
            for(final Link link : entity.getLinks()) {
                assertTrue(entity.getMembers().contains(link.getFirst()));
                assertTrue(entity.getMembers().contains(link.getSecond()));
            }
        }
    }

    @Test
    public void numbersAgreeAndContradict() {
        final KnowledgeGraph graph = merge(
                evidence("a", object(1, "House", "number", "12", "floors", "2")),
                evidence("b", object(1, "House", "number", "12")),
                evidence("c", object(1, "House", "number", "012")),
                evidence("d", object(1, "House", "number", "13")));
        assertSame(entity(graph, "a", 1), entity(graph, "b", 1));
        assertSame("leading zeros", entity(graph, "a", 1), entity(graph, "c", 1));
        assertEquals("12 2", entity(graph, "a", 1).getLabel());
        assertNotSame(entity(graph, "a", 1), entity(graph, "d", 1));
        for(final PossibleMatch match : graph.getPossibleMatches()) {
            assertNotSame("house 12 isn't house 13", entity(graph, "d", 1), match.getFirst());
            assertNotSame("house 12 isn't house 13", entity(graph, "d", 1), match.getSecond());
        }

        final KnowledgeGraph contradicting = merge(
                evidence("a", object(1, "House", "number", "12", "floors", "2")),
                evidence("e", object(1, "House", "number", "12", "floors", "3")));
        assertNotSame(entity(contradicting, "a", 1), entity(contradicting, "e", 1));

        final KnowledgeGraph manual = merge(Collections.singletonList(new Decision(Decision.Kind.SAME,
                new InstanceKey("a", 1), new InstanceKey("d", 1))),
                evidence("a", object(1, "House", "number", "12")), evidence("d", object(1, "House", "number", "13")));
        assertTrue(entity(manual, "a", 1).hasConflict());
        assertEquals("12|13", entity(manual, "a", 1).getLabel());
    }

    @Test
    public void possibleMatchesDifferALittle() {
        final Page a = evidence("a", object(1, "Person", "forename", "Paul", "surname", "Huber", "birth", ref(2)),
                object(2, "Event", "timestamp", ref(3)), object(3, "Date", "year", "1820", "month", "3", "day", "12"));
        final Page b = evidence("b", object(1, "Person", "forename", "Paul", "surname", "Hueber", "birth", ref(2)),
                object(2, "Event", "timestamp", ref(3)), object(3, "Date", "year", "1820", "month", "3", "day", "17"));
        final Page c = evidence("c", object(1, "Person", "forename", "Paul", "surname", "Moser"));
        final KnowledgeGraph graph = merge(a, b, c);
        final PossibleMatch match = graph.getPossibleMatches().get(0);
        assertEquals(1, graph.getPossibleMatches().size());
        assertEquals("Paul Huber", match.getFirst().getLabel());
        assertEquals("Paul Hueber", match.getSecond().getLabel());
        assertEquals(Arrays.asList("forename Paul", "birth.timestamp.year 1820", "birth.timestamp.month 3"),
                match.getAgreeing());
        assertEquals(Arrays.asList("surname: Huber / Hueber", "birth.timestamp.day: 12 / 17"),
                match.getDiffering());

        assertTrue("kept apart by hand", merge(Collections.singletonList(new Decision(Decision.Kind.DISTINCT,
                new InstanceKey("a", 1), new InstanceKey("b", 1))), a, b, c).getPossibleMatches().isEmpty());
        assertTrue("in one evidence", merge(evidence("a", object(1, "Person", "forename", "Paul", "surname", "Huber"),
                object(2, "Person", "forename", "Paul", "surname", "Hueber"))).getPossibleMatches().isEmpty());
    }

    private static Page birth(final String name, final Object... date) {
        return evidence(name, object(1, "Person", "forename", "Paul", "surname", "Huber", "birth", ref(2)),
                object(2, "Event", "timestamp", ref(3)), object(3, "Date", date));
    }

    /** What isn't stated contradicts nothing: a year is a date too. */
    @Test
    public void datesOfAnyPrecisionFit() throws SchemaException {
        final Schema schema = Schema.parse("type Person { Text forename, Text surname, Event birth }"
                + " type Event { Date timestamp } type Date { Text~ year, Text~ month, Text~ day, Text~ hour }");
        final Page exact = birth("a", "year", "1933", "month", "7", "day", "31", "hour", "5");
        final Page day = birth("b", "year", "1933", "month", "07", "day", "31"), year = birth("c", "year", "1933");
        final KnowledgeGraph graph = Merger.merge(schema, Arrays.asList(year, exact, day), NONE);
        assertEquals("a person, a birth and its date", 3, graph.getEntities().size());
        assertEquals("1933 7 31 5", of(graph, "Date").get(0).getLabel());
        assertEquals("shown by its date", "1933 7 31 5", of(graph, "Event").get(0).getLabel());
        assertFalse(of(graph, "Date").get(0).hasConflict());

        final KnowledgeGraph other = Merger.merge(schema, Arrays.asList(exact, birth("d", "year", "1950")), NONE);
        assertEquals(2, of(other, "Person").size());
        assertTrue("too different", other.getPossibleMatches().isEmpty());

        //born in the same year or on the same day isn't being born together
        assertEquals(6, Merger.merge(schema, Arrays.asList(exact, evidence("e",
                object(1, "Person", "forename", "Anna", "surname", "Moser", "birth", ref(2)),
                object(2, "Event", "timestamp", ref(3)), object(3, "Date", "year", "1933", "month", "7", "day", "31"))),
                NONE).getEntities().size());
    }

    /** One part of a date may be misread, not more; and alone it's no reason to suggest something. */
    @Test
    public void oneNumberMayBeMisread() {
        final Page first = birth("a", "year", "1820", "month", "3", "day", "12");
        for(final Object[] date : new Object[][]{{"year", "1820", "month", "3", "day", "17"},
                {"year", "1850", "month", "3", "day", "12"}, {"year", "1821"}}) {
            assertEquals(Arrays.toString(date), 1, merge(first, birth("b", date)).getPossibleMatches().size());
        }
        for(final Object[] date : new Object[][]{{"year", "1821", "month", "3", "day", "17"},
                {"year", "1820", "month", "3", "day", "31"}, {"year", "1794"}}) {
            assertTrue(Arrays.toString(date), merge(first, birth("b", date)).getPossibleMatches().isEmpty());
        }
    }

    @Test
    public void whatFitsSeveralIsPossible() {
        final Page[] evidence = new Page[9];
        evidence[0] = evidence("partial", object(1, "Person", "forename", "Paul"));
        final String[] surnames = {"Huber", "Moser", "Weiss", "Schwarz", "Bauer", "Winkler", "Steiner", "Koch"};
        for(int i=1; i<evidence.length; ++i) {
            evidence[i] = evidence("e" + i, object(1, "Person", "forename", "Paul", "surname", surnames[i-1]));
        }
        assertEquals("fits two", 2, merge(Arrays.copyOf(evidence, 3)).getPossibleMatches().size());
        assertTrue("fits any: no help", merge(evidence).getPossibleMatches().isEmpty());
    }

    @Test
    public void similarValues() {
        final Similarity similarity = new Similarity();
        for(final String[] pair : new String[][]{{"huber", "hueber"}, {"schmidt", "schmid"}, {"maier", "mayer"},
                {"müller", "mueller"}, {"st. andrä", "st andrae"}, {"theresia", "teresia"}, {"weiß", "weiss"},
                {"moser", "mosre"}, {"graz", "gratz"}, {"d1", "d1"}}) {
            assertTrue(Arrays.toString(pair), similarity.isSimilar("s:" + pair[0], "s:" + pair[1]));
        }
        for(final String[] pair : new String[][]{{"huber", "moser"}, {"anna", "eva"}, {"haus 12", "haus 13"},
                {"ev", "rk"}, {"paul", ""}}) {
            assertFalse(Arrays.toString(pair), similarity.isSimilar("s:" + pair[0], "s:" + pair[1]));
        }
        for(final String[] pair : new String[][]{{"12", "17"}, {"1820", "1870"}, {"9", "12"}}) {
            assertTrue(Arrays.toString(pair), Similarity.isNearNumber("s:" + pair[0], "s:" + pair[1]));
            assertFalse("too little alone", similarity.isSimilar("s:" + pair[0], "s:" + pair[1]));
        }
        for(final String[] pair : new String[][]{{"12", "31"}, {"1820", "1871"}, {"12", "12a"}, {"1", ""},
                {"1234567890", "1234567891"}}) {
            assertFalse(Arrays.toString(pair), Similarity.isNearNumber("s:" + pair[0], "s:" + pair[1]));
        }
        assertEquals(1, Similarity.distance("ab", "ba"));
        assertEquals(3, Similarity.distance("", "abc"));
    }

    /** Two pages of a register may name the same parents: they are one, unlike two objects of a page. */
    @Test
    public void pagesOfADocumentAreMergedLikeOthers() {
        final Page first = evidence("p1", object(1, "Location", "name", "Graz"), object(2, "Location", "name", "Wien"));
        final Page second = evidence("p2", object(1, "Location", "name", "Graz"));
        final Document book = document("book", Arrays.asList(evidence("cover"), first, second));
        final Page photograph = evidence("a", object(1, "Location", "name", "Graz"));
        final KnowledgeGraph graph = merge(photograph, book);
        assertEquals("as listed", 2, graph.getEvidenceCount());
        assertEquals(4, graph.getInstanceCount());
        assertEquals(2, graph.getEntities().size());

        final Entity graz = entity(graph, "a", 1);
        assertSame(graz, entity(graph, "p2", 1));
        assertSame(graz, entity(graph, "p1", 1));
        assertEquals(Arrays.asList(photograph, book), graz.getEvidence());
        assertEquals(Arrays.asList(photograph, first, second), graz.getPages());
        assertEquals(Arrays.asList(photograph, first, second), graz.getValues(0).get(0).getPages());
        assertEquals("a.jpg", graz.getMembers().get(0).getPageName());
        assertEquals("book › p2.jpg #1", graz.getMembers().get(2).toString());
        final Page hostile = ahnung.evidence.Titles.named(photograph, "<html><img src=\"http://localhost:1/a.png\">");
        assertTrue("menu items show it as it is", new Member(hostile, hostile, hostile.getSnippet().getInstance(1))
                .describeWithPage(SCHEMA).startsWith(" <html>"));

        final Page twice = evidence("p3", object(1, "Location", "name", "Linz"), object(2, "Location", "name", "Linz"));
        assertEquals("of the same page", 2, merge(document("book", Arrays.asList(twice, first)))
                .getEntities().stream().filter(entity -> entity.getLabel().equals("Linz")).count());
    }
}
