package ahnung.report;

import ahnung.db.Stored;
import ahnung.evidence.Evidence;
import ahnung.evidence.Page;
import ahnung.graph.Decision;
import ahnung.graph.KnowledgeGraph;
import ahnung.graph.Merger;
import ahnung.schema.Schema;
import ahnung.schema.TypeColors;
import java.awt.Color;
import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;



/**
 * Everything a database has, written to a new folder for people to read:
 * a page for any browser, all images as they are, the marked ink and the
 * schema. It's kept as it was when this was created, so it can be written in
 * the background.
 */
public final class Report {

    /** The file to open. */
    public static final String PAGE = "report.html";
    static final String SCHEMA_FILE = "types.schema";

    @FunctionalInterface
    public interface Progress {
        /**
         * @param done how many pages are done
         * @throws CancellationException to stop, what was written is deleted
         */
        void at(int done, int all) throws CancellationException;
    }

    private final String name;
    private final Schema schema;
    private final Map<String, Color> colors;
    private final List<Evidence> evidence;
    private final List<Decision> decisions;



    /** @param name of the database */
    public Report(final String name, final Schema schema, final Collection<Evidence> evidence,
                  final Collection<Decision> decisions) {
        this.name = name;
        this.schema = schema;
        this.evidence = Collections.unmodifiableList(new ArrayList<>(evidence));
        this.decisions = Collections.unmodifiableList(new ArrayList<>(decisions));
        colors = new HashMap<>(TypeColors.of(schema));
        for(final Evidence e : evidence) {
            for(final Page page : e.getPages()) {
                page.getSnippet().getInstances().forEach(
                        instance -> colors.computeIfAbsent(instance.getType(), TypeColors::ofUnknown));
            }
        }
    }



    /**
     * @param folder where to write it, must not exist
     * @param stored how many of each kind the database has, to check whether all were written
     * @return the kinds of which some are missing, normally none
     * @throws IOException if reading an image or writing failed, then
     *         nothing is left of it
     * @throws CancellationException as the progress does, likewise
     */
    public List<Stored> write(final Path folder, final Map<Stored, Integer> stored, final Progress progress)
            throws IOException, CancellationException {
        final Output output = new Output(folder);
        boolean finished = false;
        try {
            final KnowledgeGraph graph = Merger.merge(schema, evidence, decisions);
            final Numbers numbers = new Numbers(schema, evidence, graph.getEntities());
            final int pages = evidence.stream().mapToInt(e -> e.getPages().size()).sum();
            final Map<Page, Pictures> pictures = new IdentityHashMap<>();
            for(final Evidence e : evidence) {
                for(final Page page : e.getPages()) {
                    progress.at(pictures.size(), pages);
                    pictures.put(page, Pictures.write(e, page, numbers, output));
                }
            }
            progress.at(pages, pages);
            Files.write(output.file(SCHEMA_FILE), schema.toText().getBytes(StandardCharsets.UTF_8));
            final List<Stored> missing;
            try(final Writer out = Files.newBufferedWriter(output.file(PAGE), StandardCharsets.UTF_8)) {
                final ReportPage page = new ReportPage(name, LocalDateTime.now(), schema, colors, evidence, decisions,
                        graph, stored, pictures, numbers, out);
                page.write();
                missing = page.getMissing();
            }
            finished = true;
            return missing;
        } finally {
            if(!finished) {
                output.delete();
            }
        }
    }
}
