package ahnung.schema;

import java.awt.Color;
import java.util.HashSet;
import java.util.Set;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;



public class ColorSchemeTest {

    @Test
    public void pastelStartsWithPinkYellowBlueAndGreen() {
        final int[] first = {0xF0B2F7, 0xEAF7B2, 0xB2D6F7, 0xB2F7DC};
        for(int i=0; i<first.length; ++i) {
            assertEquals(new Color(first[i]), ColorScheme.PASTEL.get(i));
        }
        assertNotEquals("never the same", ColorScheme.PASTEL.get(0), ColorScheme.PASTEL.get(10));
    }

    @Test
    public void matplotlib() {
        assertEquals(new Color(0x1F77B4), ColorScheme.MATPLOTLIB.get(0));
        assertEquals(new Color(0xFF7F0E), ColorScheme.MATPLOTLIB.get(1));
        assertEquals(new Color(0x17BECF), ColorScheme.MATPLOTLIB.get(9));
        assertEquals("starts again", ColorScheme.MATPLOTLIB.get(0), ColorScheme.MATPLOTLIB.get(10));
    }

    @Test
    public void colorsOfASchemeDiffer() {
        for(final ColorScheme scheme : ColorScheme.values()) {
            final Set<Color> colors = new HashSet<>();
            for(int i=0; i<scheme.size(); ++i) {
                colors.add(scheme.get(i));
            }
            assertEquals(scheme.toString(), scheme.size(), colors.size());
        }
    }

    @Test
    public void titlesCanBeReadOnEveryColor() {
        for(final ColorScheme scheme : ColorScheme.values()) {
            for(int i=0; i<scheme.size(); ++i) {
                final Color color = scheme.get(i);
                final double contrast = TypeColors.contrast(color,
                        TypeColors.isDark(color) ? Color.WHITE : Color.BLACK);
                assertTrue(scheme + " " + i + ": " + contrast, contrast >= 3);
            }
        }
    }

    @Test
    public void contrast() {
        assertEquals(21, TypeColors.contrast(Color.BLACK, Color.WHITE), 1e-6);
        assertEquals(21, TypeColors.contrast(Color.WHITE, Color.BLACK), 1e-6);
        assertEquals(1, TypeColors.contrast(Color.RED, Color.RED), 1e-6);
    }

    @Test
    public void automaticColorsArePastel() throws Exception {
        final Schema schema = Schema.parseText("type Person #1F77B4 { }\ntype Event { }\n");
        assertEquals(new Color(0x1F77B4), TypeColors.of(schema).get("Person"));
        assertEquals("of the second type", ColorScheme.PASTEL.get(1), TypeColors.of(schema).get("Event"));
    }

    @Test
    public void typeTheSchemaHasntGotKeepsItsColor() {
        for(final String name : new String[]{"", "Weapon", "polygenelubricants"}) { //the last: least hash code
            assertEquals(TypeColors.ofUnknown(name), TypeColors.ofUnknown(new String(name)));
        }
    }
}
