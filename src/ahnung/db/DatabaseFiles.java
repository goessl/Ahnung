package ahnung.db;

import java.io.File;
import java.io.IOException;
import java.util.Objects;



/**
 * Where a database is stored: in several files of its name with different
 * endings. A new one gets a folder of its name for them.
 */
public final class DatabaseFiles {

    /** The file every database has. */
    static final String ENDING = ".script";

    private final File folder;
    private final String name;



    private DatabaseFiles(final File folder, final String name) {
        this.folder = folder;
        this.name = name;
    }

    /** Several paths lead to a file: it has to be known that it's the same database. */
    private static File canonical(final File file) {
        try {
            return file.getCanonicalFile();
        } catch(final IOException ex) {
            return file.getAbsoluteFile();
        }
    }

    /** @param folder of the new database, its name is the database's */
    public static DatabaseFiles inNewFolder(final File folder) {
        final File canonical = canonical(folder);
        return new DatabaseFiles(canonical, canonical.getName());
    }

    /**
     * @param selected any file of a database, or the folder with only its files
     * @return the database, null if there is none
     */
    public static DatabaseFiles find(final File selected) {
        if(!selected.isDirectory()) {
            final File file = canonical(selected);
            final DatabaseFiles found = new DatabaseFiles(file.getParentFile(), withoutEnding(file.getName()));
            return found.exist() ? found : null;
        }
        final String[] names = selected.list((folder, name) -> name.endsWith(ENDING));
        return names!=null && names.length==1 ? find(new File(selected, names[0])) : null;
    }

    /** Only the endings of a database are cut: "St. Georgen" has none. */
    static String withoutEnding(final String fileName) {
        return fileName.replaceFirst("\\.(script|properties|data|log|lobs|backup|lck|tmp|guard)$", "");
    }



    /** @return the database's name for the user */
    public String getName() {
        return name;
    }

    public File getFolder() {
        return folder;
    }

    public boolean exist() {
        return new File(folder, name + ENDING).isFile();
    }

    /** @return whether HSQLDB would misread the path: it's part of the address with the settings */
    boolean isUnusable() {
        final String path = getPath();
        return path.contains(";") || path.contains("${");
    }

    /** @return the files' path without their endings */
    String getPath() {
        return new File(folder, name).getPath();
    }



    @Override
    public int hashCode() {
        return Objects.hash(folder, name);
    }

    @Override
    public boolean equals(final Object obj) {
        if(this == obj) {
            return true;
        }
        if(obj==null || getClass()!=obj.getClass()) {
            return false;
        }
        final DatabaseFiles other = (DatabaseFiles)obj;
        return folder.equals(other.folder) && name.equals(other.name);
    }

    @Override
    public String toString() {
        return getPath();
    }
}
