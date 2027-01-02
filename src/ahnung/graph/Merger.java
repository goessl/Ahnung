package ahnung.graph;

import ahnung.evidence.Evidence;
import ahnung.evidence.Instance;
import ahnung.evidence.Page;
import ahnung.evidence.Reference;
import ahnung.schema.Attribute;
import ahnung.schema.Schema;
import ahnung.schema.Type;
import java.text.Normalizer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;
import java.util.function.BiPredicate;
import java.util.regex.Pattern;



/**
 * Stitches the snippets of all evidence into one {@link KnowledgeGraph}.
 *
 * <p>Every object starts as its own group. Groups are merged by
 * unification, as with feature structures: all attributes are single valued
 * and missing means unknown, so two groups of the same type are compatible
 * if no attribute has different known values. References are followed: if two
 * persons are the same, their births are the same too, so merging two groups
 * also merges the groups their references point to, and fails if those
 * conflict.</p>
 *
 * <p>Types and attributes are matched by name: the schema's object types only
 * give their order, objects may have any.</p>
 *
 * <p>Automatic merges, repeated until nothing changes:</p>
 * <ul>
 * <li>Candidates are groups of the same type agreeing on at least one
 *     {@link Attribute#isIdentifying identifying} attribute: they have the same
 *     value, or refer to the same group, e.g. marriages with the same groom.
 *     Empty strings and other attributes don't count as agreement, but they
 *     contradict like all others.</li>
 * <li>They have to be compatible, including everything their references
 *     pull along.</li>
 * <li>Objects of the same page are never merged: if the user meant one
 *     object, they would have used one.</li>
 * <li>{@link Decision.Kind#DISTINCT} decisions are respected.</li>
 * <li>Ambiguity is avoided: a group compatible with two candidates that
 *     conflict with each other (e.g. "Huber" with "Paul Huber" and
 *     "Maria Huber") isn't merged at all.</li>
 * </ul>
 *
 * <p>{@link Decision.Kind#SAME} decisions are applied first and always: such
 * merges keep conflicting values side by side, for the user to judge the
 * evidence. Where automatic merges exclude each other, the earlier evidence
 * wins.</p>
 *
 * <p>Texts are compared ignoring case, surrounding/repeated whitespace and
 * leading zeros of numbers. What is known more or less precisely, e.g. a date,
 * is an object with a text for each part: "1933" fits "1933 7 31".</p>
 *
 * <p>Every merge is remembered as a {@link Link}. What nearly fits is found
 * when asked for: {@link KnowledgeGraph#getPossibleMatches}. Notes are never
 * looked at.</p>
 */
public final class Merger {

    private static final String[] NO_VALUES = new String[0];
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final Pattern PADDED_NUMBER = Pattern.compile("0+[0-9]+"), LEADING_ZEROS = Pattern.compile("^0+(?=[0-9])");
    private static final String EMPTY_STRING_KEY = "s:";



    /** State of a union-find root. Immutable, so undoing a union is cheap. */
    private static final class Group {
        final int typeIndex;
        /** Per attribute of the type: distinct normalised values. */
        final String[][] values;
        /** Per attribute of the type: a node of the referenced group, -1 if unknown. */
        final int[] references;
        final int[] members;
        final BitSet evidence;

        Group(final int typeIndex, final String[][] values,
              final int[] references, final int[] members,
              final BitSet evidence) {
            this.typeIndex = typeIndex;
            this.values = values;
            this.references = references;
            this.members = members;
            this.evidence = evidence;
        }
    }

    private static final class Undo {
        final int root, absorbed;
        final Group rootGroup, absorbedGroup;

        Undo(final int root, final Group rootGroup,
             final int absorbed, final Group absorbedGroup) {
            this.root = root;
            this.rootGroup = rootGroup;
            this.absorbed = absorbed;
            this.absorbedGroup = absorbedGroup;
        }
    }



    /** How {@link #unify} treats what contradicts. */
    private enum Mode {
        /** it fails */
        STRICT,
        /** it fails, unless the values are similar */
        SIMILAR,
        /** both are kept */
        FORCE
    }

    /** Two nodes to unify, and why. */
    private static final class Work {
        final int a, b;
        /** The attribute of the groups referring to them, -1 if they are the first two. */
        final int attribute;
        /** The groups referring to them, null if they are the first two. */
        final Group from;
        final Work cause;

        Work(final int a, final int b, final int attribute, final Group from, final Work cause) {
            this.a = a;
            this.b = b;
            this.attribute = attribute;
            this.from = from;
            this.cause = cause;
        }
    }

    /** An entity's closest possible matches are listed, more wouldn't help. */
    public static final int MAX_POSSIBLE = 5;



    private final Schema schema;
    /** The types of the objects, by type index. */
    private final List<String> typeNames = new ArrayList<>();
    /** Per type index: the attributes, the object type's first, then as they appear. */
    private final List<List<String>> attributes = new ArrayList<>();
    /** Per type index and attribute: whether the same value may make objects the same. */
    private final boolean[][] identifying;
    /** Per type index and attribute: whether referring to the same may make objects the same. */
    private final boolean[][] identifyingReferences;
    private final int evidenceCount;
    private final List<Member> nodes = new ArrayList<>();
    private final Map<InstanceKey, Integer> nodeByKey = new HashMap<>();
    /** Per node and attribute: the referenced node as stated, -1 if none. */
    private final int[][] nodeReferences;
    /** Per node and attribute: its normalised value, else none. */
    private final String[][][] nodeValues;

    private final int[] parent;
    private final Group[] groups;
    private final ArrayDeque<Undo> trail = new ArrayDeque<>();

    private final List<Decision> same = new ArrayList<>();
    /** Per node: the first one of all declared the same as it. */
    private final int[] declared;
    /** By {@link #declared}: what differs from a node differs from all declared the same. */
    private final Map<Integer, Set<Integer>> distinct = new HashMap<>();
    /** Why the groups are what they are. */
    private final List<Link> links = new ArrayList<>();
    private final Similarity similarity = new Similarity();



    private Merger(final Schema schema, final List<Evidence> evidence,
                   final Collection<Decision> decisions) {
        this.schema = schema;
        evidenceCount = evidence.size();

        //nodes, their types and attributes
        final Map<String, Integer> typeIndices = new HashMap<>();
        final List<Set<String>> known = new ArrayList<>();
        final List<Integer> nodePages = new ArrayList<>();
        final List<Integer> nodeTypes = new ArrayList<>();
        int pageCount = 0;
        for(final Evidence ev : evidence) {
            for(final Page page : ev.getPages()) {
                for(final Instance instance : page.getSnippet().getInstances()) {
                    Integer typeIndex = typeIndices.get(instance.getType());
                    if(typeIndex == null) {
                        typeIndex = typeNames.size();
                        typeIndices.put(instance.getType(), typeIndex);
                        typeNames.add(instance.getType());
                        final List<String> names = new ArrayList<>();
                        final Type objectType = schema.getObjectType(instance.getType());
                        if(objectType != null) {
                            for(final Attribute attribute : objectType.getAttributes()) {
                                names.add(attribute.getName());
                            }
                        }
                        attributes.add(names);
                        known.add(new HashSet<>(names));
                    }
                    for(final String attribute : instance.getValues().keySet()) {
                        if(known.get(typeIndex).add(attribute)) {
                            attributes.get(typeIndex).add(attribute);
                        }
                    }
                    final Member member = new Member(ev, page, instance);
                    nodeByKey.put(member.getKey(), nodes.size());
                    nodes.add(member);
                    nodePages.add(pageCount);
                    nodeTypes.add(typeIndex);
                }
                ++pageCount;
            }
        }

        identifying = new boolean[typeNames.size()][];
        identifyingReferences = new boolean[typeNames.size()][];
        for(int t=0; t<identifying.length; ++t) {
            final Type objectType = schema.getObjectType(typeNames.get(t));
            identifying[t] = new boolean[attributes.get(t).size()];
            identifyingReferences[t] = new boolean[attributes.get(t).size()];
            for(int f=0; f<identifying[t].length; ++f) {
                final Attribute attribute = objectType!=null
                        ? objectType.getAttribute(attributes.get(t).get(f)) : null;
                final boolean reference = attribute!=null && attribute.isReference();
                identifying[t][f] = attribute==null || reference || attribute.isIdentifying();
                identifyingReferences[t][f] = reference && attribute.isIdentifying();
            }
        }

        //initial groups
        final int n = nodes.size();
        parent = new int[n];
        groups = new Group[n];
        nodeReferences = new int[n][];
        nodeValues = new String[n][][];
        for(int i=0; i<n; ++i) {
            final Member member = nodes.get(i);
            final int typeIndex = nodeTypes.get(i);
            final List<String> names = attributes.get(typeIndex);
            final String[][] values = new String[names.size()][];
            final int[] references = new int[names.size()];
            for(int f=0; f<names.size(); ++f) {
                final Object value = member.getInstance().get(names.get(f));
                values[f] = NO_VALUES;
                references[f] = -1;
                if(value instanceof Reference) {
                    final Integer target = nodeByKey.get(new InstanceKey(
                            member.getPage().getId(),
                            ((Reference)value).getTarget()));
                    if(target != null) {
                        references[f] = target;
                    }
                } else if(value != null) {
                    values[f] = new String[]{normalize((String)value)};
                }
            }
            final BitSet evidenceSet = new BitSet();
            evidenceSet.set(nodePages.get(i));
            parent[i] = i;
            groups[i] = new Group(typeIndex, values, references, new int[]{i}, evidenceSet);
            nodeReferences[i] = references;
            nodeValues[i] = values;
        }

        //decisions about known objects of the same type
        final List<Decision> different = new ArrayList<>();
        for(final Decision decision : decisions) {
            final Integer a = nodeByKey.get(decision.getFirst());
            final Integer b = nodeByKey.get(decision.getSecond());
            if(a!=null && b!=null && groups[a].typeIndex==groups[b].typeIndex) {
                (decision.getKind()==Decision.Kind.SAME ? same : different).add(decision);
            }
        }
        //the result mustn't depend on the order they were made in
        same.sort(Comparator.comparing((Decision decision) -> nodeByKey.get(decision.getFirst()))
                .thenComparing(decision -> nodeByKey.get(decision.getSecond())));
        declared = parent.clone();
        for(final Decision decision : same) {
            final int a = declared(nodeByKey.get(decision.getFirst()));
            final int b = declared(nodeByKey.get(decision.getSecond()));
            declared[Math.max(a, b)] = Math.min(a, b);
        }
        for(int i=0; i<declared.length; ++i) {
            declared[i] = declared(i);
        }
        for(final Decision decision : different) {
            final int a = declared[nodeByKey.get(decision.getFirst())];
            final int b = declared[nodeByKey.get(decision.getSecond())];
            distinct.computeIfAbsent(a, k -> new HashSet<>()).add(b);
            distinct.computeIfAbsent(b, k -> new HashSet<>()).add(a);
        }
    }

    private int declared(final int node) {
        int first = node;
        while(declared[first] != first) {
            first = declared[first];
        }
        return first;
    }



    /**
     * @param schema its object types give the order of the attributes
     * @param evidence all evidence
     * @param decisions manual decisions, unknown objects are ignored
     * @return the stitched graph
     */
    public static KnowledgeGraph merge(final Schema schema,
                                       final List<Evidence> evidence,
                                       final Collection<Decision> decisions) {
        final Merger merger = new Merger(schema, evidence, decisions);
        merger.run();
        return merger.build();
    }

    /**
     * @return comparison key, ignoring case, whitespace differences and
     *         leading zeros of numbers: "07" is "7"
     */
    static String normalize(final String value) {
        final String nfc = Normalizer.normalize(value, Normalizer.Form.NFC);
        final String text = WHITESPACE.matcher(nfc.trim()).replaceAll(" ").toLowerCase(Locale.ROOT);
        return "s:" + (PADDED_NUMBER.matcher(text).matches() ? LEADING_ZEROS.matcher(text).replaceFirst("") : text);
    }



    //union-find without path compression, so unions can be undone
    private int find(int node) {
        while(parent[node] != node) {
            node = parent[node];
        }
        return node;
    }

    private static boolean intersects(final String[] a, final String[] b) {
        for(final String x : a) {
            for(final String y : b) {
                if(x.equals(y)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static String[] union(final String[] a, final String[] b) {
        if(b.length == 0) {
            return a;
        }
        if(a.length == 0) {
            return b;
        }
        final List<String> result = new ArrayList<>(Arrays.asList(a));
        for(final String y : b) {
            if(!result.contains(y)) {
                result.add(y);
            }
        }
        return result.size()==a.length ? a : result.toArray(new String[result.size()]);
    }

    private boolean compatible(final Group ga, final Group gb) {
        if(ga.evidence.intersects(gb.evidence)) {
            return false;
        }
        for(int f=0; f<ga.values.length; ++f) {
            if(ga.values[f].length>0 && gb.values[f].length>0
                    && !intersects(ga.values[f], gb.values[f])) {
                return false;
            }
        }
        return !areDistinct(ga, gb);
    }

    /**
     * @param referred whether something that may be the same refers to them:
     *        then one number may be misread too, e.g. the day of a birth
     * @return whether they are compatible, or where they aren't the values are similar
     */
    private boolean similar(final Group ga, final Group gb, final boolean referred) {
        if(ga.evidence.intersects(gb.evidence)) {
            return false;
        }
        boolean misread = false;
        for(int f=0; f<ga.values.length; ++f) {
            if(ga.values[f].length>0 && gb.values[f].length>0
                    && !intersects(ga.values[f], gb.values[f])
                    && !any(ga.values[f], gb.values[f], similarity::isSimilar)) {
                if(!referred || misread || !any(ga.values[f], gb.values[f], Similarity::isNearNumber)) {
                    return false;
                }
                misread = true;
            }
        }
        return !areDistinct(ga, gb);
    }

    private static boolean any(final String[] a, final String[] b, final BiPredicate<String, String> test) {
        for(final String x : a) {
            for(final String y : b) {
                if(test.test(x, y)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** @return whether a decision keeps them apart */
    private boolean areDistinct(final Group a, final Group b) {
        final int[] fewer = a.members.length <= b.members.length ? a.members : b.members;
        final int[] more = fewer == a.members ? b.members : a.members;
        int last = -1;
        for(final int member : fewer) {
            final int first = declared[member];
            final Set<Integer> others = first!=last ? distinct.get(first) : null;
            last = first;
            if(others != null) {
                for(final int other : more) {
                    if(others.contains(declared[other])) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** @param cause why they are combined, for the work this adds */
    private static Group combine(final Group ga, final Group gb,
                                 final ArrayDeque<Work> work, final Work cause) {
        final int attributeCount = ga.values.length;
        final String[][] values = new String[attributeCount][];
        final int[] references = new int[attributeCount];
        for(int f=0; f<attributeCount; ++f) {
            values[f] = union(ga.values[f], gb.values[f]);
            final int ra = ga.references[f], rb = gb.references[f];
            if(ra < 0) {
                references[f] = rb;
            } else {
                references[f] = ra;
                if(rb >= 0) {
                    work.push(new Work(ra, rb, f, ga, cause)); //same thing, same parts
                }
            }
        }
        final int[] members = Arrays.copyOf(ga.members, ga.members.length + gb.members.length);
        System.arraycopy(gb.members, 0, members, ga.members.length, gb.members.length);
        final BitSet evidence = (BitSet)ga.evidence.clone();
        evidence.or(gb.evidence);
        return new Group(ga.typeIndex, values, references, members, evidence);
    }

    /**
     * Unifies two groups and everything their references pull along.
     *
     * @param mode {@link Mode#FORCE} merges even if conflicting; groups pulled
     *        along still stay apart if of different types or distinct by decision
     * @param note of the decision for {@link Mode#FORCE}, nullable
     * @param reasons where to add the reasons of the unions, null if they
     *        don't matter
     * @param done where to add what was unified, null if it doesn't matter
     * @return whether it succeeded; on failure nothing changed, on success
     *         the changes are on the trail
     */
    private boolean unify(final int a0, final int b0, final Mode mode, final String note,
                          final List<Link> reasons, final List<Work> done) {
        final int mark = trail.size();
        final boolean force = mode == Mode.FORCE;
        final ArrayDeque<Work> work = new ArrayDeque<>();
        work.push(new Work(a0, b0, -1, null, null));
        boolean seed = true;
        while(!work.isEmpty()) {
            final Work pair = work.pop();
            int a = find(pair.a), b = find(pair.b);
            if(done != null) {
                done.add(pair);
            }
            if(a == b) {
                continue;
            }
            Group ga = groups[a], gb = groups[b];
            final boolean sameType = ga.typeIndex == gb.typeIndex;
            if(force && !seed && (!sameType || areDistinct(ga, gb))) {
                continue; //stays apart, the entity shows both references
            }
            if(!sameType || mode==Mode.STRICT && !compatible(ga, gb)
                    || mode==Mode.SIMILAR && !similar(ga, gb, pair.from!=null)) {
                rollback(mark);
                return false;
            }
            if(reasons != null) {
                reasons.add(seed ? force ? new Link(Link.Reason.DECISION, nodes.get(a0), nodes.get(b0),
                                                    Collections.<String>emptyList(), null, note)
                                         : agreement(ga, gb)
                                 : new Link(Link.Reason.REFERENCE, nodes.get(pair.a), nodes.get(pair.b),
                                            Collections.singletonList(attributeOf(pair)),
                                            nodes.get(referring(pair)), null));
            }
            seed = false;
            if(ga.members.length < gb.members.length) { //union by size
                final int t = a;
                a = b;
                b = t;
                final Group tg = ga;
                ga = gb;
                gb = tg;
            }
            trail.push(new Undo(a, ga, b, gb));
            groups[a] = combine(ga, gb, work, pair);
            groups[b] = null;
            parent[b] = a;
        }
        return true;
    }

    private String attributeOf(final Work pair) {
        return attributes.get(pair.from.typeIndex).get(pair.attribute);
    }

    /** @return the node referring to the first one */
    private int referring(final Work pair) {
        for(final int member : pair.from.members) {
            if(nodeReferences[member][pair.attribute] == pair.a) {
                return member;
            }
        }
        throw new IllegalStateException("Nothing refers to " + nodes.get(pair.a));
    }

    /** @return the two objects of the groups agreeing on most, and on what */
    private Link agreement(final Group ga, final Group gb) {
        final int type = ga.typeIndex, count = identifying[type].length;
        int bestA = -1, bestB = -1, most = 0;
        for(final int a : ga.members) {
            for(final int b : gb.members) {
                int agreeing = 0;
                for(int f=0; f<count; ++f) {
                    agreeing += agree(a, b, type, f) ? 1 : 0;
                }
                if(agreeing > most) {
                    most = agreeing;
                    bestA = a;
                    bestB = b;
                }
            }
        }
        final List<String> names = new ArrayList<>();
        for(int f=0; f<count; ++f) {
            if(agree(bestA, bestB, type, f)) {
                names.add(attributes.get(type).get(f));
            }
        }
        return new Link(Link.Reason.VALUES, nodes.get(bestA), nodes.get(bestB), names, null, null);
    }

    /** @return whether both nodes state the same, and it identifies */
    private boolean agree(final int a, final int b, final int type, final int attribute) {
        final String[] x = nodeValues[a][attribute], y = nodeValues[b][attribute];
        final int target = nodeReferences[a][attribute], other = nodeReferences[b][attribute];
        return identifying[type][attribute] && x.length>0 && y.length>0
                       && x[0].equals(y[0]) && !x[0].equals(EMPTY_STRING_KEY)
                || identifyingReferences[type][attribute] && target>=0 && other>=0 && find(target)==find(other);
    }

    /** @return what may make the group the same as others having it too: its value, or what it refers to */
    private List<String> keys(final Group group, final int attribute) {
        final List<String> keys = new ArrayList<>();
        if(identifying[group.typeIndex][attribute]) {
            keys.addAll(Arrays.asList(group.values[attribute]));
            keys.remove(EMPTY_STRING_KEY);
        }
        if(identifyingReferences[group.typeIndex][attribute] && group.references[attribute]>=0) {
            keys.add("r:" + find(group.references[attribute]));
        }
        return keys;
    }

    private void rollback(final int mark) {
        while(trail.size() > mark) {
            final Undo undo = trail.pop();
            parent[undo.absorbed] = undo.absorbed;
            groups[undo.absorbed] = undo.absorbedGroup;
            groups[undo.root] = undo.rootGroup;
        }
    }

    private boolean tentative(final int a, final int b) {
        final int mark = trail.size();
        final boolean ok = unify(a, b, Mode.STRICT, null, null, null);
        rollback(mark);
        return ok;
    }

    /** @param decision to merge whatever conflicts, null to merge only what fits */
    private boolean commit(final int a, final int b, final Decision decision) {
        final List<Link> reasons = new ArrayList<>();
        final boolean ok = unify(a, b, decision!=null ? Mode.FORCE : Mode.STRICT,
                                 decision!=null ? decision.getNote() : null, reasons, null);
        if(ok) {
            links.addAll(reasons);
        }
        trail.clear();
        return ok;
    }



    private void run() {
        for(final Decision decision : same) {
            commit(nodeByKey.get(decision.getFirst()), nodeByKey.get(decision.getSecond()), decision);
        }
        while(autoMergeRound()) {
            //until nothing changes
        }
    }

    private static long pairId(final int a, final int b) {
        return a<b ? ((long)a<<32) | b : ((long)b<<32) | a;
    }

    /**
     * Results of tentative merges by {@link #pairId}: open addressing over
     * primitives. A HashMap of Longs is slow here, Long.hashCode of a pair
     * is a^b and collides all the time.
     */
    private static final class PairResults {
        private long[] keys = new long[1024];
        /** 0 untested, 1 incompatible, 2 compatible */
        private byte[] results = new byte[1024];
        private int size = 0;

        private int slot(final long key, final long[] in) {
            long h = key * 0x9E3779B97F4A7C15L;
            int i = (int)(h ^ (h >>> 29)) & (in.length - 1);
            while(in[i]!=0 && in[i]!=key + 1) { //keys are stored + 1: 0 marks free
                i = (i + 1) & (in.length - 1);
            }
            return i;
        }

        /** @return null if untested */
        Boolean get(final long key) {
            final int i = slot(key, keys);
            return results[i]==0 ? null : results[i]==2;
        }

        void put(final long key, final boolean compatible) {
            if(2 * (size + 1) > keys.length) {
                final long[] oldKeys = keys;
                final byte[] oldResults = results;
                keys = new long[oldKeys.length * 2];
                results = new byte[oldKeys.length * 2];
                for(int i=0; i<oldKeys.length; ++i) {
                    if(oldKeys[i] != 0) {
                        final int j = slot(oldKeys[i] - 1, keys);
                        keys[j] = oldKeys[i];
                        results[j] = oldResults[i];
                    }
                }
            }
            final int i = slot(key, keys);
            if(keys[i] == 0) {
                keys[i] = key + 1;
                ++size;
            }
            results[i] = (byte)(compatible ? 2 : 1);
        }
    }

    @FunctionalInterface
    private interface PairTest {
        void test(int a, int b);
    }

    /**
     * Tests the pairs of groups that may fit: a value shared by many, e.g. a
     * religion, would give millions of pairs. So a big bucket is split by
     * another attribute: groups with different values of it can't fit, those
     * without one may fit any.
     *
     * @param bucket roots of one type
     */
    private void pairs(final List<Integer> bucket, final PairTest test) {
        int split = -1, most = 1;
        if(bucket.size() > 32) {
            for(int f=0; f<groups[bucket.get(0)].values.length; ++f) {
                final Set<String> distinctValues = new HashSet<>();
                for(final int a : bucket) {
                    if(groups[a].values[f].length == 1) {
                        distinctValues.add(groups[a].values[f][0]);
                    }
                }
                if(distinctValues.size() > most) {
                    split = f;
                    most = distinctValues.size();
                }
            }
        }
        if(split < 0) {
            for(int i=0; i<bucket.size(); ++i) {
                for(int j=i+1; j<bucket.size(); ++j) {
                    test.test(bucket.get(i), bucket.get(j));
                }
            }
            return;
        }
        final Map<String, List<Integer>> byValue = new LinkedHashMap<>();
        final List<Integer> open = new ArrayList<>(); //no or several values
        for(final int a : bucket) {
            final String[] values = groups[a].values[split];
            if(values.length == 1) {
                byValue.computeIfAbsent(values[0], k -> new ArrayList<>()).add(a);
            } else {
                open.add(a);
            }
        }
        for(final List<Integer> part : byValue.values()) {
            pairs(part, test);
        }
        for(int i=0; i<open.size(); ++i) {
            for(int j=i+1; j<open.size(); ++j) {
                test.test(open.get(i), open.get(j));
            }
            for(final List<Integer> part : byValue.values()) {
                for(final int b : part) {
                    test.test(open.get(i), b);
                }
            }
        }
    }

    private boolean autoMergeRound() {
        //roots by what they share
        final Map<String, List<Integer>> index = new LinkedHashMap<>();
        for(int i=0; i<parent.length; ++i) {
            if(parent[i] != i) {
                continue;
            }
            final Group group = groups[i];
            for(int f=0; f<group.values.length; ++f) {
                for(final String key : keys(group, f)) {
                    index.computeIfAbsent(group.typeIndex + "\u0000" + f + "\u0000" + key,
                            k -> new ArrayList<>()).add(i);
                }
            }
        }

        //compatible candidates
        final PairResults tested = new PairResults();
        final List<int[]> candidates = new ArrayList<>();
        final Map<Integer, List<Integer>> neighbours = new LinkedHashMap<>();
        final PairTest test = (a, b) -> {
            //only pairs whose own values fit are remembered
            if(!compatible(groups[a], groups[b])) {
                return;
            }
            final long id = pairId(a, b);
            if(tested.get(id) != null) {
                return;
            }
            final boolean ok = tentative(a, b);
            tested.put(id, ok);
            if(ok) {
                candidates.add(new int[]{Math.min(a, b), Math.max(a, b)});
                neighbours.computeIfAbsent(a, k -> new ArrayList<>()).add(b);
                neighbours.computeIfAbsent(b, k -> new ArrayList<>()).add(a);
            }
        };
        for(final List<Integer> bucket : index.values()) {
            pairs(bucket, test);
        }
        if(candidates.isEmpty()) {
            return false;
        }

        //ambiguous: compatible with candidates that conflict with each other.
        //Groups with the same neighbours, themselves included, get the same
        //answer: e.g. a hundred mentions of a village fit each other
        final Set<Integer> ambiguous = new HashSet<>();
        final Map<List<Integer>, Boolean> answers = new HashMap<>();
        for(final Map.Entry<Integer, List<Integer>> entry : neighbours.entrySet()) {
            final List<Integer> list = entry.getValue();
            final List<Integer> closed = new ArrayList<>(list);
            closed.add(entry.getKey());
            Collections.sort(closed);
            Boolean conflicting = answers.get(closed);
            if(conflicting == null) {
                conflicting = false;
                search:
                for(int i=0; i<list.size(); ++i) {
                    for(int j=i+1; j<list.size(); ++j) {
                        final int x = list.get(i), y = list.get(j);
                        final long id = pairId(x, y);
                        Boolean ok = tested.get(id);
                        if(ok == null) {
                            ok = compatible(groups[x], groups[y]) && tentative(x, y);
                            tested.put(id, ok);
                        }
                        if(!ok) {
                            conflicting = true;
                            break search;
                        }
                    }
                }
                answers.put(closed, conflicting);
            }
            if(conflicting) {
                ambiguous.add(entry.getKey());
            }
        }

        //merge the unambiguous ones, deterministically
        Collections.sort(candidates, (p, q) -> p[0]!=q[0]
                ? Integer.compare(p[0], q[0])
                : Integer.compare(p[1], q[1]));
        boolean merged = false;
        for(final int[] pair : candidates) {
            if(!ambiguous.contains(pair[0]) && !ambiguous.contains(pair[1])
                    && find(pair[0])!=find(pair[1])) {
                merged |= commit(pair[0], pair[1], null);
            }
        }
        return merged;
    }



    /**
     * Finds the entities that may be the same: like merging, but values may be
     * similar instead of equal, and ambiguity is for the user to resolve.
     *
     * @param entities the entities by root
     * @return the closest ones first
     */
    private List<PossibleMatch> findPossible(final Map<Integer, Entity> entities) {
        final PairResults tested = new PairResults();
        final List<PossibleMatch> found = new ArrayList<>();
        final PairTest test = (a, b) -> {
            if(!similar(groups[a], groups[b], false)) {
                return; //most of them
            }
            final long id = pairId(a, b);
            if(tested.get(id) != null) {
                return;
            }
            final List<Work> done = new ArrayList<>();
            final int mark = trail.size();
            final boolean ok = unify(Math.min(a, b), Math.max(a, b), Mode.SIMILAR, null, null, done);
            rollback(mark);
            tested.put(id, ok);
            final PossibleMatch match = ok ? compare(done, entities) : null;
            if(match != null) {
                found.add(match);
            }
        };

        //roots by type, attribute and value
        final Map<String, Map<String, List<Integer>>> index = new LinkedHashMap<>();
        for(int i=0; i<parent.length; ++i) {
            if(parent[i] != i) {
                continue;
            }
            for(int f=0; f<groups[i].values.length; ++f) {
                for(final String key : keys(groups[i], f)) {
                    index.computeIfAbsent(groups[i].typeIndex + "\u0000" + f, k -> new LinkedHashMap<>())
                         .computeIfAbsent(key, k -> new ArrayList<>()).add(i);
                }
            }
        }
        for(final Map<String, List<Integer>> byValue : index.values()) {
            final Map<String, List<String>> byKey = new HashMap<>();
            for(final Map.Entry<String, List<Integer>> entry : byValue.entrySet()) {
                final String value = entry.getKey();
                final List<Integer> bucket = entry.getValue();
                for(int i=0; i<bucket.size(); ++i) {
                    for(int j=i+1; j<bucket.size(); ++j) {
                        test.test(bucket.get(i), bucket.get(j));
                    }
                }
                if(!Similarity.isText(value)) {
                    continue; //references are the same or not
                }
                final Set<String> others = new LinkedHashSet<>();
                for(final String key : similarity.keys(value)) {
                    final List<String> sharing = byKey.computeIfAbsent(key, k -> new ArrayList<>());
                    others.addAll(sharing);
                    sharing.add(value);
                }
                for(final String other : others) {
                    if(similarity.isSimilar(value, other)) {
                        for(final int a : byValue.get(other)) {
                            for(final int b : bucket) {
                                if(a != b) {
                                    test.test(a, b);
                                }
                            }
                        }
                    }
                }
            }
        }
        return closest(found);
    }

    /**
     * @param done what would be unified: the two objects and what they refer to
     * @return what agrees and what differs, null if too little speaks for it
     */
    private PossibleMatch compare(final List<Work> done, final Map<Integer, Entity> entities) {
        final List<String> agreeing = new ArrayList<>(), differing = new ArrayList<>();
        int score = 0, support = 0;
        for(final Work pair : done) {
            final StringBuilder path = new StringBuilder();
            for(Work w=pair; w.cause!=null; w=w.cause) {
                path.insert(0, attributeOf(w) + ".");
            }
            final Entity first = entities.get(find(pair.a)), second = entities.get(find(pair.b));
            if(first == second) { //they refer to the same already
                path.setLength(path.length() - 1);
                agreeing.add(path + " " + first.getLabel());
                score += 4;
                ++support;
                continue;
            }
            final int type = groups[find(pair.a)].typeIndex;
            for(int f=0; f<identifying[type].length; ++f) {
                final String name = attributes.get(type).get(f);
                final List<StatedValue> x = first.getValues(name), y = second.getValues(name);
                if(x.isEmpty() || y.isEmpty()) {
                    continue;
                }
                final StatedValue common = common(x, y);
                if(common != null) {
                    agreeing.add(path + name + " " + common);
                    score += identifying[type][f] ? 4 : 1;
                    support += identifying[type][f] ? 1 : 0;
                } else {
                    differing.add(path + name + ": " + join(x) + " / " + join(y));
                    final String nx = normalize(x.get(0).getValue()), ny = normalize(y.get(0).getValue());
                    score += similarity.fold(nx).equals(similarity.fold(ny)) ? 3 : 2;
                }
            }
        }
        return differing.size() > support + 1 ? null : new PossibleMatch(
                entities.get(find(done.get(0).a)), entities.get(find(done.get(0).b)), agreeing, differing, score);
    }

    /** @return the value both have, null if none */
    private static StatedValue common(final List<StatedValue> a, final List<StatedValue> b) {
        for(final StatedValue x : a) {
            for(final StatedValue y : b) {
                if(normalize(x.getValue()).equals(normalize(y.getValue()))) {
                    return y;
                }
            }
        }
        return null;
    }

    private static String join(final List<StatedValue> values) {
        final StringJoiner joiner = new StringJoiner("|");
        values.forEach(value -> joiner.add(value.toString()));
        return joiner.toString();
    }

    /**
     * @return the matches that are among the closest {@link #MAX_POSSIBLE} of
     *         both entities, the closest first: "Johann" fits a hundred
     *         persons, listing them all would help nobody
     */
    private static List<PossibleMatch> closest(final List<PossibleMatch> matches) {
        final List<PossibleMatch> sorted = new ArrayList<>(matches);
        sorted.sort((p, q) -> Integer.compare(q.getScore(), p.getScore()));
        final Map<Entity, List<PossibleMatch>> byEntity = new HashMap<>();
        for(final PossibleMatch match : sorted) {
            byEntity.computeIfAbsent(match.getFirst(), k -> new ArrayList<>()).add(match);
            byEntity.computeIfAbsent(match.getSecond(), k -> new ArrayList<>()).add(match);
        }
        final Set<PossibleMatch> dropped = new HashSet<>();
        for(final List<PossibleMatch> list : byEntity.values()) {
            if(list.size() > MAX_POSSIBLE) {
                final int limit = list.get(MAX_POSSIBLE).getScore();
                list.stream().filter(match -> match.getScore() <= limit).forEach(dropped::add);
            }
        }
        sorted.removeAll(dropped);
        return sorted;
    }



    private KnowledgeGraph build() {
        final Map<Integer, List<Integer>> byRoot = new LinkedHashMap<>();
        for(int i=0; i<parent.length; ++i) {
            byRoot.computeIfAbsent(find(i), k -> new ArrayList<>()).add(i);
        }

        final Map<Integer, List<Link>> linksByRoot = new HashMap<>();
        for(final Link link : links) {
            linksByRoot.computeIfAbsent(find(nodeByKey.get(link.getFirst().getKey())),
                    k -> new ArrayList<>()).add(link);
        }

        final Map<Integer, Entity> entities = new LinkedHashMap<>();
        final Map<Integer, int[]> entityAttributes = new HashMap<>();
        for(final Map.Entry<Integer, List<Integer>> entry : byRoot.entrySet()) {
            final String typeName = typeNames.get(groups[entry.getKey()].typeIndex);
            final List<String> typeAttributes = attributes.get(groups[entry.getKey()].typeIndex);
            final Type objectType = schema.getObjectType(typeName);
            final List<Member> members = new ArrayList<>();
            for(final int node : entry.getValue()) {
                members.add(nodes.get(node));
            }

            //the object type's attributes and those of the members
            final int[] index = new int[typeAttributes.size()];
            final List<String> names = new ArrayList<>();
            final List<List<StatedValue>> values = new ArrayList<>();
            for(int f=0; f<typeAttributes.size(); ++f) {
                final String attribute = typeAttributes.get(f);
                boolean shown = objectType!=null && objectType.getAttribute(attribute)!=null;
                final Map<String, StatedValue> distinctValues = new LinkedHashMap<>();
                for(final int node : entry.getValue()) {
                    final Member member = nodes.get(node);
                    final Object value = member.getInstance().get(attribute);
                    shown |= value != null;
                    if(value!=null && !(value instanceof Reference)) {
                        distinctValues.computeIfAbsent(nodeValues[node][f][0],
                                k -> new StatedValue((String)value)).add(member);
                    }
                }
                index[f] = shown ? names.size() : -1;
                if(shown) {
                    names.add(attribute);
                    values.add(new ArrayList<>(distinctValues.values()));
                }
            }
            entities.put(entry.getKey(), new Entity(typeName, names, members, values,
                    linksByRoot.getOrDefault(entry.getKey(), Collections.<Link>emptyList())));
            entityAttributes.put(entry.getKey(), index);
        }

        //normally one target per attribute, all members' targets were unified
        for(final Map.Entry<Integer, List<Integer>> entry : byRoot.entrySet()) {
            final Entity entity = entities.get(entry.getKey());
            final int[] index = entityAttributes.get(entry.getKey());
            for(final int node : entry.getValue()) {
                final int[] references = nodeReferences[node];
                for(int f=0; f<references.length; ++f) {
                    if(references[f] >= 0) { //the member has it, so it's shown
                        entity.addReference(index[f], entities.get(find(references[f])),
                                nodes.get(node).getPage());
                    }
                }
            }
        }

        return new KnowledgeGraph(new ArrayList<>(entities.values()),
                evidenceCount, () -> findPossible(entities));
    }
}
