package ahnung.evidence;

import ahnung.schema.Schema;
import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.SwingUtilities;
import javax.swing.plaf.basic.BasicHTML;
import org.junit.Test;

import static org.junit.Assert.*;



public class DescriberTest {

    /** Swing would load the picture. */
    private static final String HOSTILE = "<html><img src=\"http://localhost:1/a.png\">";



    /** @return the texts of the components inside shown as HTML */
    private static List<String> html(final Component component) {
        final List<String> texts = new ArrayList<>();
        if(component instanceof JComponent && ((JComponent)component).getClientProperty(BasicHTML.propertyKey) != null) {
            texts.add(component instanceof JLabel ? ((JLabel)component).getText() : component.toString());
        }
        if(component instanceof Container) {
            for(final Component inside : ((Container)component).getComponents()) {
                texts.addAll(html(inside));
            }
        }
        return texts;
    }

    @Test
    public void enteredTextsAreNeverTakenForHtml() throws Exception {
        assertEquals("a <b>", Describer.plain("a <b>"));
        assertNull(Describer.plain(null));
        assertEquals(" " + HOSTILE, Describer.plain(HOSTILE));

        final Snippet snippet = new Snippet(Collections.singletonList(
                new Instance(1, "Person", Collections.singletonMap("name", HOSTILE)).withNote(HOSTILE)));
        final Page titled = new Page("1", Image.NONE, null, Collections.singletonMap("name", HOSTILE), snippet)
                .withNote(HOSTILE);
        final Page untitled = titled.withType(null, Collections.singletonMap("url", HOSTILE));
        SwingUtilities.invokeAndWait(() -> {
            for(final Page page : new Page[]{titled, untitled}) {
                final EvidenceCellRenderer renderer = new EvidenceCellRenderer();
                assertEquals(Collections.emptyList(), html(renderer.getListCellRendererComponent(
                        new JList<>(), page, 0, false, false)));
                assertFalse(renderer.getToolTipText(), renderer.getToolTipText().contains("<img"));

                final TypePanel<Page> panel = new TypePanel<>(Schema.EMPTY, true);
                panel.setLocked(true);
                panel.set(page);
                assertEquals(Collections.emptyList(), html(panel));
                assertFalse(toolTips(panel).stream().anyMatch(BasicHTML::isHTMLString));
            }
        });
    }

    /** @return the tooltips that have what was entered */
    private static List<String> toolTips(final Container container) {
        final List<String> toolTips = new ArrayList<>();
        for(final Component inside : container.getComponents()) {
            final String toolTip = inside instanceof JComponent ? ((JComponent)inside).getToolTipText() : null;
            if(toolTip!=null && toolTip.contains("<img")) {
                toolTips.add(toolTip);
            }
            if(inside instanceof Container) {
                toolTips.addAll(toolTips((Container)inside));
            }
        }
        return toolTips;
    }
}
