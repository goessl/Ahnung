package ahnung.transcription;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.GridLayout;
import java.awt.Toolkit;
import java.awt.event.KeyEvent;
import java.util.Arrays;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.KeyStroke;
import javax.swing.text.DefaultEditorKit;



/** Per-user Java preferences, independent of evidence, reports and the application's jar. */
public final class ApiSettings {
    private static final String OPENAI = "OpenAI";
    private static final String[] PROVIDERS = {OPENAI, "Claude", "Gemini", "Custom API (e.g. Llama)"};
    private static final String PROVIDER = "provider";
    private static final String KEY = "openAiKey";
    private final Preferences preferences;

    ApiSettings(final Preferences preferences) {
        this.preferences = preferences;
    }

    static ApiSettings current() {
        return new ApiSettings(Preferences.userRoot().node("ahnung/transcription"));
    }

    String provider() {
        return preferences.get(PROVIDER, OPENAI);
    }

    /** Never fall back to OpenAI when another provider is selected. */
    String activeKey() {
        return OPENAI.equals(provider()) ? preferences.get(KEY, "") : "";
    }

    void save(final String provider, final String key) throws BackingStoreException {
        if(OPENAI.equals(provider)) {
            if(key.isEmpty()) {
                preferences.remove(KEY);
            } else {
                preferences.put(KEY, key);
            }
        }
        preferences.put(PROVIDER, provider);
        preferences.flush();
    }

    public static void show(final Component parent) {
        current().edit(parent);
    }

    private void edit(final Component parent) {
        final String title = "Settings · Handwriting recognition";
        final JPanel panel = new JPanel(new GridLayout(0, 1, 0, 4));
        final JComboBox<String> provider = new JComboBox<>(PROVIDERS);
        provider.setSelectedItem(provider());
        panel.add(new JLabel("Provider"));
        panel.add(provider);
        final JLabel description = new JLabel();
        panel.add(description);
        final JPanel row = new JPanel(new BorderLayout(6, 0));
        final JPasswordField field = new JPasswordField(preferences.get(KEY, ""), 30);
        field.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_V,
                Toolkit.getDefaultToolkit().getMenuShortcutKeyMask()), DefaultEditorKit.pasteAction);
        row.add(field, BorderLayout.CENTER);
        final JButton clear = new JButton("Clear");
        clear.addActionListener(e -> field.setText(""));
        row.add(clear, BorderLayout.EAST);
        panel.add(row);
        final JLabel hint = new JLabel();
        panel.add(hint);
        final Runnable refresh = () -> {
            final boolean supported = OPENAI.equals(provider.getSelectedItem());
            description.setText(supported ? "OpenAI API key  ·  " + OpenAI.MODEL
                    : "This provider is not connected. No images will be sent.");
            field.setVisible(supported);
            clear.setVisible(supported);
            hint.setText(supported ? "Saved locally in Java preferences without encryption."
                    : "Select OpenAI to enable handwriting recognition.");
        };
        provider.addActionListener(e -> refresh.run());
        refresh.run();
        final String[] buttons = {"Save", "Cancel"};
        while(JOptionPane.showOptionDialog(parent, panel, title, JOptionPane.DEFAULT_OPTION,
                JOptionPane.PLAIN_MESSAGE, null, buttons, buttons[0]) == 0) {
            final char[] chars = field.getPassword();
            try {
                final String key = new String(chars).trim();
                final String chosen = (String)provider.getSelectedItem();
                if(OPENAI.equals(chosen) && !key.isEmpty()
                        && (key.length() > Preferences.MAX_VALUE_LENGTH || !key.matches("sk-[A-Za-z0-9_-]+"))) {
                    JOptionPane.showMessageDialog(parent, "Paste the complete API key starting with sk-.",
                            title, JOptionPane.WARNING_MESSAGE);
                    continue;
                }
                save(chosen, key);
                break;
            } catch(final BackingStoreException | SecurityException ex) {
                JOptionPane.showMessageDialog(parent, "Could not save your Java preferences.",
                        title, JOptionPane.ERROR_MESSAGE);
            } finally {
                Arrays.fill(chars, '\0');
            }
        }
        field.setText("");
    }
}
