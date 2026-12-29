package ahnung.transcription;

import ahnung.ink.Bitmap;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.Color;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.StringReader;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;
import java.util.prefs.Preferences;
import javax.imageio.ImageIO;
import org.junit.Test;
import static org.junit.Assert.*;



public class TranscriptionTest {
    private static final String RESPONSE = "{\"status\":\"completed\",\"output\":[{\"type\":\"reasoning\"},"
            + "{\"type\":\"message\",\"content\":[{\"type\":\"output_text\",\"text\":\"Müller\\n1812\"}]}]}";

    private static class FakeConnection extends HttpURLConnection {
        final ByteArrayOutputStream sent = new ByteArrayOutputStream();
        boolean disconnected;
        FakeConnection(final int status) {
            super(null);
            responseCode = status;
        }
        @Override public OutputStream getOutputStream() { return sent; }
        @Override public InputStream getInputStream() {
            return new ByteArrayInputStream(RESPONSE.getBytes(StandardCharsets.UTF_8));
        }
        @Override public int getResponseCode() { return responseCode; }
        @Override public void connect() { }
        @Override public void disconnect() { disconnected = true; }
        @Override public boolean usingProxy() { return false; }
    }

    @Test
    public void onlySelectedPixelsReachTheApi() throws Exception {
        final BufferedImage image = new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB);
        image.setRGB(3, 5, Color.RED.getRGB());
        final Bitmap selected = new Bitmap(10, 10);
        selected.set(3, 5, true);
        selected.set(5, 6, true);
        final BufferedImage crop = Transcription.crop(image, selected.bounds(), selected);
        final FakeConnection http = new FakeConnection(200);
        assertEquals("Müller\n1812", OpenAI.send(http, crop, "sk-test"));
        assertTrue(http.disconnected);
        assertFalse(http.getInstanceFollowRedirects());
        assertEquals("POST", http.getRequestMethod());
        assertEquals("Bearer sk-test", http.getRequestProperty("Authorization"));
        final String body = http.sent.toString("UTF-8");
        assertFalse(body.contains("sk-test"));
        final JsonObject request = JsonParser.parseString(body).getAsJsonObject();
        assertFalse(request.get("store").getAsBoolean());
        final JsonObject photo = request.getAsJsonArray("input").get(0).getAsJsonObject()
                .getAsJsonArray("content").get(0).getAsJsonObject();
        assertEquals("input_image", photo.get("type").getAsString());
        final String url = photo.get("image_url").getAsString();
        assertTrue(url.startsWith("data:image/png;base64,"));
        final BufferedImage sent = ImageIO.read(new ByteArrayInputStream(
                Base64.getDecoder().decode(url.substring(url.indexOf(',') + 1))));
        assertEquals(3, sent.getWidth());
        assertEquals(2, sent.getHeight());
        assertEquals(Color.RED.getRGB(), sent.getRGB(0, 0));
        assertEquals(Color.WHITE.getRGB(), sent.getRGB(1, 0));
        assertEquals(Color.BLACK.getRGB(), sent.getRGB(2, 1));
    }

    @Test
    public void visibleCropIsBoundedAndTransparentPixelsAreWhite() {
        final BufferedImage image = new BufferedImage(5000, 40, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(100, 10, 0x00ff0000);
        final BufferedImage crop = Transcription.crop(image, new Rectangle(100, 10, 4096, 20), null);
        assertEquals(2048, crop.getWidth());
        assertEquals(10, crop.getHeight());
        assertEquals(Color.WHITE.getRGB(), crop.getRGB(0, 0));
    }

    @Test
    public void rejectsPartialEmptyAndMalformedResponses() {
        for(final String value : new String[]{RESPONSE.replace("completed", "incomplete"), "{}",
                RESPONSE.replace("output_text", "refusal"), "invalid"}) {
            assertThrows(IOException.class, () -> OpenAI.read(new StringReader(value)));
        }
    }

    @Test
    public void errorsDoNotDiscloseKeysOrFollowRedirects() {
        for(final int code : new int[]{302, 401, 403, 429, 500}) {
            final FakeConnection http = new FakeConnection(code);
            final IOException error = assertThrows(IOException.class, () -> OpenAI.send(http,
                    new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "sk-secret"));
            assertFalse(error.getMessage().contains("sk-secret"));
            assertTrue(http.disconnected);
            assertFalse(http.getInstanceFollowRedirects());
        }
    }

    @Test
    public void keyPersistsOnlyForOpenAiAndCanBeRemoved() throws Exception {
        final Preferences node = Preferences.userRoot().node("ahnung-test-" + UUID.randomUUID());
        try {
            final ApiSettings settings = new ApiSettings(node);
            assertTrue(settings.activeKey().isEmpty());
            settings.save("OpenAI", "sk-test");
            assertEquals("sk-test", new ApiSettings(node).activeKey());
            for(final String provider : new String[]{"Claude", "Gemini", "Custom API (e.g. Llama)"}) {
                settings.save(provider, "");
                assertEquals(provider, new ApiSettings(node).provider());
                assertTrue(settings.activeKey().isEmpty());
                assertEquals("sk-test", node.get("openAiKey", ""));
            }
            settings.save("OpenAI", "");
            assertNull(node.get("openAiKey", null));
        } finally {
            node.removeNode();
            Preferences.userRoot().flush();
        }
    }
}
