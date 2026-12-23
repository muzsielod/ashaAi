package hu.ashaai.test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import javax.microedition.media.Manager;
import javax.microedition.media.Player;
import javax.microedition.media.control.RecordControl;

/**
 * Optional JSR-135 test module.
 *
 * Kept separate from the main MIDlet so devices without MMAPI can still run
 * the keyboard and HTTPS diagnostics. The phone must provide its own MMAPI
 * implementation; this API JAR is compile-time only and is not packaged.
 */
public final class AudioTestBridge {
    private final TestStatusListener listener;
    private Player recorder;
    private RecordControl recordControl;
    private ByteArrayOutputStream recording;
    private byte[] recordedBytes;
    private String recordMime = "unknown";
    private volatile boolean recordingNow;
    private volatile boolean busy;
    private int recordingSession;

    public AudioTestBridge(TestStatusListener statusListener) {
        listener = statusListener;
    }

    public void inspectAudio() {
        StringBuffer b = new StringBuffer();
        try {
            // JSR-135 expects a content type here, not a protocol name.
            String[] protocols = Manager.getSupportedProtocols("audio");
            b.append("Capture protocols: ");
            appendValues(b, protocols);
        } catch (Throwable t) {
            b.append("Protocol query: ").append(errorName(t));
        }
        try {
            String[] types = Manager.getSupportedContentTypes("capture");
            b.append(" | Capture MIME types: ");
            appendValues(b, types);
        } catch (Throwable t) {
            b.append(" | MIME query: ").append(errorName(t));
        }
        status("Audio API probe", b.toString());
    }

    public void startRecording() {
        if (busy || recordingNow) return;
        busy = true;
        status("Recording setup", "Requesting capture://audio");
        new Thread(new Runnable() {
            public void run() {
                try {
                    releaseRecorder();
                    recorder = Manager.createPlayer("capture://audio");
                    if (recorder == null) throw new Exception("createPlayer returned null");
                    recorder.realize();
                    recordControl = (RecordControl) recorder.getControl(
                        "javax.microedition.media.control.RecordControl");
                    if (recordControl == null) {
                        throw new Exception("RecordControl unavailable");
                    }
                    recording = new ByteArrayOutputStream();
                    recordControl.setRecordStream(recording);
                    recordControl.startRecord();
                    recorder.start();
                    recordingNow = true;
                    busy = false;
                    final int activeSession = ++recordingSession;
                    status("RECORDING", "Speak now, then choose Stop recording. Auto-stop at 10 seconds.");

                    // Prevent an unattended test from recording indefinitely.
                    new Thread(new Runnable() {
                        public void run() {
                            try { Thread.sleep(10000); } catch (InterruptedException ignored) { }
                            if (recordingNow && recordingSession == activeSession) {
                                stopRecording();
                            }
                        }
                    }).start();
                } catch (Throwable t) {
                    busy = false;
                    recordingNow = false;
                    status("Recording failed", errorName(t));
                    releaseRecorder();
                }
            }
        }).start();
    }

    public void stopRecording() {
        if (!recordingNow || busy) return;
        busy = true;
        status("Finishing recording", "Stopping recorder and committing audio");
        new Thread(new Runnable() {
            public void run() {
                try {
                    recordControl.stopRecord();
                    recordControl.commit();
                    recordedBytes = recording.toByteArray();
                    recordMime = recorder.getContentType();
                    int count = recordedBytes == null ? 0 : recordedBytes.length;
                    recordingNow = false;
                    busy = false;
                    String mime = recordMime == null ? "unknown" : recordMime;
                    status(count > 0 ? "Recording captured" : "Empty recording",
                        "Bytes: " + count + " | MIME: " + mime);
                } catch (Throwable t) {
                    recordingNow = false;
                    busy = false;
                    status("Recording stop failed", errorName(t));
                } finally {
                    releaseRecorder();
                }
            }
        }).start();
    }

    public void playRecording() {
        if (recordedBytes == null || recordedBytes.length == 0 || busy || recordingNow) {
            status("Nothing to play", "Record a short sample first.");
            return;
        }
        busy = true;
        final byte[] data = recordedBytes;
        final String mime = recordMime;
        new Thread(new Runnable() {
            public void run() {
                Player player = null;
                try {
                    if (mime == null || mime.length() == 0) {
                        throw new Exception("Phone did not report a recording MIME type");
                    }
                    player = Manager.createPlayer(new ByteArrayInputStream(data), mime);
                    if (player == null) throw new Exception("Playback player is unavailable");
                    player.realize();
                    player.start();
                    status("Playing sample", "Listen to the phone loudspeaker.");
                    while (player.getState() == Player.STARTED) {
                        Thread.sleep(200);
                    }
                    status("Playback finished", "Was the recording audible and clear?");
                } catch (Throwable t) {
                    status("Playback failed", errorName(t));
                } finally {
                    if (player != null) {
                        try { player.close(); } catch (Throwable ignored) { }
                    }
                    busy = false;
                }
            }
        }).start();
    }

    public void shutdown() {
        if (recordingNow && recordControl != null) {
            try { recordControl.stopRecord(); } catch (Throwable ignored) { }
            try { recordControl.commit(); } catch (Throwable ignored) { }
            try {
                if (recording != null) {
                    recordedBytes = recording.toByteArray();
                    if (recorder != null) recordMime = recorder.getContentType();
                }
            } catch (Throwable ignored) { }
            recordingNow = false;
        }
        releaseRecorder();
    }

    private void releaseRecorder() {
        if (recorder != null) {
            try { recorder.stop(); } catch (Throwable ignored) { }
            try { recorder.close(); } catch (Throwable ignored) { }
        }
        recorder = null;
        recordControl = null;
    }

    private void appendValues(StringBuffer b, String[] values) {
        if (values == null || values.length == 0) {
            b.append("none reported");
            return;
        }
        for (int i = 0; i < values.length; i++) {
            if (i > 0) b.append(", ");
            b.append(values[i]);
        }
    }

    private String errorName(Throwable t) {
        String name = t.getClass().getName();
        String message = t.getMessage();
        if (message != null && message.length() > 0) name += ": " + message;
        return name;
    }

    private void status(String title, String detail) {
        if (listener != null) listener.onTestStatus(title, detail);
    }
}
