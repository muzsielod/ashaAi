package hu.ashaai.test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import javax.microedition.media.Manager;
import javax.microedition.media.Player;
import javax.microedition.media.control.RecordControl;

/**
 * Optional JSR-135 test module.
 * Compile-time API declarations live under build-support only and are not
 * packaged. The handset must supply its real Mobile Media API implementation.
 */
public final class AudioTestBridge {
    private final TestStatusListener listener;
    private Player recorder;
    private RecordControl recordControl;
    private ByteArrayOutputStream recording;
    private byte[] recordedBytes;
    private String recordMime = null;
    private volatile boolean recordingNow;
    private volatile boolean busy;
    private int recordingSession;

    public AudioTestBridge(TestStatusListener statusListener) {
        listener = statusListener;
    }

    public void inspectAudio() {
        StringBuffer b = new StringBuffer();
        b.append("MMAPI version: ");
        appendProperty(b, "microedition.media.version");
        b.append(" | Audio capture flag: ");
        appendProperty(b, "supports.audio.capture");
        try {
            // null asks the implementation for every protocol it supports.
            String[] protocols = Manager.getSupportedProtocols(null);
            b.append(" | Supported protocols: ");
            appendValues(b, protocols);
        } catch (Throwable t) {
            b.append(" | Protocol query: ").append(errorName(t));
        }
        try {
            String[] types = Manager.getSupportedContentTypes("capture");
            b.append(" | Capture MIME types: ");
            appendValues(b, types);
        } catch (Throwable t) {
            b.append(" | Capture MIME query: ").append(errorName(t));
        }
        status("Audio capabilities", b.toString());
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

                    // Safety timeout prevents an unattended open microphone.
                    new Thread(new Runnable() {
                        public void run() {
                            try { Thread.sleep(10000); } catch (InterruptedException ignored) { }
                            if (recordingNow && recordingSession == activeSession) stopRecording();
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
                    // RecordControl.getContentType() reports the recorded format.
                    // Player.getContentType() describes the player source and may
                    // return only the generic value "audio" for capture players.
                    recordMime = recordControl.getContentType();
                    recordControl.stopRecord();
                    recordControl.commit();
                    recordedBytes = recording.toByteArray();
                    int count = recordedBytes == null ? 0 : recordedBytes.length;
                    String mime = recordMime == null ? "null" : recordMime;
                    StringBuffer details = new StringBuffer();
                    details.append("Bytes: ").append(count).append(" | Recorded MIME: ").append(mime);
                    if (recordMime != null && recordMime.length() > 0) {
                        try {
                            details.append(" | Playback protocols: ");
                            appendValues(details, Manager.getSupportedProtocols(recordMime));
                        } catch (Throwable t) {
                            details.append(" | Playback protocol query: ").append(errorName(t));
                        }
                    }
                    recordingNow = false;
                    busy = false;
                    status(count > 0 ? "Recording captured" : "Empty recording", details.toString());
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
                String stage = "checking recorded format";
                try {
                    if (mime != null && mime.length() > 0) {
                        stage = "querying supported playback protocols";
                        String[] protocols = Manager.getSupportedProtocols(mime);
                        if (protocols == null || protocols.length == 0) {
                            status("Playback unsupported?",
                                "No playback protocol reported for MIME " + mime);
                        }
                    }
                    stage = "creating player from recorded bytes";
                    // JSR-135 allows null content type when the implementation
                    // should attempt to determine it from the supplied stream.
                    player = Manager.createPlayer(new ByteArrayInputStream(data),
                        (mime == null || mime.length() == 0) ? null : mime);
                    if (player == null) throw new Exception("Manager returned a null Player");
                    stage = "realizing player";
                    player.realize();
                    stage = "starting player";
                    player.start();
                    status("Playing sample", "MIME: " + mime + " | Bytes: " + data.length);
                    int guard = 0;
                    while (player.getState() == Player.STARTED && guard < 150) {
                        Thread.sleep(200);
                        guard++;
                    }
                    status("Playback finished", "Player state: " + player.getState());
                } catch (Throwable t) {
                    status("Playback failed at " + stage,
                        "MIME: " + mime + " | Bytes: " + data.length + " | " + errorName(t));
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
            try { recordMime = recordControl.getContentType(); } catch (Throwable ignored) { }
            try { recordControl.stopRecord(); } catch (Throwable ignored) { }
            try { recordControl.commit(); } catch (Throwable ignored) { }
            try {
                if (recording != null) recordedBytes = recording.toByteArray();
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

    private void appendProperty(StringBuffer b, String key) {
        try {
            String value = System.getProperty(key);
            b.append(value == null ? "not reported" : value);
        } catch (Throwable t) {
            b.append(errorName(t));
        }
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
