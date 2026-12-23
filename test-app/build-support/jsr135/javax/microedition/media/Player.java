package javax.microedition.media;

/** Compile-time JSR-135 API stub only; not included in the application JAR. */
public interface Player extends Controllable {
    int UNREALIZED = 100;
    int REALIZED = 200;
    int PREFETCHED = 300;
    int STARTED = 400;
    int CLOSED = 0;

    void realize() throws MediaException;
    void start() throws MediaException;
    void stop() throws MediaException;
    void close();
    int getState();
    String getContentType();
}
