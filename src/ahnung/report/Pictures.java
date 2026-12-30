package ahnung.report;

import ahnung.evidence.Evidence;
import ahnung.evidence.ImageFiles;
import ahnung.evidence.Instance;
import ahnung.evidence.Page;
import ahnung.ink.Ink;
import betterswing.blobs.ImmutableBlob;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;



/**
 * The files written for one page: its image as it is, a smaller one to show
 * if it's large, and the marked ink, that of its document too. The names are
 * relative to the report.
 */
final class Pictures {

    /** Larger images are shown smaller. */
    private static final int MAX_SIZE = 1400;
    /** What browsers show, by the names of Java's image readers. */
    private static final Set<String> SHOWN_FORMATS = new HashSet<>(Arrays.asList("jpeg", "png", "gif", "bmp"));

    /** The files of one value's ink. */
    static final class InkFiles {
        /** the part of the image with the ink, null if there is no image there */
        final String cutOut;
        /** the ink, black on white */
        final String ink;

        InkFiles(final String cutOut, final String ink) {
            this.cutOut = cutOut;
            this.ink = ink;
        }
    }



    /** null if there is no image */
    String file = null;
    /** e.g. "JPEG", null if unknown */
    String format = null;
    long length = 0;
    /** hexadecimal, null if there is no image */
    String sha256 = null;
    /** in pixels, 0 if the image can't be read */
    int width = 0, height = 0;
    /** the image to show, null if it can't be */
    String shown = null;
    /** of the values of the page and of the document it's in, by their id and the attribute */
    private final Map<String, Map<String, InkFiles>> evidenceInk = new HashMap<>();
    /** of the values of its objects, by their number and the attribute */
    private final Map<Integer, Map<String, InkFiles>> objectInk = new HashMap<>();



    private Pictures() { }

    /**
     * @param evidence the page itself or the document it's in
     * @throws IOException if the image can't be read from the database, or a file not be written
     */
    static Pictures write(final Evidence evidence, final Page page, final Numbers numbers, final Output output)
            throws IOException {
        final Pictures pictures = new Pictures();
        final String number = numbers.of(page);
        final BufferedImage image = page.getImage().isNone() ? null : pictures.writeImage(page, number, output);
        pictures.evidenceInk.put(page.getId(), writeInk(image, page.getInk(), number, output));
        if(evidence != page) {
            pictures.evidenceInk.put(evidence.getId(),
                    writeInk(image, evidence.getInkOn(page), numbers.of(evidence), output));
        }
        for(final Instance instance : page.getSnippet().getInstances()) {
            pictures.objectInk.put(instance.getId(),
                    writeInk(image, instance.getInk(), number + "-" + instance.getId(), output));
        }
        return pictures;
    }

    /**
     * @param image null if there is none
     * @param ink by attribute
     * @param number of the evidence or object, e.g. "E12", "E12.3" or "E12-3"
     * @return the files by attribute
     */
    private static Map<String, InkFiles> writeInk(final BufferedImage image, final Map<String, Ink> ink,
                                                  final String number, final Output output) throws IOException {
        final Map<String, InkFiles> files = new HashMap<>();
        for(final Map.Entry<String, Ink> entry : ink.entrySet()) {
            files.put(entry.getKey(), writeInk(image, entry.getValue(),
                    "ink/" + number + "-" + entry.getKey().replaceAll("[^A-Za-z0-9]+", "_"), output));
        }
        return files;
    }

    /** @return the image, null if it can't be read */
    private BufferedImage writeImage(final Page page, final String number, final Output output)
            throws IOException {
        final ImmutableBlob blob = page.getImage().read();
        final String name = formatName(blob);
        format = name!=null ? name.toUpperCase(Locale.ROOT) : null;
        length = blob.getLength();
        file = output.unique("images/" + number, ending(name, page.getValues().get(Evidence.FILE_NAME)));
        final MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch(final NoSuchAlgorithmException ex) {
            throw new IllegalStateException("Every Java has it", ex);
        }
        try(final InputStream in = new DigestInputStream(blob.getStream(), digest)) {
            Files.copy(in, output.file(file));
        }
        final StringBuilder hex = new StringBuilder();
        for(final byte b : digest.digest()) {
            hex.append(String.format("%02x", b));
        }
        sha256 = hex.toString();

        final BufferedImage image = ImageFiles.decode(blob);
        if(image != null) {
            width = image.getWidth();
            height = image.getHeight();
            if(Math.max(width, height)<=MAX_SIZE && SHOWN_FORMATS.contains(name)) {
                shown = file;
            } else {
                shown = output.unique("previews/" + number, ".jpg");
                write(fit(image), "jpg", shown, output);
            }
        }
        return image;
    }

    /** @return the name of the reader for it in lower case, null if there is none */
    private static String formatName(final ImmutableBlob blob) {
        try(final InputStream in = blob.getStream();
            final ImageInputStream stream = new MemoryCacheImageInputStream(in)) {
            final Iterator<ImageReader> readers = ImageIO.getImageReaders(stream);
            return readers.hasNext() ? readers.next().getFormatName().toLowerCase(Locale.ROOT) : null;
        } catch(final IOException | RuntimeException ex) {
            return null;
        }
    }

    /** @return e.g. ".jpg": that of the format, else that of the file's name, null if unknown */
    private static String ending(final String format, final String name) {
        if(format != null) {
            return "." + (format.equals("jpeg") ? "jpg" : format.replaceAll("[^a-z0-9]", ""));
        }
        final String own = name!=null ? name.substring(name.lastIndexOf('.') + 1) : "";
        return own.matches("[A-Za-z0-9]{1,5}") && own.length()<name.length() ? "." + own : ".bin";
    }

    private static InkFiles writeInk(final BufferedImage image, final Ink ink, final String name,
                                     final Output output) throws IOException {
        final String inkFile = output.unique(name + "-ink", ".png");
        Files.write(output.file(inkFile), ink.getPng());
        if(image == null) {
            return new InkFiles(null, inkFile);
        }
        final Rectangle bounds = ink.getBounds();
        final int margin = Math.max(8, bounds.height / 4);
        bounds.grow(margin, margin);
        final Rectangle part = bounds.intersection(new Rectangle(image.getWidth(), image.getHeight()));
        if(part.isEmpty()) { //the image was replaced by another one
            return new InkFiles(null, inkFile);
        }
        final String cutOut = output.unique(name, ".png");
        write(fit(image.getSubimage(part.x, part.y, part.width, part.height)), "png", cutOut, output);
        return new InkFiles(cutOut, inkFile);
    }

    private static void write(final BufferedImage image, final String format, final String name,
                              final Output output) throws IOException {
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try(final ImageOutputStream out = new MemoryCacheImageOutputStream(bytes)) { //ImageIO's own caches are files
            if(!ImageIO.write(image, format, out)) {
                throw new IOException("No writer for " + format);
            }
        }
        Files.write(output.file(name), bytes.toByteArray());
    }

    /** @return the image in opaque colours, at most as large as shown; halved step by step, else thin ink vanishes */
    private static BufferedImage fit(final BufferedImage image) {
        final double scale = Math.min(1, (double)MAX_SIZE / Math.max(image.getWidth(), image.getHeight()));
        final int width = Math.max(1, (int)Math.round(image.getWidth() * scale));
        final int height = Math.max(1, (int)Math.round(image.getHeight() * scale));
        BufferedImage result = image;
        do {
            result = scaled(result, Math.max(width, result.getWidth() / 2), Math.max(height, result.getHeight() / 2));
        } while(result.getWidth()>width || result.getHeight()>height);
        return result;
    }

    private static BufferedImage scaled(final BufferedImage image, final int width, final int height) {
        final BufferedImage result = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        final Graphics2D g = result.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(image, 0, 0, width, height, Color.WHITE, null);
        g.dispose();
        return result;
    }



    /** @return the files of the ink on this page of a value of the page or its document, null if there is none */
    InkFiles getInk(final Evidence evidence, final String attribute) {
        return evidenceInk.get(evidence.getId()).get(attribute);
    }

    /** @return the files of the value's ink, null if it has none */
    InkFiles getInk(final Instance instance, final String attribute) {
        return objectInk.get(instance.getId()).get(attribute);
    }
}
