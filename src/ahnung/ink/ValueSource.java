package ahnung.ink;



/**
 * What is thresholded: a value in [0, 255] per pixel, derived from its ARGB
 * colour, e.g. a {@link Channel} or the distance to picked {@link InkColors}.
 */
public interface ValueSource {

    /** @return The value of the colour, in [0, 255]. */
    int value(int argb);
}
