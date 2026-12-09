package javax.microedition.media;

import java.io.IOException;
import java.io.InputStream;

public final class Manager {
    public static final String TONE_DEVICE_LOCATOR = "device://tone";
    private Manager() { }

    public static Player createPlayer(InputStream stream, String type) throws IOException, MediaException {
        return new AndroidPlayer(stream, type);
    }

    public static Player createPlayer(String locator) throws IOException, MediaException {
        throw new MediaException("unsupported locator: " + locator);
    }

    public static String[] getSupportedContentTypes(String protocol) {
        return new String[] { "audio/x-wav", "audio/midi", "audio/mpeg" };
    }
}
