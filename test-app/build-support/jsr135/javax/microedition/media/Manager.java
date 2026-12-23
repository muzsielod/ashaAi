package javax.microedition.media;

import java.io.IOException;
import java.io.InputStream;

/** Compile-time JSR-135 API stub only; not included in the application JAR. */
public final class Manager {
    private Manager() {
    }

    public static Player createPlayer(String locator)
            throws IOException, MediaException {
        return null;
    }

    public static Player createPlayer(InputStream stream, String contentType)
            throws IOException, MediaException {
        return null;
    }

    public static String[] getSupportedProtocols(String contentType) {
        return null;
    }

    public static String[] getSupportedContentTypes(String protocol) {
        return null;
    }
}
