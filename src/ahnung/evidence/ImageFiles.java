package ahnung.evidence;

import ahnung.Question;
import ahnung.Storing;
import betterswing.blobs.ImmutableBlob;
import betterswing.blobs.ImmutableFileBlob;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics2D;
import java.awt.Transparency;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.filechooser.FileNameExtensionFilter;



/**
 * Choosing, reading and saving the image files of evidence; the file
 * choosers start in the directory used last.
 */
public final class ImageFiles {
    private ImageFiles() { }

    private static final FileNameExtensionFilter FILE_FILTER =
            new FileNameExtensionFilter("Image files", ImageIO.getReaderFileSuffixes());
    private static File directory = null;



    /**
     * @return the image, null if there is none or it isn't readable
     */
    static BufferedImage read(final Image image) {
        if(image==null || image.isNone()) {
            return null;
        }
        try {
            return decode(image.read());
        } catch(final IOException ex) {
            return null; //the database is gone
        }
    }

    /**
     * @param data the bytes of an image
     * @return the image as Ahnung shows it, null if it isn't readable
     */
    public static BufferedImage decode(final ImmutableBlob data) {
        try(final InputStream in = data.getStream()) {
            return asShown(ImageIO.read(new MemoryCacheImageInputStream(in))); //else cached in a file
        } catch(final IOException | RuntimeException ex) { //some readers throw any on damaged images
            return null;
        }
    }

    /**
     * Grey images are read with another brightness than they are shown with,
     * and the colour of transparent pixels isn't seen: neither may count when
     * ink is detected.
     *
     * @return the image in opaque colours, on white
     */
    private static BufferedImage asShown(final BufferedImage image) {
        if(image==null || image.getTransparency()==Transparency.OPAQUE
                && image.getColorModel().getNumColorComponents()==3) {
            return image;
        }
        final BufferedImage shown = new BufferedImage(image.getWidth(), image.getHeight(),
                BufferedImage.TYPE_3BYTE_BGR);
        final Graphics2D g = shown.createGraphics();
        g.drawImage(image, 0, 0, Color.WHITE, null);
        g.dispose();
        return shown;
    }

    /** @return the existing files the user chooses, empty if cancelled */
    private static List<File> chooseFiles(final Component parent, final boolean several) {
        final JFileChooser chooser = new JFileChooser(directory);
        chooser.setFileFilter(FILE_FILTER);
        chooser.setMultiSelectionEnabled(several);
        if(chooser.showOpenDialog(parent) != JFileChooser.APPROVE_OPTION) {
            return Collections.emptyList();
        }
        directory = chooser.getCurrentDirectory();
        final List<File> files = new ArrayList<>();
        for(final File file : several ? chooser.getSelectedFiles() : new File[]{chooser.getSelectedFile()}) {
            if(file.isFile() && file.canRead()) {
                files.add(file);
            } else {
                JOptionPane.showMessageDialog(parent, "“" + file + "” can't be read.", "Images",
                        JOptionPane.ERROR_MESSAGE);
            }
        }
        return files;
    }

    /**
     * Lets the user choose an image file and reads it.
     *
     * @return the image, null if cancelled or if reading fails: the user was told why
     */
    static ImmutableFileBlob chooseImage(final Component parent) {
        for(final File file : chooseFiles(parent, false)) {
            try {
                return new ImmutableFileBlob(file);
            } catch(final IOException | InvalidPathException ex) {
                Storing.showError(parent, "Reading " + file.getName() + " failed", ex);
            }
        }
        return null;
    }

    /**
     * Lets the user choose image files. They are read when they are needed:
     * the scans of a whole book don't fit into memory.
     *
     * @return a new page for each, in the order of the files; empty if cancelled
     */
    public static List<Page> choosePages(final Component parent) {
        final List<Page> pages = new ArrayList<>();
        for(final File file : chooseFiles(parent, true)) {
            pages.add(new Page(file));
        }
        return pages;
    }

    /** Lets the user save the image as a file. */
    static void save(final Component parent, final String name, final Image image) {
        if(image==null || image.isNone()) {
            JOptionPane.showMessageDialog(parent, "No file loaded!",
                    "Nothing to save", JOptionPane.ERROR_MESSAGE);
            return;
        }
        final JFileChooser chooser = new JFileChooser(directory);
        chooser.setSelectedFile(new File(directory, name!=null ? name : ""));
        if(chooser.showSaveDialog(parent) == JFileChooser.APPROVE_OPTION) {
            directory = chooser.getCurrentDirectory();
            final File file = chooser.getSelectedFile();
            if(file.exists() && !Question.confirmReplace(parent, "Save image", file.getName())) {
                return;
            }
            try(final InputStream in = image.read().getStream()) {
                Files.copy(in, file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            } catch(final IOException | InvalidPathException ex) { //e.g. a name with a colon
                Storing.showError(parent, "Saving " + file.getName() + " failed", ex);
            }
        }
    }
}
