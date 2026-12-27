package ahnung.schema;

import java.awt.Color;



/** Colours that go together, for the types in their order. After the last one they start again. */
public enum ColorScheme {

    /** Ahnung's own: pale and never the same, starting with pink, yellow, blue and green. */
    PASTEL("Pastel"),
    /** tab10, the colours of matplotlib's plots: C0, C1, … */
    MATPLOTLIB("Matplotlib C0 – C9", 0x1F77B4, 0xFF7F0E, 0x2CA02C, 0xD62728, 0x9467BD,
            0x8C564B, 0xE377C2, 0x7F7F7F, 0xBCBD22, 0x17BECF),
    /** the light ones of tab20 */
    MATPLOTLIB_LIGHT("Matplotlib light", 0xAEC7E8, 0xFFBB78, 0x98DF8A, 0xFF9896, 0xC5B0D5,
            0xC49C94, 0xF7B6D2, 0xC7C7C7, 0xDBDB8D, 0x9EDAE5),
    TABLEAU("Tableau 10", 0x4E79A7, 0xF28E2B, 0xE15759, 0x76B7B2, 0x59A14F,
            0xEDC948, 0xB07AA1, 0xFF9DA7, 0x9C755F, 0xBAB0AC),
    /** distinguishable with any colour blindness */
    OKABE_ITO("Okabe-Ito, for colour blindness", 0xE69F00, 0x56B4E9, 0x009E73, 0xF0E442,
            0x0072B2, 0xD55E00, 0xCC79A7, 0x000000),
    SET2("ColorBrewer Set2", 0x66C2A5, 0xFC8D62, 0x8DA0CB, 0xE78AC3, 0xA6D854, 0xFFD92F, 0xE5C494, 0xB3B3B3),
    PASTEL1("ColorBrewer Pastel1", 0xFBB4AE, 0xB3CDE3, 0xCCEBC5, 0xDECBE4, 0xFED9A6,
            0xFFFFCC, 0xE5D8BD, 0xFDDAEC, 0xF2F2F2),
    DARK2("ColorBrewer Dark2", 0x1B9E77, 0xD95F02, 0x7570B3, 0xE7298A, 0x66A61E, 0xE6AB02, 0xA6761D, 0x666666);

    /** how many colours of a scheme without end are shown to choose from */
    private static final int SHOWN = 10;

    private final String title;
    /** empty if they are calculated */
    private final int[] colors;



    ColorScheme(final String title, final int... colors) {
        this.title = title;
        this.colors = colors;
    }



    /** @return how many colours there are to choose from */
    public int size() {
        return colors.length>0 ? colors.length : SHOWN;
    }

    /** @return the colour of the type at the index in the schema, unlike those of its neighbours */
    public Color get(final int index) {
        if(colors.length > 0) {
            return new Color(colors[index % colors.length]);
        }
        final int turn = index<3 ? 2 - index : index; //by the golden ratio around the colour wheel
        return Color.getHSBColor((float)((0.58 + turn * 0.618034) % 1.0), 0.28f, 0.97f);
    }

    /** @return its name for the user */
    @Override
    public String toString() {
        return title;
    }
}
