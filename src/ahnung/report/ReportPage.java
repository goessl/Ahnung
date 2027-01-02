package ahnung.report;

import ahnung.About;
import ahnung.db.Stored;
import ahnung.evidence.Describer;
import ahnung.evidence.Document;
import ahnung.evidence.Evidence;
import ahnung.evidence.Instance;
import ahnung.evidence.Page;
import ahnung.evidence.PageInk;
import ahnung.evidence.Reference;
import ahnung.graph.Decision;
import ahnung.graph.Entity;
import ahnung.graph.InstanceKey;
import ahnung.graph.KnowledgeGraph;
import ahnung.graph.Link;
import ahnung.graph.Member;
import ahnung.graph.Merger;
import ahnung.graph.PossibleMatch;
import ahnung.graph.StatedValue;
import ahnung.ink.Ink;
import ahnung.schema.Schema;
import ahnung.schema.Type;
import java.awt.Color;
import java.awt.Rectangle;
import java.io.IOException;
import java.io.Writer;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static ahnung.evidence.Describer.count;



/**
 * Writes the page of a {@link Report}: valid XML too, so it can be read by
 * programs. Everything stored is counted when it's written.
 */
final class ReportPage {

    private static final String MISSING_TARGET = "<span class=\"conflict\">an object that doesn’t exist</span>";
    /** What created the report, not who found out what is in it. */
    private static final String PROGRAM = "<b>" + text(About.TITLE) + "</b>, a program by " + text(About.AUTHOR)
            + ": <a href=\"" + About.LINK + "\">" + About.PAGE + "</a>";
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private static final String STYLE = "body { font: 15px/1.45 'Segoe UI', 'Helvetica Neue', Arial, sans-serif;"
            + " color: #222; max-width: 60em; margin: 2em auto; padding: 0 1.5em; }\n"
            + "h1 { font-size: 2em; margin-bottom: 0; }\n"
            + "h2 { font-size: 1.5em; margin-top: 2.5em; border-bottom: 2px solid #444; }\n"
            + "h3 { font-size: 1.2em; margin-top: 2em; }\n"
            + "h4 { font-size: 1.05em; margin: 0 0 .3em 0; }\n"
            + "a { color: #1a4f9c; text-decoration: none; }\n"
            + "a:hover { text-decoration: underline; }\n"
            + "table { border-collapse: collapse; margin: .4em 0; }\n"
            + "th, td { text-align: left; vertical-align: top; padding: .15em 1.2em .15em 0; }\n"
            + "th { font-weight: 600; }\n"
            + "td.number, th.number { text-align: right; }\n"
            + "table.lines td, table.lines th { border-bottom: 1px solid #ddd; }\n"
            + "article { margin: 1.2em 0; padding: .6em 0 .4em 1em; border-left: 6px solid #bbb; }\n"
            + "article.object { margin: .8em 0 .8em 0; }\n"
            + "article:target { background: #fff8d8; }\n"
            + "ul { margin: .2em 0 .6em 0; padding-left: 1.4em; }\n"
            + "ul.index { columns: 18em; list-style: none; padding: 0; }\n"
            + ".text { white-space: pre-wrap; overflow-wrap: anywhere; }\n"
            + ".note { white-space: pre-wrap; overflow-wrap: anywhere; font-style: italic; }\n"
            + ".more, .source { color: #666; font-size: .9em; }\n"
            + "a.source { color: #4a6a99; }\n"
            + ".conflict { color: #b00000; }\n"
            + ".check { word-break: break-all; font-family: Consolas, monospace; font-size: .85em; }\n"
            + "footer { margin-top: 3em; padding-top: .8em; border-top: 1px solid #ccc; color: #666; font-size: .9em; }\n"
            + "pre { white-space: pre-wrap; background: #f5f5f5; padding: 1em; }\n"
            + "img { image-orientation: none; }\n" //as Ahnung shows it, ink was marked like that
            + "img.scan { display: block; max-width: 100%; max-height: 60em; border: 1px solid #ccc; }\n"
            + "img.ink { max-height: 4.5em; max-width: 22em; border: 1px solid #ccc; margin: 0 .4em .2em 0; }\n"
            + "@media print { body { max-width: none; margin: 0; padding: 0; font-size: 10pt; }"
            + " a { color: inherit; } h2 { page-break-before: always; } h3, h4 { page-break-after: avoid; }"
            + " tr, img { page-break-inside: avoid; } img.scan { max-height: 22cm; } }\n";

    private final String name;
    private final LocalDateTime created;
    private final Schema schema;
    private final Map<String, Color> colors;
    private final List<Evidence> evidence;
    private final List<Decision> decisions;
    private final KnowledgeGraph graph;
    private final Map<Stored, Integer> stored;
    private final Map<Page, Pictures> pictures;
    private final Numbers numbers;
    private final Writer out;
    private final StringBuilder html = new StringBuilder();

    /** what was written where it's stated, and once more in the entities */
    private final Map<Stored, Integer> written = new EnumMap<>(Stored.class);
    private final Map<Stored, Integer> writtenInEntities = new EnumMap<>(Stored.class);



    /**
     * @param colors of the types' entities, by type name
     * @param stored how many of each kind the database has
     */
    ReportPage(final String name, final LocalDateTime created, final Schema schema, final Map<String, Color> colors,
         final List<Evidence> evidence, final List<Decision> decisions, final KnowledgeGraph graph,
         final Map<Stored, Integer> stored, final Map<Page, Pictures> pictures, final Numbers numbers,
               final Writer out) {
        this.name = name;
        this.created = created;
        this.schema = schema;
        this.colors = colors;
        this.evidence = evidence;
        this.decisions = decisions;
        this.graph = graph;
        this.stored = stored;
        this.pictures = pictures;
        this.numbers = numbers;
        this.out = out;
    }



    /** @return the text for HTML; characters XML can't have are replaced */
    static String text(final String text) {
        final StringBuilder valid = new StringBuilder();
        for(int i=0; i<text.length(); ) {
            final int c = text.codePointAt(i);
            valid.appendCodePoint(c=='\t' || c=='\n' || c=='\r' || c>=0x20 && c<=0xD7FF || c>=0xE000 && c<=0xFFFD
                    || c>=0x10000 ? c : 0xFFFD);
            i += Character.charCount(c);
        }
        return Describer.escape(valid.toString());
    }

    /** @return a value as shown for HTML; an empty text states that there is none */
    private static String value(final String shown) {
        return shown.isEmpty() ? "<span class=\"more\">empty text</span>" : text(shown);
    }

    private static String note(final String note) {
        return "<span class=\"note\">" + text(note) + "</span>";
    }

    private static void tally(final Map<Stored, Integer> counts, final Stored kind) {
        counts.merge(kind, 1, Integer::sum);
    }

    private ReportPage add(final String part) {
        html.append(part);
        return this;
    }

    private void flush() throws IOException {
        out.append(html);
        html.setLength(0);
    }

    private void section(final String anchor, final String title) {
        add("<h2 id=\"").add(anchor).add("\">").add(title).add("</h2>\n");
    }

    /** A list with its title, or that there is nothing. */
    private void list(final String title, final String explanation, final List<String> items) {
        add("<h3>").add(title).add(" (" + items.size() + ")</h3>\n");
        if(items.isEmpty()) {
            add("<p>None.</p>\n");
            return;
        }
        add(explanation.isEmpty() ? "" : "<p class=\"more\">" + explanation + "</p>\n").add("<ul>\n");
        items.forEach(item -> add("<li>").add(item).add("</li>\n"));
        add("</ul>\n");
    }



    void write() throws IOException {
        add("<!DOCTYPE html>\n<html lang=\"en\" xmlns=\"http://www.w3.org/1999/xhtml\">\n<head>\n<meta charset=\"UTF-8\"/>\n")
            .add("<meta name=\"viewport\" content=\"width=device-width\"/>\n")
            .add("<title>").add(text(name)).add(" – report</title>\n<style>\n").add(STYLE).add("</style>\n</head>\n<body>\n");
        writeOverview();
        writeEntities();
        writeOpenQuestions();
        writeDecisions();
        writeEvidence();
        writeSchema();
        writeCompleteness();
        add("<footer>Created with ").add(PROGRAM).add("</footer>\n");
        add("</body>\n</html>\n");
        flush();
    }

    /** @return the kinds of which not as many were written as are stored */
    List<Stored> getMissing() {
        final List<Stored> missing = new ArrayList<>();
        for(final Stored kind : Stored.values()) {
            final int count = stored.getOrDefault(kind, 0);
            if(written.getOrDefault(kind, 0)!=count
                    || isInEntities(kind) && writtenInEntities.getOrDefault(kind, 0)!=count) {
                missing.add(kind);
            }
        }
        return missing;
    }

    private static boolean isInEntities(final Stored kind) {
        switch(kind) {
            case OBJECTS:
            case VALUES:
            case REFERENCES:
            case OBJECT_NOTES:
                return true;
            default:
                return false;
        }
    }



    private void writeOverview() throws IOException {
        int conflicts = 0, documents = 0, pages = 0;
        for(final Evidence e : evidence) {
            documents += e instanceof Document ? 1 : 0;
            pages += e instanceof Document ? e.getPages().size() : 0;
        }
        for(final Entity entity : graph.getEntities()) {
            conflicts += entity.hasConflict() ? 1 : 0;
        }
        add("<h1>").add(text(name)).add("</h1>\n<p class=\"more\">Report of everything in this database, created ")
            .add(TIME.format(created)).add(" with ").add(PROGRAM).add("</p>\n<p>")
            .add(count(evidence.size(), "piece", "pieces")).add(" of evidence")
            .add(documents==0 ? "" : ", " + (documents==evidence.size() ? "" : "among them ")
                    + count(documents, "document", "documents") + " with " + count(pages, "page", "pages") + ",")
            .add(" state ")
            .add(count(graph.getInstanceCount(), "object", "objects")).add(". They describe ")
            .add(count(graph.getEntities().size(), "entity", "entities")).add(conflicts==0 ? ", without conflicts"
                    : ", <span class=\"conflict\">" + conflicts + " with conflicts</span>")
            .add(". ").add(count(decisions.size(), "decision was", "decisions were")).add(" made by hand.</p>\n");

        add("<h3>Contents</h3>\n<ol>\n")
            .add("<li><a href=\"#entities\">Entities</a>: what is known, and which evidence states it</li>\n")
            .add("<li><a href=\"#questions\">Open questions</a>: conflicts, possible matches, gaps</li>\n")
            .add("<li><a href=\"#decisions\">Decisions</a> made by hand</li>\n")
            .add("<li><a href=\"#evidence\">Evidence</a>: the documents and what each of them states</li>\n")
            .add("<li><a href=\"#schema\">Schema</a>: the types and their attributes</li>\n")
            .add("<li><a href=\"#completeness\">Completeness</a>: whether everything was written</li>\n</ol>\n");

        add("<h3>How to read it</h3>\n<ul>\n")
            .add("<li><b>E12</b> is a piece of evidence, <b>E12 #3</b> the object number 3 it states.</li>\n")
            .add("<li><b>E12.4</b> is the fourth page of E12, a document of several pages, <b>E12.4 #3</b> an object "
               + "it states.</li>\n")
            .add("<li><b>Person 7</b> is an entity: the objects of all evidence that are the same.</li>\n")
            .add("<li>Behind every value is the object stating it; the links lead there.</li>\n")
            .add("<li><b>≠</b> is between what contradicts each other.</li>\n</ul>\n");

        add("<h3>How objects become entities</h3>\n<ul>\n")
            .add("<li>Objects are merged if they have the same type, agree on at least one text, and nothing "
               + "contradicts, neither in them nor in what they refer to. Upper and lower case, additional spaces "
               + "and zeros before a number don’t matter.</li>\n")
            .add("<li>Agreeing on what is marked with ~ in the schema isn’t enough. References marked with = "
               + "count too: marriages of the same groom are one, unless something contradicts.</li>\n")
            .add("<li>If two objects are the same, so is what they refer to: two persons who are the same have "
               + "one birth.</li>\n")
            .add("<li>Objects of the same page are never merged, and what would fit two entities contradicting "
               + "each other stays on its own.</li>\n")
            .add("<li>Where merges exclude each other, the evidence listed first counts.</li>\n")
            .add("<li>Decisions made by hand go before all of this. Notes are never compared.</li>\n</ul>\n");
        flush();
    }



    /** @return the style of an entity or object of the type */
    private String border(final String type) {
        final Color color = colors.get(type);
        return color==null ? "" : String.format(" style=\"border-left-color: #%06x\"", color.getRGB() & 0xFFFFFF);
    }

    private void writeEntities() throws IOException {
        section("entities", "1. Entities");
        if(graph.getEntities().isEmpty()) {
            add("<p>None: no evidence states anything yet.</p>\n");
        }
        for(final Map.Entry<String, List<Entity>> entry : numbers.getEntities().entrySet()) {
            add("<h3>").add(text(entry.getKey())).add(" (" + entry.getValue().size() + ")</h3>\n<ul class=\"index\">\n");
            for(final Entity entity : entry.getValue()) {
                add("<li>").add(numbers.link(entity)).add("</li>\n");
            }
            add("</ul>\n");
        }
        flush();

        //which entities refer to which, by whom it's stated
        final Map<Entity, List<String>> referring = new IdentityHashMap<>();
        for(final List<Entity> entities : numbers.getEntities().values()) {
            for(final Entity entity : entities) {
                for(final String attribute : entity.getAttributes()) {
                    for(final Map.Entry<Entity, List<Member>> target : references(entity, attribute).entrySet()) {
                        if(target.getKey() == null) {
                            continue;
                        }
                        referring.computeIfAbsent(target.getKey(), k -> new ArrayList<>()).add(text(attribute)
                                + " of " + numbers.link(entity) + sources(target.getValue()));
                    }
                }
            }
        }
        for(final List<Entity> entities : numbers.getEntities().values()) {
            for(final Entity entity : entities) {
                writeEntity(entity, referring.getOrDefault(entity, Collections.emptyList()));
                flush();
            }
        }
    }

    private void writeEntity(final Entity entity, final List<String> referring) {
        final String label = entity.getLabel();
        add("<article id=\"").add(numbers.anchor(entity)).add("\"").add(border(entity.getType())).add(">\n<h4>")
            .add(text(numbers.of(entity))).add(label.isEmpty() ? "" : ": " + text(label)).add("</h4>\n<p class=\"more\">")
            .add(count(entity.getMembers().size(), "object", "objects")).add(" in ")
            .add(count(entity.getEvidence().size(), "piece", "pieces")).add(" of evidence")
            .add(entity.hasConflict() ? ", <span class=\"conflict\">the evidence conflicts</span>" : "").add(": ");
        String separator = "";
        for(final Member member : entity.getMembers()) {
            add(separator).add(numbers.link(member));
            tally(writtenInEntities, Stored.OBJECTS);
            separator = ", ";
        }
        add("</p>\n");

        final List<String> unknown = new ArrayList<>();
        final StringBuilder rows = new StringBuilder();
        for(int i=0; i<entity.getAttributes().size(); ++i) {
            final String attribute = entity.getAttributes().get(i);
            final List<String> values = statedValues(entity, i, true);
            if(values.isEmpty()) {
                unknown.add(attribute);
            } else {
                rows.append("<tr><th>").append(text(attribute)).append(notInSchema(entity.getType(), attribute))
                    .append("</th><td>").append(String.join(entity.hasConflict(i)
                            ? "<br/><span class=\"conflict\">≠</span> " : "<br/>", values)).append("</td></tr>\n");
            }
        }
        add(rows.length()==0 ? "" : "<table>\n" + rows + "</table>\n");
        writeUnknown(unknown);

        final List<String> notes = new ArrayList<>();
        for(final Member member : entity.getMembers()) {
            if(member.getInstance().getNote() != null) {
                notes.add(note(member.getInstance().getNote()) + sources(Collections.singletonList(member)));
                tally(writtenInEntities, Stored.OBJECT_NOTES);
            }
        }
        writeItems("Notes", notes);
        writeItems("It is", referring);
        final List<String> reasons = new ArrayList<>();
        for(final Link link : entity.getLinks()) {
            reasons.add(why(link));
        }
        writeItems("Why its objects are the same", reasons);
        writeItems("Decisions about it", decisionsAbout(entity));
        add("</article>\n");
    }

    private void writeItems(final String title, final List<String> items) {
        if(!items.isEmpty()) {
            add("<b>").add(title).add("</b>\n<ul>\n");
            items.forEach(item -> add("<li>").add(item).add("</li>\n"));
            add("</ul>\n");
        }
    }

    private void writeUnknown(final List<String> attributes) {
        if(!attributes.isEmpty()) {
            add("<p class=\"more\">Not stated: ").add(text(String.join(", ", attributes))).add("</p>\n");
        }
    }

    private String notInSchema(final String typeName, final String attribute) {
        final Type type = schema.getObjectType(typeName);
        return type==null || type.getAttribute(attribute)!=null ? ""
                : " <span class=\"more\">(not in the schema)</span>";
    }

    /** @return e.g. " (E1 #2, E3 #1)" */
    private String sources(final List<Member> members) {
        final List<String> links = new ArrayList<>();
        for(final Member member : members) {
            links.add(numbers.link(member));
        }
        return " <span class=\"more\">(" + String.join(", ", links) + ")</span>";
    }

    /** @return the entities the attribute refers to, null for objects that don't exist; with the objects stating it */
    private Map<Entity, List<Member>> references(final Entity entity, final String attribute) {
        final Map<Entity, List<Member>> references = new LinkedHashMap<>();
        for(final Member member : entity.getMembers()) {
            final Object value = member.getInstance().get(attribute);
            if(value instanceof Reference) {
                references.computeIfAbsent(graph.getEntity(new InstanceKey(member.getPage().getId(),
                        ((Reference)value).getTarget())), k -> new ArrayList<>()).add(member);
            }
        }
        return references;
    }

    /**
     * @param count whether they are written in the part about the entities, to count them
     * @return what is stated, each with the objects stating it, and how if it's written differently there
     */
    private List<String> statedValues(final Entity entity, final int index, final boolean count) {
        final String attribute = entity.getAttributes().get(index);
        final boolean conflict = entity.hasConflict(index);
        final List<String> result = new ArrayList<>();
        for(final StatedValue value : entity.getValues(index)) {
            final String shown = value.getValue();
            final List<String> sources = new ArrayList<>();
            for(final Member member : value.getMembers()) {
                final String own = member.getInstance().get(attribute).toString();
                sources.add(numbers.link(member) + (own.equals(shown) ? "" : " written “<span class=\"text\">"
                        + value(own) + "</span>”"));
                if(count) {
                    tally(writtenInEntities, Stored.VALUES);
                }
            }
            result.add("<span class=\"text" + (conflict ? " conflict" : "") + "\">" + value(value.toString())
                    + "</span> <span class=\"more\">(" + String.join(", ", sources) + ")</span>");
        }
        for(final Map.Entry<Entity, List<Member>> target : references(entity, attribute).entrySet()) {
            result.add("→ " + (target.getKey()==null ? MISSING_TARGET : numbers.link(target.getKey()))
                    + sources(target.getValue()));
            for(int i=0; count && i<target.getValue().size(); ++i) {
                tally(writtenInEntities, Stored.REFERENCES);
            }
        }
        return result;
    }

    private String why(final Link link) {
        final String both = numbers.link(link.getFirst()) + " and " + numbers.link(link.getSecond());
        switch(link.getReason()) {
            case VALUES: {
                final List<String> values = new ArrayList<>();
                for(final String attribute : link.getAttributes()) {
                    final InstanceKey target = link.getFirst().getTarget(attribute);
                    values.add(text(attribute) + " " + (target!=null ? numbers.link(graph.getEntity(target))
                            : "<i class=\"text\">" + value(
                                    link.getFirst().getInstance().get(attribute).toString()) + "</i>"));
                }
                return both + " agree on " + String.join(", ", values);
            }
            case REFERENCE:
                return both + ": both are " + text(link.getAttributes().get(0)) + " of "
                        + numbers.link(graph.getEntity(link.getReferring().getKey()));
            case DECISION:
            default:
                return both + ": decided by hand" + (link.getNote()==null ? "" : ": " + note(link.getNote()));
        }
    }

    private static String decisionLink(final int index) {
        return "<a href=\"#d" + (index + 1) + "\">D" + (index + 1) + "</a>";
    }

    /** @return whether it's among the reasons for merging, with its note */
    private static boolean isLink(final Entity entity, final Decision decision) {
        for(final Link link : entity.getLinks()) {
            if(link.getReason()==Link.Reason.DECISION && decision.getKind()==Decision.Kind.SAME
                    && decision.isAboutSamePair(new Decision(Decision.Kind.SAME, link.getFirst().getKey(),
                            link.getSecond().getKey()))) {
                return true;
            }
        }
        return false;
    }

    private List<String> decisionsAbout(final Entity entity) {
        final List<String> result = new ArrayList<>();
        for(int i=0; i<decisions.size(); ++i) {
            final Decision decision = decisions.get(i);
            final Entity first = graph.getEntity(decision.getFirst()), second = graph.getEntity(decision.getSecond());
            if(first==entity || second==entity) {
                final boolean same = decision.getKind() == Decision.Kind.SAME;
                result.add(decisionLink(i) + ": " + numbers.link(decision.getFirst()) + (same ? " is " : " isn’t ")
                        + numbers.link(decision.getSecond()) + (first==second ? ""
                                : ", " + numbers.link(first==entity ? second : first))
                        + (decision.getNote()==null || isLink(entity, decision) ? "" : ": " + note(decision.getNote())));
            }
        }
        return result;
    }



    private void writeOpenQuestions() throws IOException {
        section("questions", "2. Open questions");
        final List<String> conflicts = new ArrayList<>(),
                empty = new ArrayList<>(), untyped = new ArrayList<>(), unknown = new ArrayList<>();
        for(final List<Entity> entities : numbers.getEntities().values()) {
            for(final Entity entity : entities) {
                for(int i=0; i<entity.getAttributes().size(); ++i) {
                    if(entity.hasConflict(i)) {
                        conflicts.add(numbers.link(entity) + "<br/>" + text(entity.getAttributes().get(i)) + ": "
                                + String.join(" <span class=\"conflict\">≠</span> ", statedValues(entity, i, false)));
                    }
                }
            }
        }
        for(final Evidence e : evidence) {
            final String link = labelled(numbers.link(e), e);
            if(e.getType() == null) { //pages of a document needn't have one
                untyped.add(link);
            }
            if(e.getPages().stream().allMatch(page -> page.getSnippet().isEmpty())) {
                empty.add(link);
            } else {
                e.getPages().stream().filter(page -> page.getSnippet().isEmpty()).forEach(
                        page -> empty.add(labelled(numbers.link(page), e, page)));
            }
            for(final Page page : e.getPages()) {
                findUnknown(page, unknown);
            }
        }
        final List<String> matches = new ArrayList<>();
        for(final PossibleMatch match : graph.getPossibleMatches()) {
            matches.add(numbers.link(match.getFirst()) + "<br/>" + numbers.link(match.getSecond())
                    + (match.getDiffering().isEmpty() ? "" : "<br/><span class=\"more\">similar: "
                            + text(String.join(", ", match.getDiffering())) + "</span>")
                    + (match.getAgreeing().isEmpty() ? "" : "<br/><span class=\"more\">the same: "
                            + text(String.join(", ", match.getAgreeing())) + "</span>"));
        }
        list("Conflicts", "The evidence states different things about the same.", conflicts);
        list("Possible matches", "They may be the same but weren’t merged, the closest first. Of each entity at most "
                + Merger.MAX_POSSIBLE + " are listed, and none that would fit more others equally well.", matches);
        list("Evidence without type", "", untyped);
        list("Evidence without objects", "Nothing was deduced from it yet.", empty);
        list("Not in the schema", "Objects have what the schema doesn’t define.", unknown);
        flush();
    }



    /** Adds what the page's objects have and the schema doesn't. */
    private void findUnknown(final Page page, final List<String> unknown) {
        for(final Instance instance : page.getSnippet().getInstances()) {
            final String object = numbers.link(new InstanceKey(page.getId(), instance.getId())) + " "
                    + text(instance.getType());
            for(final String attribute : instance.getValues().keySet()) {
                if(!notInSchema(instance.getType(), attribute).isEmpty()) {
                    unknown.add(object + ": the attribute " + text(attribute));
                }
            }
            if(schema.getObjectType(instance.getType()) == null) {
                unknown.add(object + ": the type");
            }
        }
    }



    private void writeDecisions() throws IOException {
        section("decisions", "3. Decisions");
        if(decisions.isEmpty()) {
            add("<p>None: everything was merged automatically.</p>\n");
            flush();
            return;
        }
        add("<table class=\"lines\">\n<tr><th></th><th>Decided by hand</th><th>Effect</th></tr>\n");
        for(int i=0; i<decisions.size(); ++i) {
            final Decision decision = decisions.get(i);
            final boolean same = decision.getKind() == Decision.Kind.SAME;
            add("<tr id=\"d" + (i + 1) + "\"><th>D" + (i + 1) + "</th><td>").add(object(decision.getFirst()))
                .add("<br/><b>").add(same ? "is the same as" : "isn’t the same as").add("</b><br/>")
                .add(object(decision.getSecond()));
            tally(written, Stored.DECISIONS);
            if(decision.getNote() != null) {
                add("<br/>").add(note(decision.getNote()));
                tally(written, Stored.DECISION_NOTES);
            }
            final Entity first = graph.getEntity(decision.getFirst()), second = graph.getEntity(decision.getSecond());
            add("</td><td>").add(same ? first==second ? "both are " + numbers.link(first)
                            : "none: their types differ"
                    : first!=second ? "kept apart: " + numbers.link(first) + "<br/>and " + numbers.link(second)
                            : "none: other decisions make them the same, " + numbers.link(first))
                .add("</td></tr>\n");
        }
        add("</table>\n");
        flush();
    }

    /** @return e.g. "E1 #2 Person: Paul Huber" */
    private String object(final InstanceKey key) {
        final Member stating = graph.getEntity(key).getMembers().stream()
                .filter(member -> member.getKey().equals(key)).findFirst().get();
        return numbers.link(key) + " " + text(describe(stating.getPage(), stating.getInstance()));
    }

    private String describe(final Page page, final Instance instance) {
        final String label = Describer.label(schema, instance, page.getSnippet()::getInstance);
        return instance.getType() + (label.isEmpty() ? "" : ": " + label);
    }



    private void writeEvidence() throws IOException {
        section("evidence", "4. Evidence");
        if(evidence.isEmpty()) {
            add("<p>None.</p>\n");
        } else {
            add("<ul class=\"index\">\n");
            for(final Evidence e : evidence) {
                add("<li>").add(labelled(numbers.link(e), e)).add(e instanceof Page ? ""
                        : " <span class=\"more\">(" + count(e.getPages().size(), "page", "pages") + ")</span>")
                    .add("</li>\n");
            }
            add("</ul>\n");
        }
        flush();
        for(final Evidence e : evidence) {
            if(e instanceof Document) {
                writeDocument((Document)e);
                flush();
            }
            for(final Page page : e.getPages()) {
                writePage(e, page, pictures.get(page));
                flush();
            }
        }
    }

    /** What it is itself; its pages follow. */
    private void writeDocument(final Document document) {
        startEvidence(document);
        final List<String> pages = new ArrayList<>();
        document.getPages().forEach(page -> pages.add(numbers.link(page)));
        add("<p class=\"more\">Document of ").add(count(pages.size(), "page", "pages"))
            .add(pages.isEmpty() ? "" : ": " + String.join(", ", pages)).add("</p>\n");
        tally(written, Stored.DOCUMENTS);
        writeDescription(document);
        add("</section>\n");
    }

    private void startEvidence(final Evidence e) {
        add("<section id=\"").add(numbers.anchor(e)).add("\">\n<h3>")
            .add(labelled(numbers.of(e), e)).add("</h3>\n");
    }

    /**
     * @param number of the last evidence
     * @param evidence it, maybe after the document it's in
     * @return the number and what to call them, e.g. "E3.5: Taufbuch 1820 ›
     *         12.jpg"; those without anything are left out, the number tells them
     */
    private static String labelled(final String number, final Evidence... evidence) {
        final String label = Arrays.stream(evidence).map(Evidence::getLabel).filter(Objects::nonNull)
                .collect(Collectors.joining(" › "));
        return number + (label.isEmpty() ? "" : ": " + text(label));
    }

    /** @param e the page itself or the document it's in */
    private void writePage(final Evidence e, final Page page, final Pictures files) {
        startEvidence(page);
        tally(written, Stored.PAGES);
        if(e != page) {
            add("<p class=\"more\">Page ").add(numbers.of(page).substring(numbers.of(e).length() + 1))
                .add(" of the " + e.getPages().size() + " in ").add(labelled(numbers.link(e), e)).add("</p>\n");
        }
        if(files.file == null) {
            add("<p class=\"more\">Without image</p>\n");
        } else {
            add("<a href=\"").add(files.file).add("\">").add(files.shown==null ? "The image can’t be shown, open the file"
                    : "<img class=\"scan\" src=\"" + files.shown + "\" alt=\"" + numbers.of(page) + "\"/>").add("</a>\n")
                .add("<p class=\"more\">").add(files.file).add(files.format==null ? "" : ", " + text(files.format))
                .add(files.width==0 ? "" : ", " + files.width + " × " + files.height + " pixels")
                .add(String.format(Locale.ROOT, ", %,d bytes<br/>SHA-256 <span class=\"check\">", files.length))
                .add(files.sha256).add("</span></p>\n");
            tally(written, Stored.IMAGES);
        }
        writeDescription(page);

        if(page.getSnippet().isEmpty()) {
            add("<p>Nothing was deduced from it yet.</p>\n");
        }
        for(final Instance instance : page.getSnippet().getInstances()) {
            writeObject(page, instance, files);
        }
        add("</section>\n");
    }

    /** Type, values with their ink, and note. */
    private void writeDescription(final Evidence e) {
        add("<table>\n<tr><th>Type</th><td>").add(e.getType()==null ? "none" : text(e.getType())).add("</td></tr>\n");
        if(e.getType() != null) {
            tally(written, Stored.EVIDENCE_TYPES);
        }
        for(final Map.Entry<String, String> entry : e.getValues().entrySet()) {
            add("<tr><th>").add(text(entry.getKey())).add("</th><td class=\"text\">")
                .add(value(entry.getValue())).add("</td><td>");
            tally(written, Stored.EVIDENCE_VALUES);
            final PageInk ink = e.getPageInk().get(entry.getKey());
            if(ink != null) {
                final Page page = e.getPage(ink.getPageId());
                writeInk(ink.getInk(), pictures.get(page).getInk(e, entry.getKey()));
                add(e==page ? "" : " <span class=\"more\">on " + numbers.link(page) + "</span>");
                tally(written, Stored.EVIDENCE_INK);
            }
            add("</td></tr>\n");
        }
        if(e.getNote() != null) {
            add("<tr><th>Note</th><td colspan=\"2\">").add(note(e.getNote())).add("</td></tr>\n");
            tally(written, Stored.EVIDENCE_NOTES);
        }
        add("</table>\n");
        writeUnknown(e.getType()!=null ? schema.getEvidenceType(e.getType()) : null, e.getValues());
    }

    /** @param type nullable, its attributes without a value are written */
    private void writeUnknown(final Type type, final Map<String, ?> values) {
        final List<String> unknown = new ArrayList<>();
        if(type != null) {
            type.getAttributes().forEach(attribute -> unknown.add(attribute.getName()));
            unknown.removeAll(values.keySet());
        }
        writeUnknown(unknown);
    }

    private void writeObject(final Page page, final Instance instance, final Pictures files) {
        final InstanceKey key = new InstanceKey(page.getId(), instance.getId());
        add("<article class=\"object\" id=\"").add(numbers.anchor(key)).add("\"").add(border(instance.getType()))
            .add(">\n<h4>").add(numbers.of(page)).add(" #" + instance.getId() + " ").add(text(describe(page, instance)))
            .add("</h4>\n<p class=\"more\">is ").add(numbers.link(graph.getEntity(key))).add("</p>\n");
        tally(written, Stored.OBJECTS);
        if(!instance.getValues().isEmpty()) {
            add("<table>\n");
            for(final String attribute : schema.inTypeOrder(instance.getType(), instance.getValues().keySet())) {
                writeValue(page, instance, attribute, files);
            }
            add("</table>\n");
        }
        writeUnknown(schema.getObjectType(instance.getType()), instance.getValues());
        if(instance.getNote() != null) {
            add("<p><b>Note</b> ").add(note(instance.getNote())).add("</p>\n");
            tally(written, Stored.OBJECT_NOTES);
        }
        add("</article>\n");
    }

    private void writeValue(final Page page, final Instance instance, final String attribute, final Pictures files) {
        final Object value = instance.get(attribute);
        add("<tr><th>").add(text(attribute)).add(notInSchema(instance.getType(), attribute)).add("</th><td>");
        if(value instanceof Reference) {
            final InstanceKey target = new InstanceKey(page.getId(), ((Reference)value).getTarget());
            add("→ ").add(graph.getEntity(target)==null ? "#" + target.getInstanceId() + ", " + MISSING_TARGET
                    : object(target));
            tally(written, Stored.REFERENCES);
        } else {
            add("<span class=\"text\">").add(value(value.toString())).add("</span>");
            tally(written, Stored.VALUES);
        }
        add("</td><td>");
        final Ink ink = instance.getInk().get(attribute);
        if(ink != null) {
            writeInk(ink, files.getInk(instance, attribute));
            tally(written, Stored.INK);
        }
        add("</td></tr>\n");
    }

    /** @param pictures the files of the ink */
    private void writeInk(final Ink ink, final Pictures.InkFiles pictures) {
        final Rectangle bounds = ink.getBounds();
        add(pictures.cutOut==null ? "" : "<a href=\"" + pictures.cutOut + "\"><img class=\"ink\" src=\""
                + pictures.cutOut + "\" alt=\"the writing\"/></a>")
            .add("<a href=\"").add(pictures.ink).add("\"><img class=\"ink\" src=\"").add(pictures.ink)
            .add("\" alt=\"the ink\"/></a><br/><span class=\"more\">")
            .add(bounds.width + " × " + bounds.height + " pixels at " + bounds.x + ", " + bounds.y)
            .add("</span>");
    }



    private void writeSchema() throws IOException {
        section("schema", "5. Schema");
        add("<p>The types of evidence and objects with their attributes. "
                + "<b>~</b> marks texts that don’t identify, <b>=</b> references that do. The file <a href=\"").add(Report.SCHEMA_FILE).add("\">")
            .add(Report.SCHEMA_FILE).add("</a> has the same text, it can be imported in Ahnung’s schema editor.</p>\n<pre>")
            .add(text(schema.toText())).add("</pre>\n");
        flush();
    }

    private void writeCompleteness() throws IOException {
        final List<Stored> missing = getMissing();
        section("completeness", "6. Completeness");
        add("<p>What the database has, counted there, and what was written here. Objects are written twice: with their "
                + "evidence and with their entity.</p>\n<table class=\"lines\">\n<tr><th></th>"
                + "<th class=\"number\">In the database</th><th class=\"number\">Written</th>"
                + "<th class=\"number\">With their entity</th><th></th></tr>\n");
        for(final Stored kind : Stored.values()) {
            add("<tr><th>").add(text(kind.toString())).add("</th><td class=\"number\">" + stored.getOrDefault(kind, 0)
                    + "</td><td class=\"number\">" + written.getOrDefault(kind, 0) + "</td><td class=\"number\">")
                .add(isInEntities(kind) ? "" + writtenInEntities.getOrDefault(kind, 0) : "").add("</td><td>")
                .add(missing.contains(kind) ? "<b class=\"conflict\">differs</b>" : "complete").add("</td></tr>\n");
        }
        add("</table>\n<p>").add(missing.isEmpty() ? "Everything is in this report."
                : "<b class=\"conflict\">This report isn’t complete.</b>").add("</p>\n");
        final List<String> unshown = new ArrayList<>();
        for(final Evidence e : evidence) {
            for(final Page page : e.getPages()) {
                final Pictures files = pictures.get(page);
                if(files.file!=null && files.shown==null) {
                    unshown.add(e==page ? labelled(numbers.link(page), page) : labelled(numbers.link(page), e, page));
                }
            }
        }
        writeItems("Images that can’t be shown, their files are there", unshown);
        add("<h3>What isn’t in it</h3>\n<ul>\n")
            .add("<li>Why two objects were <i>not</i> merged: only the <a href=\"#questions\">possible matches</a> and the "
               + "<a href=\"#decisions\">decisions</a> are listed.</li>\n")
            .add("<li>Where the boxes were in the graph, which types were hidden, and how the windows looked.</li>\n</ul>\n");
        flush();
    }
}
