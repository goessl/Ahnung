package ahnung;

import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Window;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.JList;
import javax.swing.SwingUtilities;
import javax.swing.UIDefaults;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;



/**
 * How the windows look, by the names of the installed look and feels, without
 * the outdated ones.
 */
public final class LookAndFeels {
    private LookAndFeels() { }

    public static final String DEFAULT = "Nimbus";

    private static final List<String> OUTDATED = Arrays.asList("CDE/Motif", "Windows Classic");
    private static final Logger LOGGER = Logger.getLogger(LookAndFeels.class.getName());



    /** @return those to choose from */
    private static List<UIManager.LookAndFeelInfo> getInstalled() {
        final List<UIManager.LookAndFeelInfo> installed = new ArrayList<>();
        for(final UIManager.LookAndFeelInfo info : UIManager.getInstalledLookAndFeels()) {
            if(!OUTDATED.contains(info.getName())) {
                installed.add(info);
            }
        }
        return installed;
    }

    /** @return the names of those to choose from */
    public static List<String> getNames() {
        final List<String> names = new ArrayList<>();
        getInstalled().forEach(info -> names.add(info.getName()));
        return names;
    }

    /** @return the name of the current one, null if it isn't among those to choose from */
    public static String getCurrent() {
        final String className = UIManager.getLookAndFeel().getClass().getName();
        for(final UIManager.LookAndFeelInfo info : getInstalled()) {
            if(info.getClassName().equals(className)) {
                return info.getName();
            }
        }
        return null;
    }

    /**
     * Sets it for the windows created from now on, {@link #DEFAULT} if there
     * is none of the name. If it fails nothing changes.
     *
     * @param name nullable
     */
    public static void install(final String name) {
        final String installed = getNames().contains(name) ? name : DEFAULT;
        UIManager.put("swing.boldMetal", false); //Metal would write everything bold
        try {
            for(final UIManager.LookAndFeelInfo info : getInstalled()) {
                if(info.getName().equals(installed)) {
                    UIManager.setLookAndFeel(info.getClassName());
                }
            }
        } catch(final ReflectiveOperationException | UnsupportedLookAndFeelException ex) {
            LOGGER.log(Level.WARNING, installed + " look and feel failed", ex);
        }
        final UIDefaults defaults = UIManager.getLookAndFeelDefaults();
        if(defaults.getColor("nimbusSelectionBackground") != null) {
            //lists with a renderer of their own ignore Nimbus' colours, their selection
            //would hardly be seen: plain colours, no UIResources, are used
            defaults.put("List[Selected].textBackground",
                    new Color(defaults.getColor("nimbusSelectionBackground").getRGB()));
            defaults.put("List[Selected].textForeground",
                    new Color(defaults.getColor("nimbusSelectedText").getRGB()));
        }
    }

    /** Sets it for all windows, also for those there are. */
    public static void change(final String name) {
        install(name);
        for(final Window window : Window.getWindows()) {
            forgetSelectionColors(window);
            SwingUtilities.updateComponentTreeUI(window);
        }
    }

    /** Those of {@link #install} for Nimbus would stay. */
    private static void forgetSelectionColors(final Container container) {
        for(final Component component : container.getComponents()) {
            if(component instanceof JList) {
                ((JList<?>)component).setSelectionBackground(null);
                ((JList<?>)component).setSelectionForeground(null);
            }
            if(component instanceof Container) {
                forgetSelectionColors((Container)component);
            }
        }
    }
}
