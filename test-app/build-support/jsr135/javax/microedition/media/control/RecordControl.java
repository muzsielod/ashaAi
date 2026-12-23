package javax.microedition.media.control;

import java.io.IOException;
import java.io.OutputStream;
import javax.microedition.media.Control;
import javax.microedition.media.MediaException;

/** Compile-time JSR-135 API stub only; not included in the application JAR. */
public interface RecordControl extends Control {
    void setRecordStream(OutputStream stream);
    void setRecordLocation(String locator) throws IOException, MediaException;
    String getContentType();
    void startRecord();
    void stopRecord();
    void commit() throws IOException;
    int setRecordSizeLimit(int size) throws MediaException;
    void reset() throws IOException;
}
