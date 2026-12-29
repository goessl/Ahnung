package ahnung.transcription;

import ahnung.ink.Bitmap;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.FlowLayout;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.concurrent.ExecutionException;
import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;



/** Preview before sending, review before applying. Closing either stage discards the result. */
public final class Transcription extends JDialog {
    private final JLabel status = new JLabel();
    private final JTextArea text = new JTextArea(6, 48);
    private final JButton settings = new JButton("Settings…");
    private final JButton send = new JButton("Send to OpenAI");
    private final JButton apply;
    private SwingWorker<String, Void> worker;
    private String accepted;

    private Transcription(final Component owner, final BufferedImage crop, final String action) {
        super(SwingUtilities.getWindowAncestor(owner), "Transcribe handwriting", Dialog.ModalityType.APPLICATION_MODAL);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        final JPanel content = new JPanel(new BorderLayout(8, 10));
        content.setBorder(BorderFactory.createEmptyBorder(14, 16, 10, 16));
        final double scale = Math.min(640.0 / crop.getWidth(), 260.0 / crop.getHeight());
        final Image preview = scale >= 1 ? crop : crop.getScaledInstance(
                Math.max(1, (int)(crop.getWidth() * scale)), Math.max(1, (int)(crop.getHeight() * scale)),
                Image.SCALE_AREA_AVERAGING);
        content.add(new JLabel(new ImageIcon(preview)), BorderLayout.CENTER);
        final JPanel bottom = new JPanel(new BorderLayout(6, 8));
        bottom.add(status, BorderLayout.NORTH);
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        final JScrollPane scroll = new JScrollPane(text);
        scroll.setVisible(false);
        bottom.add(scroll, BorderLayout.CENTER);
        final JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        settings.addActionListener(e -> {
            ApiSettings.show(this);
            refreshSettings();
            pack();
            setLocationRelativeTo(getOwner());
        });
        buttons.add(settings);
        final JButton cancel = new JButton("Cancel");
        cancel.addActionListener(e -> dispose());
        buttons.add(cancel);
        send.addActionListener(e -> start(crop, scroll));
        buttons.add(send);
        apply = new JButton(action);
        apply.setVisible(false);
        apply.addActionListener(e -> {
            if(!text.getText().trim().isEmpty()) {
                accepted = text.getText().trim();
                dispose();
            } else {
                status.setText("Enter text or choose Cancel.");
            }
        });
        buttons.add(apply);
        bottom.add(buttons, BorderLayout.SOUTH);
        content.add(bottom, BorderLayout.SOUTH);
        setContentPane(content);
        getRootPane().registerKeyboardAction(e -> dispose(), KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
                JComponent.WHEN_IN_FOCUSED_WINDOW);
        refreshSettings();
        pack();
        setLocationRelativeTo(owner);
    }

    private void refreshSettings() {
        final ApiSettings config = ApiSettings.current();
        final boolean ready = !config.activeKey().isEmpty();
        send.setEnabled(ready);
        status.setText(ready ? "Only this image goes to OpenAI. API charges apply."
                : "OpenAI".equals(config.provider()) ? "Enter your OpenAI API key in Settings first."
                : "This provider is not connected. Choose OpenAI in Settings.");
    }

    private void start(final BufferedImage crop, final JScrollPane scroll) {
        final String key = ApiSettings.current().activeKey();
        if(key.isEmpty()) {
            refreshSettings();
            return;
        }
        send.setEnabled(false);
        settings.setEnabled(false);
        status.setText("Transcribing… Cancelling will discard the result.");
        worker = new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() throws IOException {
                return OpenAI.transcribe(crop, key);
            }

            @Override
            protected void done() {
                if(isCancelled() || !isDisplayable()) {
                    return;
                }
                try {
                    text.setText(get());
                    text.setCaretPosition(0);
                    status.setText("Check the text against the image. Correct any errors before applying.");
                    settings.setVisible(false);
                    send.setVisible(false);
                    apply.setVisible(true);
                    scroll.setVisible(true);
                    text.requestFocusInWindow();
                } catch(final ExecutionException ex) {
                    final Throwable cause = ex.getCause();
                    status.setText(cause instanceof SocketTimeoutException ? "OpenAI timed out. Try a smaller area."
                            : cause.getClass() == IOException.class ? cause.getMessage()
                            : "Connection failed. Check your internet connection.");
                    send.setEnabled(true);
                    settings.setEnabled(true);
                } catch(final InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    dispose();
                    return;
                }
                pack();
                setLocationRelativeTo(getOwner());
            }
        };
        worker.execute();
    }

    /** @param selection null for the visible rectangle, otherwise mask all other pixels. */
    public static String show(final Component parent, final BufferedImage image, final Rectangle region,
            final Bitmap selection, final String action) {
        final Transcription dialog = new Transcription(parent, crop(image, region, selection), action);
        dialog.setVisible(true);
        if(dialog.worker != null) {
            dialog.worker.cancel(true);
        }
        return dialog.accepted;
    }

    /** A fresh RGB raster: no overlays, metadata, transparent secrets or pixels outside the selection. */
    static BufferedImage crop(final BufferedImage image, final Rectangle region, final Bitmap selection) {
        final double scale = Math.min(1, 2048.0 / Math.max(region.width, region.height));
        final int width = Math.max(1, (int)Math.round(region.width * scale));
        final int height = Math.max(1, (int)Math.round(region.height * scale));
        final BufferedImage result = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        final Graphics2D g = result.createGraphics();
        try {
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, width, height);
            if(selection == null) {
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.drawImage(image.getSubimage(region.x, region.y, region.width, region.height), 0, 0, width, height, null);
            } else {
                // Sample before scaling so colour from excluded neighbours cannot leak into a pixel.
                final BufferedImage row = new BufferedImage(width, 1, BufferedImage.TYPE_INT_ARGB);
                for(int y=0; y<height; y++) {
                    final int sy = region.y + (int)((y + 0.5) * region.height / height);
                    for(int x=0; x<width; x++) {
                        final int sx = region.x + (int)((x + 0.5) * region.width / width);
                        row.setRGB(x, 0, selection.get(sx, sy) ? image.getRGB(sx, sy) : 0);
                    }
                    g.drawImage(row, 0, y, null);
                }
            }
        } finally {
            g.dispose();
        }
        return result;
    }
}
