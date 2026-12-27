package ahnung;

import java.util.prefs.Preferences;



/**
 * What the user chose for the program and not for a database, kept from one
 * start to the next.
 */
final class Settings {
    private Settings() { }

    private static final String LOOK_AND_FEEL = "lookAndFeel";



    private static Preferences node() {
        return Preferences.userRoot().node("ahnung");
    }

    /** @return name of the look and feel, null if none was chosen */
    static String getLookAndFeel() {
        return node().get(LOOK_AND_FEEL, null);
    }

    static void setLookAndFeel(final String name) {
        node().put(LOOK_AND_FEEL, name);
    }
}
