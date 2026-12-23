package hu.ashaai.app;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import javax.microedition.io.Connector;
import javax.microedition.io.HttpConnection;
import javax.microedition.media.Manager;
import javax.microedition.media.Player;
import javax.microedition.media.control.RecordControl;

public final class VoiceEngine {
    private static final String GATEWAY =
        "https://ashaai-tls-check.muzsielod.workers.dev";
    /*
     * Replaced in the delivered JAR with a per-device revocable token.
     * The real token is never committed to the public repository.
     */
    private static final String DEVICE_TOKEN =
        "ASHA_TOKEN_PLACEHOLDER_00000000000000000000";
    private static final int MAX_RESPONSE_BYTES = 512 * 1024;
    private static final int MAX_RECORDING_BYTES = 256 * 1024;
    private static final int MAX_RECORDING_MS = 7000;

    private final AppStatusListener listener;
    private volatile boolean busy;
    private volatile boolean recordingNow;
    private Player recorder;
    private RecordControl recordControl;
    private ByteArrayOutputStream recording;
    private int recordingSession;

    public VoiceEngine(AppStatusListener statusListener) {
        listener = statusListener;
        status("READY", "");
    }

    public void checkGateway() {
        if (busy || recordingNow) return;
        busy = true;
        status("CONNECTING", "");
        new Thread(new Runnable() {
            public void run() {
                HttpConnection connection = null;
                try {
                    connection = (HttpConnection) Connector.open(
                        GATEWAY + "/health", Connector.READ, true);
                    connection.setRequestMethod(HttpConnection.GET);
                    connection.setRequestProperty("User-Agent",
                        "AshaAI-JavaME/0.1.0 Nokia-Asha-210");
                    int code = connection.getResponseCode();
                    if (code == HttpConnection.HTTP_OK) {
                        status("READY", "Gateway HTTPS OK");
                    } else {
                        status("ERROR", "Gateway HTTP " + code);
                    }
                } catch (Throwable t) {
                    status("ERROR", errorName(t));
                } finally {
                    if (connection != null) {
                        try { connection.close(); } catch (Throwable ignored) { }
                    }
                    busy = false;
                }
            }
        }).start();
    }

    public void sayHello() {
        if (busy || recordingNow) return;
        busy = true;
        status("CONNECTING", "");
        new Thread(new Runnable() {
            public void run() {
                try {
                    status("THINKING", "");
                    byte[] audio = postForAudio("/v1/hello",
                        "{}".getBytes("UTF-8"), "application/json");
                    playAudio(audio, "audio/wav");
                    status("READY", "");
                } catch (Throwable t) {
                    status("ERROR", errorName(t));
                } finally {
                    busy = false;
                }
            }
        }).start();
    }

    public void startRecording() {
        if (busy || recordingNow) return;
        busy = true;
        status("CONNECTING", "");
        new Thread(new Runnable() {
            public void run() {
                try {
                    releaseRecorder();
                    recorder = Manager.createPlayer("capture://audio");
                    if (recorder == null) {
                        throw new Exception("No audio capture player");
                    }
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
                    final int session = ++recordingSession;
                    status("RECORDING", "");

                    new Thread(new Runnable() {
                        public void run() {
                            try { Thread.sleep(MAX_RECORDING_MS); }
                            catch (InterruptedException ignored) { }
                            if (recordingNow && recordingSession == session) {
                                stopAndAsk();
                            }
                        }
                    }).start();
                } catch (Throwable t) {
                    busy = false;
                    recordingNow = false;
                    releaseRecorder();
                    status("ERROR", errorName(t));
                }
            }
        }).start();
    }

    public synchronized void stopAndAsk() {
        if (!recordingNow || busy) return;
        busy = true;
        recordingNow = false;
        status("THINKING", "");

        new Thread(new Runnable() {
            public void run() {
                try {
                    String mime = recordControl.getContentType();
                    recordControl.stopRecord();
                    recordControl.commit();
                    byte[] audio = recording.toByteArray();
                    releaseRecorder();
                    recording = null;

                    if (audio == null || audio.length == 0) {
                        throw new Exception("Empty recording");
                    }
                    if (audio.length > MAX_RECORDING_BYTES) {
                        throw new Exception("Recording exceeded size limit");
                    }
                    if (mime == null || mime.length() == 0) {
                        throw new Exception("Recorder did not report audio MIME type");
                    }

                    status("CONNECTING", "");
                    byte[] answer = postForAudio("/v1/ask", audio, mime);
                    playAudio(answer, "audio/wav");
                    status("READY", "");
                } catch (Throwable t) {
                    status("ERROR", errorName(t));
                } finally {
                    releaseRecorder();
                    recording = null;
                    busy = false;
                }
            }
        }).start();
    }

    private byte[] postForAudio(String path, byte[] body, String contentType)
            throws Exception {
        HttpConnection connection = null;
        OutputStream output = null;
        InputStream input = null;
        try {
            connection = (HttpConnection) Connector.open(
                GATEWAY + path, Connector.READ_WRITE, true);
            connection.setRequestMethod(HttpConnection.POST);
            connection.setRequestProperty("User-Agent",
                "AshaAI-JavaME/0.1.0 Nokia-Asha-210");
            connection.setRequestProperty("Authorization",
                "Bearer " + DEVICE_TOKEN);
            connection.setRequestProperty("Content-Type", contentType);
            connection.setRequestProperty("Cache-Control", "no-store");

            output = connection.openOutputStream();
            output.write(body);
            output.flush();
            output.close();
            output = null;

            int code = connection.getResponseCode();
            if (code != HttpConnection.HTTP_OK) {
                throw new Exception("Gateway HTTP " + code);
            }

            String responseType = connection.getType();
            if (responseType != null &&
                    responseType.toLowerCase().indexOf("audio/") != 0) {
                throw new Exception("Unexpected response type: " + responseType);
            }

            input = connection.openInputStream();
            return readLimited(input, MAX_RESPONSE_BYTES);
        } finally {
            if (input != null) {
                try { input.close(); } catch (Throwable ignored) { }
            }
            if (output != null) {
                try { output.close(); } catch (Throwable ignored) { }
            }
            if (connection != null) {
                try { connection.close(); } catch (Throwable ignored) { }
            }
        }
    }

    private byte[] readLimited(InputStream input, int limit) throws Exception {
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        byte[] buffer = new byte[1024];
        int total = 0;
        int count;
        while ((count = input.read(buffer)) != -1) {
            total += count;
            if (total > limit) {
                throw new Exception("Server response exceeded size limit");
            }
            result.write(buffer, 0, count);
        }
        return result.toByteArray();
    }

    private void playAudio(byte[] data, String mime) throws Exception {
        if (data == null || data.length == 0) {
            throw new Exception("Empty speech response");
        }
        Player player = null;
        String stage = "creating audio player";
        try {
            player = Manager.createPlayer(new ByteArrayInputStream(data), mime);
            if (player == null) throw new Exception("No playback player");
            stage = "realizing audio player";
            player.realize();
            stage = "starting audio player";
            player.start();
            status("SPEAKING", "");

            int waited = 0;
            while (player.getState() == Player.STARTED && waited < 60000) {
                Thread.sleep(200);
                waited += 200;
            }
            if (player.getState() == Player.STARTED) {
                throw new Exception("Audio playback timed out");
            }
        } catch (Throwable t) {
            throw new Exception(stage + ": " + errorName(t));
        } finally {
            if (player != null) {
                try { player.close(); } catch (Throwable ignored) { }
            }
        }
    }

    public synchronized void pause() {
        if (recordingNow && !busy) stopAndAsk();
    }

    public synchronized void shutdown() {
        if (recordingNow && recordControl != null) {
            try { recordControl.stopRecord(); } catch (Throwable ignored) { }
            try { recordControl.commit(); } catch (Throwable ignored) { }
            recordingNow = false;
        }
        releaseRecorder();
        recording = null;
    }

    private void releaseRecorder() {
        if (recorder != null) {
            try { recorder.stop(); } catch (Throwable ignored) { }
            try { recorder.close(); } catch (Throwable ignored) { }
        }
        recorder = null;
        recordControl = null;
    }

    private String errorName(Throwable t) {
        String name = t.getClass().getName();
        String message = t.getMessage();
        if (message != null && message.length() > 0) {
            name += ": " + message;
        }
        return name;
    }

    private void status(String state, String detail) {
        if (listener != null) listener.onAppStatus(state, detail);
    }
}
