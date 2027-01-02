// Creates the example database examples/Huber family: an invented family with
// church books, a letter, a photograph and what they state. It replaces the one
// there, e.g. when the format of the databases changed. Not part of the build.
//
// Build Ahnung, then from the project folder:
//   mkdir build\doc
//   javac -encoding UTF-8 -d build\doc -cp "dist\Ahnung.jar;dist\lib\*" doc\*.java
//   java -cp "build\doc;dist\Ahnung.jar;dist\lib\*" Example
import ahnung.db.AhnungDatabase;
import ahnung.db.DatabaseFiles;
import ahnung.evidence.Document;
import ahnung.evidence.Evidence;
import ahnung.evidence.Instance;
import ahnung.evidence.Page;
import ahnung.evidence.PageInk;
import ahnung.evidence.Reference;
import ahnung.evidence.Snippet;
import ahnung.graph.Decision;
import ahnung.graph.InstanceKey;
import ahnung.ink.Bitmap;
import ahnung.ink.Ink;
import ahnung.schema.Schema;
import betterswing.blobs.ImmutableFileBlob;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Polygon;
import java.awt.RadialGradientPaint;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;



/** The pages of the example and the database made of them. */
public final class Example {

    static final File FOLDER = new File("examples", "Huber family");

    /** Those of the genealogy schema, and what these records have besides. */
    static final String EVIDENCE_TYPES =
              "type ChurchBook { Text name, Text parish, Text signature }\n"
            + "type BookPage { Text page }\n"
            + "type Letter { Text name, Text sender, Text written }\n"
            + "type Photograph { Text name, Text taken }";
    static final String OBJECT_TYPES =
              "type Person { Text forename, Text surname, Text~ religion, Occupation occupation,"
                         + " Event birth, Event death, Person father, Person mother }\n"
            + "type Occupation { Text title }\n"
            + "type Event { Date timestamp, Location location, Address address }\n"
            + "type Location { Text name }\n"
            + "type Marriage { Event event, Person= groom, Person= bride }\n"
            + "type Date { Text~ year, Text~ month, Text~ day }\n"
            + "type Address { Text street, Text~ number, Text~ city }";

    private Example() { }



    // ---- what is written on the pages

    private static final int WIDTH = 700, HEIGHT = 900;
    private static final Color INK = new Color(0x40, 0x2c, 0x1c);
    /** a copperplate hand, else any italics */
    private static final Font SCRIPT = Arrays.asList(GraphicsEnvironment.getLocalGraphicsEnvironment()
            .getAvailableFontFamilyNames()).contains("Edwardian Script ITC")
            ? new Font("Edwardian Script ITC", Font.PLAIN, 60) : new Font(Font.SERIF, Font.ITALIC, 36);

    /** A line of writing. */
    private static final class Line {
        final String text;
        final int x, y;
        final Font font;

        Line(final String text, final int x, final int y, final Font font) {
            this.text = text;
            this.x = x;
            this.y = y;
            this.font = font;
        }

        /** Writes only that part of the line, where it is in the whole one. */
        void write(final Graphics2D g, final String part) {
            final GlyphVector glyphs = font.createGlyphVector(new FontRenderContext(null, true, true), text);
            final int start = text.indexOf(part);
            if(start < 0) {
                throw new IllegalArgumentException("“" + part + "” isn't in “" + text + "”");
            }
            for(int i=start; i<start+part.length(); ++i) {
                g.fill(glyphs.getGlyphOutline(i, x, y));
            }
        }
    }

    /** A value and where it's written. */
    private static final class Written {
        final String value, part;
        final int line;

        Written(final String value, final int line, final String part) {
            this.value = value;
            this.line = line;
            this.part = part;
        }
    }

    /** @return a value written like this on the line, the first is 0 */
    private static Written at(final int line, final String value) {
        return new Written(value, line, value);
    }

    /** @return a value written differently on the line, e.g. the month 1 as Jänner */
    private static Written at(final int line, final String value, final String part) {
        return new Written(value, line, part);
    }

    private static Reference to(final int object) {
        return new Reference(object);
    }

    /** An image with writing on it. */
    static final class Scan {
        private final BufferedImage image;
        private final List<Line> lines;

        private Scan(final BufferedImage image, final List<Line> lines) {
            this.image = image;
            this.lines = lines;
        }

        /** @return the ink of that part of a line, the first is 0 */
        Ink ink(final int line, final String part) {
            final BufferedImage alone = new BufferedImage(image.getWidth(), image.getHeight(),
                    BufferedImage.TYPE_INT_RGB);
            final Graphics2D g = graphics(alone);
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, alone.getWidth(), alone.getHeight());
            g.setColor(Color.BLACK);
            lines.get(line).write(g, part);
            g.dispose();
            return Ink.of(Bitmap.fromImage(alone), 0, 0);
        }

        /** @return the image as a JPEG */
        ImmutableFileBlob file(final String name) throws IOException {
            final ImageWriter writer = ImageIO.getImageWritersByFormatName("jpg").next();
            final ImageWriteParam quality = writer.getDefaultWriteParam();
            quality.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            quality.setCompressionQuality(0.85f);
            final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try(final MemoryCacheImageOutputStream out = new MemoryCacheImageOutputStream(bytes)) {
                writer.setOutput(out);
                writer.write(null, new IIOImage(image, null, null), quality);
            } finally {
                writer.dispose();
            }
            return new ImmutableFileBlob(name, bytes.toByteArray());
        }

        /** @param values attribute, its value, …; what is {@link Written} gets its ink */
        private Page page(final String fileName, final String type, final Object... values) throws IOException {
            final Page page = new Page(file(fileName));
            final Map<String, String> all = new LinkedHashMap<>();
            values(values).forEach((attribute, value) -> all.put(attribute, (String)value));
            all.putAll(page.getValues()); //the file's name
            return page.withType(type, all).withInk(ink(values));
        }

        /** @param values attribute, its value or reference, …; what is {@link Written} gets its ink */
        private Instance object(final int id, final String type, final Object... values) {
            return new Instance(id, type, values(values), ink(values), null);
        }

        private Map<String, Ink> ink(final Object... values) {
            final Map<String, Ink> ink = new LinkedHashMap<>();
            for(int i=0; i<values.length; i+=2) {
                if(values[i+1] instanceof Written) {
                    final Written written = (Written)values[i+1];
                    ink.put((String)values[i], ink(written.line, written.part));
                }
            }
            return ink;
        }
    }

    private static Map<String, Object> values(final Object... values) {
        final Map<String, Object> result = new LinkedHashMap<>();
        for(int i=0; i<values.length; i+=2) {
            result.put((String)values[i], values[i+1] instanceof Written ? ((Written)values[i+1]).value : values[i+1]);
        }
        return result;
    }

    private static Snippet objects(final Instance... instances) {
        return new Snippet(Arrays.asList(instances));
    }



    // ---- how the pages look

    private static Graphics2D graphics(final BufferedImage image) {
        final Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        return g;
    }

    /** Fills it with old paper, darker at the edges. */
    private static void paper(final Graphics2D g, final int width, final int height, final Color color,
                              final Random random) {
        g.setColor(color);
        g.fillRect(0, 0, width, height);
        for(int i=0; i<14; ++i) { //stains
            g.setPaint(new RadialGradientPaint(random.nextInt(width), random.nextInt(height),
                    60 + random.nextInt(200), new float[]{0, 1},
                    new Color[]{new Color(150, 105, 50, 26), new Color(150, 105, 50, 0)}));
            g.fillRect(0, 0, width, height);
        }
        g.setPaint(new RadialGradientPaint(width / 2, height / 2, Math.max(width, height) * 0.71f,
                new float[]{0.55f, 1}, new Color[]{new Color(110, 70, 30, 0), new Color(110, 70, 30, 90)}));
        g.fillRect(0, 0, width, height);
    }

    private static void grain(final BufferedImage image, final Random random) {
        for(int y=0; y<image.getHeight(); ++y) {
            for(int x=0; x<image.getWidth(); ++x) {
                final int noise = (int)(random.nextGaussian() * 4);
                int rgb = 0;
                for(int shift=0; shift<24; shift+=8) {
                    rgb |= Math.max(0, Math.min(255, (image.getRGB(x, y) >> shift & 255) + noise)) << shift;
                }
                image.setRGB(x, y, rgb);
            }
        }
    }

    private static List<Line> lines(final int first, final int distance, final String... texts) {
        final List<Line> lines = new ArrayList<>();
        for(final String text : texts) {
            lines.add(new Line(text, 60, first + distance * lines.size(), SCRIPT));
        }
        return lines;
    }

    /** @param color of the paper */
    private static Scan write(final Color color, final boolean ruled, final Rectangle blot, final List<Line> lines) {
        final Random random = new Random(lines.get(lines.size() - 1).text.hashCode()); //the same each time
        final BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        final Graphics2D g = graphics(image);
        paper(g, WIDTH, HEIGHT, color, random);
        g.setColor(new Color(150, 90, 70, 70));
        for(int y=135; ruled && y<=817; y+=62) {
            g.drawLine(40, y, WIDTH - 40, y);
        }
        g.setColor(INK);
        lines.forEach(line -> line.write(g, line.text));
        for(int i=0; blot!=null && i<40; ++i) {
            final double angle = random.nextDouble() * 2 * Math.PI, far = i<12 ? 0.35 : 0.5 + random.nextDouble() * 0.6;
            final int size = i<12 ? blot.height * 3 / 5 : 2 + random.nextInt(6);
            g.fillOval((int)(blot.getCenterX() + Math.cos(angle) * far * blot.width / 2) - size / 2,
                    (int)(blot.getCenterY() + Math.sin(angle) * far * blot.height / 2) - size / 2, size, size);
        }
        g.dispose();
        grain(image, random);
        return new Scan(image, lines);
    }

    /** @return a page of a church book */
    static Scan register(final String... lines) {
        return write(new Color(0xf0, 0xe6, 0xcc), true, null, lines(126, 62, lines));
    }

    private static Scan letter(final String... lines) {
        return write(new Color(0xf6, 0xf1, 0xe4), false, null, lines(180, 74, lines));
    }

    /** @return the cover of a book, the first line is its title */
    private static Scan cover(final String... texts) {
        final BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        final Random random = new Random(1);
        final Graphics2D g = graphics(image);
        paper(g, WIDTH, HEIGHT, new Color(0x8a, 0x68, 0x46), random);
        final Rectangle label = new Rectangle(110, 190, WIDTH - 220, 380);
        g.setColor(new Color(0xef, 0xe4, 0xc8));
        g.fill(label);
        g.setColor(INK);
        g.drawRect(label.x + 12, label.y + 12, label.width - 24, label.height - 24);
        final List<Line> lines = new ArrayList<>();
        for(final String text : texts) {
            final Font font = lines.isEmpty() ? SCRIPT.deriveFont(SCRIPT.getSize2D() * 1.5f) : SCRIPT;
            final int width = (int)font.getStringBounds(text, new FontRenderContext(null, true, true)).getWidth();
            lines.add(new Line(text, (WIDTH - width) / 2, label.y + 110 + 78 * lines.size(), font));
        }
        lines.forEach(line -> line.write(g, line.text));
        g.dispose();
        grain(image, random);
        return new Scan(image, lines);
    }

    /** @return a drawn photograph of a house, with what is written below it */
    private static Scan photograph(final String caption) {
        final int width = 900, height = 700, border = 45, ground = 480;
        final Random random = new Random(2);
        final BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        final Graphics2D g = graphics(image);
        paper(g, width, height, new Color(0xee, 0xe6, 0xd4), random);
        final Line line = new Line(caption, 270, height - 42, SCRIPT);
        g.setColor(INK);
        line.write(g, caption);

        g.setClip(border, border, width - 2 * border, height - 155);
        g.setPaint(new GradientPaint(0, border, new Color(0xc9, 0xb7, 0x96), 0, ground, new Color(0xe6, 0xd9, 0xbd)));
        g.fillRect(0, 0, width, height);
        g.setColor(new Color(0xb3, 0x9f, 0x7e)); //hills
        g.fillOval(-250, 330, 800, 420);
        g.setColor(new Color(0xa5, 0x90, 0x6f));
        g.fillOval(380, 360, 850, 420);
        g.setPaint(new GradientPaint(0, ground, new Color(0x8c, 0x76, 0x55), 0, height, new Color(0x5e, 0x4b, 0x33)));
        g.fillRect(0, ground, width, height);
        g.setColor(new Color(0x4a, 0x39, 0x26)); //tree
        g.fillRect(727, 330, 16, 170);
        for(int i=0; i<60; ++i) {
            final int light = random.nextInt(30);
            g.setColor(new Color(0x55 + light, 0x44 + light, 0x2c + light));
            final int size = 40 + random.nextInt(35);
            g.fillOval(735 + (int)(random.nextGaussian() * 38) - size / 2,
                       275 + (int)(random.nextGaussian() * 45) - size / 2, size, size);
        }
        g.setColor(new Color(0xd8, 0xc9, 0xa9)); //house
        g.fillRect(230, 310, 380, 200);
        g.setColor(new Color(0x4e, 0x3a, 0x28));
        g.fillPolygon(new Polygon(new int[]{205, 270, 570, 635}, new int[]{315, 190, 190, 315}, 4));
        g.fillRect(500, 160, 34, 60);
        g.setColor(new Color(0x3c, 0x2d, 0x1f));
        g.fillRect(396, 400, 52, 110);
        for(final int x : new int[]{262, 326, 480, 544}) {
            g.setColor(new Color(0x45, 0x36, 0x27));
            g.fillRect(x, 365, 38, 56);
            g.setColor(new Color(0xc2, 0xb1, 0x90));
            g.fillRect(x + 17, 365, 4, 56);
            g.fillRect(x, 389, 38, 4);
        }
        g.dispose();
        grain(image, random);
        return new Scan(image, Collections.singletonList(line));
    }



    // ---- the pages and what they state

    private static Document baptisms() throws IOException {
        final Scan cover = cover("Taufbuch", "der Pfarre", "St. Andrä", "1815 bis 1850");
        final Page first = cover.page("Einband.jpg", null).withNote("The cover");

        final Scan a = register("Seite 12", "Paul Huber", "Sohn des Josef Huber, Weber,",
                "und der Anna geb. Steiner", "geb. 2. Jänner 1820", "zu St. Andrä", "Religion: rk");
        final Page paul = a.page("Taufe 1820.jpg", "BookPage", "page", at(0, "12"))
                .withNote("Paul Huber, son of Josef Huber, weaver, and of Anna née Steiner, born on 2 January 1820"
                        + " in St. Andrä, Roman Catholic")
                .withSnippet(objects(
                        a.object(1, "Person", "forename", at(1, "Paul"), "surname", at(1, "Huber"),
                                "religion", at(6, "rk"), "birth", to(2), "father", to(5), "mother", to(6)),
                        a.object(2, "Event", "timestamp", to(3), "location", to(4)),
                        a.object(3, "Date", "year", at(4, "1820"), "month", at(4, "1", "Jänner"),
                                "day", at(4, "2", "2.")),
                        a.object(4, "Location", "name", at(5, "St. Andrä")),
                        a.object(5, "Person", "forename", at(2, "Josef"), "surname", at(2, "Huber"),
                                "occupation", to(7)),
                        a.object(6, "Person", "forename", at(3, "Anna"), "surname", at(3, "Steiner")),
                        a.object(7, "Occupation", "title", at(2, "Weber"))));

        final Scan b = register("Seite 19", "Theresia", "Tochter des Franz Moser, Müller,",
                "geb. 8. Mai 1822", "zu St. Andrä", "Religion: rk");
        final Page theresia = b.page("Taufe 1822.jpg", "BookPage", "page", at(0, "19"))
                .withNote("Theresia, daughter of Franz Moser, miller, born on 8 May 1822 in St. Andrä, Roman Catholic."
                        + "\nThe surname is written only once: its ink is that of both persons.")
                .withSnippet(objects(
                        b.object(1, "Person", "forename", at(1, "Theresia"), "surname", at(2, "Moser"),
                                "religion", at(5, "rk"), "birth", to(2), "father", to(5)),
                        b.object(2, "Event", "timestamp", to(3), "location", to(4)),
                        b.object(3, "Date", "year", at(3, "1822"), "month", at(3, "5", "Mai"), "day", at(3, "8", "8.")),
                        b.object(4, "Location", "name", at(4, "St. Andrä")),
                        b.object(5, "Person", "forename", at(2, "Franz"), "surname", at(2, "Moser"),
                                "occupation", to(6)),
                        b.object(6, "Occupation", "title", at(2, "Müller"))));

        final Scan c = register("Seite 31", "Maria", "Tochter des Josef Huber, Weber,", "und der Anna geb. Steiner",
                "geb. 21. November 1826", "zu St. Andrä");
        final Page maria = c.page("Taufe 1826.jpg", "BookPage", "page", at(0, "31"))
                .withNote("Maria, daughter of Josef Huber, weaver, and of Anna née Steiner, born on 21 November 1826"
                        + " in St. Andrä")
                .withSnippet(objects(
                        c.object(1, "Person", "forename", at(1, "Maria"), "surname", at(2, "Huber"),
                                "birth", to(2), "father", to(5), "mother", to(6)),
                        c.object(2, "Event", "timestamp", to(3), "location", to(4)),
                        c.object(3, "Date", "year", at(4, "1826"), "month", at(4, "11", "November"),
                                "day", at(4, "21", "21.")),
                        c.object(4, "Location", "name", at(5, "St. Andrä")),
                        c.object(5, "Person", "forename", at(2, "Josef"), "surname", at(2, "Huber"),
                                "occupation", to(7)),
                        c.object(6, "Person", "forename", at(3, "Anna"), "surname", at(3, "Steiner")),
                        c.object(7, "Occupation", "title", at(2, "Weber"))));

        final Scan d = register("Seite 88", "Anton", "Sohn des Paul Huber, Weber,", "und der Theresia geb. Moser",
                "geb. 30. August 1846");
        final Page anton = d.page("Taufe 1846.jpg", "BookPage", "page", at(0, "88"))
                .withNote("Anton, son of Paul Huber, weaver, and of Theresia née Moser, born on 30 August 1846")
                .withSnippet(objects(
                        d.object(1, "Person", "forename", at(1, "Anton"), "surname", at(2, "Huber"),
                                "birth", to(2), "father", to(4), "mother", to(5)),
                        d.object(2, "Event", "timestamp", to(3)),
                        d.object(3, "Date", "year", at(4, "1846"), "month", at(4, "8", "August"),
                                "day", at(4, "30", "30.")),
                        d.object(4, "Person", "forename", at(2, "Paul"), "surname", at(2, "Huber"),
                                "occupation", to(6)),
                        d.object(5, "Person", "forename", at(3, "Theresia"), "surname", at(3, "Moser")),
                        d.object(6, "Occupation", "title", at(2, "Weber"))));

        final Map<String, PageInk> ink = new LinkedHashMap<>();
        ink.put(Evidence.NAME, new PageInk(first.getId(), cover.ink(0, "Taufbuch")));
        ink.put("parish", new PageInk(first.getId(), cover.ink(2, "St. Andrä")));
        return book("Taufbuch", "8421", first, paul, theresia, maria, anton).withPageInk(ink)
                .withNote("Baptisms");
    }

    private static Document marriages() throws IOException {
        final Scan a = register("Seite 13", "Paul Huber, Weber", "Sohn des Josef Huber", "mit Theresia Moser",
                "am 12. Mai 1845", "Zeuge: Johann Gruber, Weber");
        final Page paul = a.page("Trauung 1845.jpg", "BookPage", "page", at(0, "13"))
                .withNote("Paul Huber, weaver, son of Josef Huber, married Theresia Moser on 12 May 1845."
                        + " Witness: Johann Gruber, weaver")
                .withSnippet(objects(
                        a.object(1, "Marriage", "event", to(2), "groom", to(4), "bride", to(6)),
                        a.object(2, "Event", "timestamp", to(3)),
                        a.object(3, "Date", "year", at(4, "1845"), "month", at(4, "5", "Mai"), "day", at(4, "12", "12.")),
                        a.object(4, "Person", "forename", at(1, "Paul"), "surname", at(1, "Huber"),
                                "occupation", to(7), "father", to(5)),
                        a.object(5, "Person", "forename", at(2, "Josef"), "surname", at(2, "Huber")),
                        a.object(6, "Person", "forename", at(3, "Theresia"), "surname", at(3, "Moser")),
                        a.object(7, "Occupation", "title", at(1, "Weber")),
                        a.object(8, "Person", "forename", at(5, "Johann"), "surname", at(5, "Gruber"),
                                "occupation", to(7))
                                .withNote("Witness")));

        final String[] lines = {"Seite 51", "Johann Gruber, geb. 1829", "mit Maria Huber", "am 3. Februar 1851",
            "Zeuge: Paul Hueber, Weber"};
        final List<Line> written = lines(126, 62, lines);
        final Rectangle e = new Scan(new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB), written)
                .ink(4, "ue").getBounds();
        final Scan b = write(new Color(0xf0, 0xe6, 0xcc), true,
                new Rectangle(e.x + e.width / 2, e.y - 26, 40, 34), written);
        final Page maria = b.page("Trauung 1851.jpg", "BookPage", "page", at(0, "51"))
                .withNote("Johann Gruber, born in 1829, married Maria Huber on 3 February 1851. Witness: Paul Hueber,"
                        + " weaver.\nThere is a blot on the name of the witness.")
                .withSnippet(objects(
                        b.object(1, "Marriage", "event", to(2), "groom", to(4), "bride", to(7)),
                        b.object(2, "Event", "timestamp", to(3)),
                        b.object(3, "Date", "year", at(3, "1851"), "month", at(3, "2", "Februar"),
                                "day", at(3, "3", "3.")),
                        b.object(4, "Person", "forename", at(1, "Johann"), "surname", at(1, "Gruber"), "birth", to(5)),
                        b.object(5, "Event", "timestamp", to(6)),
                        b.object(6, "Date", "year", at(1, "1829")),
                        b.object(7, "Person", "forename", at(2, "Maria"), "surname", at(2, "Huber")),
                        b.object(8, "Person", "forename", at(4, "Paul"), "surname", at(4, "Hueber"),
                                "occupation", to(9)).withNote("Witness. The e may belong to the blot: Huber?"),
                        b.object(9, "Occupation", "title", at(4, "Weber"))));
        return book("Trauungsbuch", "8425", paul, maria).withNote("Marriages");
    }

    /** @return a document of the pages, a book of the parish */
    private static Document book(final String name, final String signature, final Page... pages) {
        final Map<String, String> values = new LinkedHashMap<>();
        values.put(Evidence.NAME, name);
        values.put("parish", "St. Andrä");
        values.put("signature", signature);
        return new Document(Arrays.asList(pages)).withType("ChurchBook", values);
    }

    private static Page letter() throws IOException {
        final Scan a = letter("Graz, 4. Oktober 1870", "Herr Pfarrer!", "Paul Huber, Weber,",
                "ist heute zur evangelischen", "Kirche übergetreten.", "Leitner, Vikar");
        return a.page("Brief 1870.jpg", "Letter", Evidence.NAME, "Letter of the vicar", "sender", at(5, "Leitner"),
                        "written", at(0, "4. Oktober 1870"))
                .withNote("“Reverend, Paul Huber, weaver, joined the Protestant church today.”")
                .withSnippet(objects(
                        a.object(1, "Person", "forename", at(2, "Paul"), "surname", at(2, "Huber"),
                                "religion", at(3, "ev", "evangelischen"), "occupation", to(2)),
                        a.object(2, "Occupation", "title", at(2, "Weber"))));
    }

    private static Page death() throws IOException {
        final Scan a = register("Sterbebuch, Seite 40", "Paul Huber, Weber, ev", "gest. 3. März 1890",
                "zu St. Andrä 14", "alt 70 Jahre");
        return a.page("Tod 1890.jpg", "BookPage", "page", at(0, "40"))
                .withNote("Paul Huber, weaver, Protestant, died on 3 March 1890 in the house St. Andrä 14, aged 70")
                .withSnippet(objects(
                        a.object(1, "Person", "forename", at(1, "Paul"), "surname", at(1, "Huber"),
                                "religion", at(1, "ev"), "occupation", to(5), "death", to(2))
                                .withNote("Aged 70: that fits the birth in 1820"),
                        a.object(2, "Event", "timestamp", to(3), "address", to(4)),
                        a.object(3, "Date", "year", at(2, "1890"), "month", at(2, "3", "März"), "day", at(2, "3", "3.")),
                        a.object(4, "Address", "street", at(3, "St. Andrä"), "number", at(3, "14")),
                        a.object(5, "Occupation", "title", at(1, "Weber"))));
    }

    private static Page house() throws IOException {
        final Scan a = photograph("St. Andrä 14, 1888");
        return a.page("Haus 1888.jpg", "Photograph", Evidence.NAME, "House of the Hubers", "taken", at(0, "1888"))
                .withNote("From the album of the family")
                .withSnippet(objects(
                        a.object(1, "Address", "street", at(0, "St. Andrä"), "number", at(0, "14"))));
    }

    /** @return a page without type and objects: what it states is still to be entered */
    private static Page confirmation() throws IOException {
        return new Page(register("Firmbuch, Seite 4", "Paul Huber", "Sohn des Josef Huber, Weber",
                "Pate: Franz Moser").file("Firmung 1832.jpg"));
    }



    /** Creates the database in the folder and replaces the one there. */
    static void create(final File folder) throws Exception {
        final File[] old = folder.listFiles((parent, name) -> name.startsWith(folder.getName() + "."));
        for(int i=0; old!=null && i<old.length; ++i) {
            if(!old[i].delete()) {
                throw new IOException(old[i] + " can't be deleted, is it open?");
            }
        }
        folder.delete(); //only if it's empty: else creating it fails
        try(final AhnungDatabase database = AhnungDatabase.create(DatabaseFiles.inNewFolder(folder))) {
            database.replaceSchema(Schema.parse(EVIDENCE_TYPES, OBJECT_TYPES), Collections.<Evidence>emptyList(),
                    Collections.<Evidence>emptyList(), Collections.<Decision>emptyList());
            int place = 0;
            final Document baptisms = database.insert(baptisms(), place++);
            final Document marriages = database.insert(marriages(), place++);
            final Page letter = database.insert(letter(), place++);
            database.insert(death(), place++);
            database.insert(house(), place++);
            database.insert(confirmation(), place++);
            database.changeDecisions(Collections.<Decision>emptyList(), Arrays.asList(
                    new Decision(Decision.Kind.SAME, new InstanceKey(baptisms.getPages().get(1).getId(), 1),
                            new InstanceKey(letter.getId(), 1), "He changed his religion in 1870, says the letter"),
                    new Decision(Decision.Kind.DISTINCT, new InstanceKey(marriages.getPages().get(0).getId(), 8),
                            new InstanceKey(marriages.getPages().get(1).getId(), 4),
                            "The groom of 1851 was only 16 in 1845, too young for a witness")));
        }
    }

    public static void main(final String[] args) throws Exception {
        create(FOLDER);
        System.out.println("created " + FOLDER.getAbsolutePath());
    }
}
