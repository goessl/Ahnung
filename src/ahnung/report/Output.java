package ahnung.report;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;



/** A new folder and the files written to it, to delete them if the report isn't finished. */
final class Output {

    private final Path folder;
    /** the last one first */
    private final Deque<Path> created = new ArrayDeque<>();
    /** lower case, for file systems ignoring it */
    private final Set<String> names = new HashSet<>();



    /** @throws IOException e.g. if the folder exists already */
    Output(final Path folder) throws IOException {
        this.folder = folder;
        Files.createDirectory(folder);
        created.push(folder);
    }



    Path getFolder() {
        return folder;
    }

    /**
     * @param name relative, with / if it's in a folder
     * @return where to write it
     */
    Path file(final String name) throws IOException {
        final Path file = folder.resolve(name);
        if(!Files.exists(file.getParent())) {
            Files.createDirectory(file.getParent());
            created.push(file.getParent());
        }
        created.push(file);
        return file;
    }

    /**
     * @param name relative, without ending
     * @return a name for a new file: this one, or with a number if it's taken
     */
    String unique(final String name, final String ending) {
        String unique = name + ending;
        for(int i=2; !names.add(unique.toLowerCase(Locale.ROOT)); ++i) {
            unique = name + "-" + i + ending;
        }
        return unique;
    }

    /** Deletes what was written, nothing else. */
    void delete() {
        while(!created.isEmpty()) {
            try {
                Files.deleteIfExists(created.pop());
            } catch(final IOException ex) {
                //e.g. open in another program: the rest is deleted
            }
        }
    }
}
