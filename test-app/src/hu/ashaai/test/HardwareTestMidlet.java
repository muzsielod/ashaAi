package hu.ashaai.test;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Vector;
import javax.microedition.io.Connector;
import javax.microedition.io.HttpConnection;
import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.CommandListener;
import javax.microedition.lcdui.Display;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.Graphics;
import javax.microedition.midlet.MIDlet;
import javax.microedition.media.Manager;
import javax.microedition.media.Player;
import javax.microedition.media.control.RecordControl;

/**
 * Temporary diagnostic MIDlet for Nokia Asha 210 / Series 40.
 * Uses only CLDC 1.1, MIDP 2.1 and optional JSR-135 APIs.
 * No recording is written to persistent storage or transmitted.
 */
public final class HardwareTestMidlet extends MIDlet implements CommandListener {
    private TestCanvas canvas;
    private Player recorder;
    private RecordControl recordControl;
    private ByteArrayOutputStream recording;
    private byte[] recordedBytes;
    private String recordMime = "unknown";
    private String status = "Ready";
    private String detail = "Select a test. Press keys to identify them.";
    private boolean recordingNow;
    private boolean busy;

    private final Command recordCommand = new Command("Start recording", Command.SCREEN, 1);
    private final Command stopCommand = new Command("Stop recording", Command.SCREEN, 1);
    private final Command playCommand = new Command("Play recording", Command.SCREEN, 2);
    private final Command audioInfoCommand = new Command("Audio capabilities", Command.SCREEN, 3);
    private final Command httpsCommand = new Command("HTTPS test", Command.SCREEN, 4);
    private final Command clearCommand = new Command("Clear log", Command.SCREEN, 5);
    private final Command exitCommand = new Command("Exit", Command.EXIT, 9);

    protected void startApp() {
        if (canvas == null) {
            canvas = new TestCanvas();
            canvas.addCommand(recordCommand);
            canvas.addCommand(stopCommand);
            canvas.addCommand(playCommand);
            canvas.addCommand(audioInfoCommand);
            canvas.addCommand(httpsCommand);
            canvas.addCommand(clearCommand);
            canvas.addCommand(exitCommand);
            canvas.setCommandListener(this);
        }
        Display.getDisplay(this).setCurrent(canvas);
        canvas.repaint();
    }

    protected void pauseApp() { }

    protected void destroyApp(boolean unconditional) {
        releaseRecorder();
    }

    public void commandAction(Command command, Displayable displayable) {
        if (command == exitCommand) {
            try { destroyApp(true); } catch (Exception ignored) { }
            notifyDestroyed();
        } else if (command == recordCommand) {
            startRecording();
        } else if (command == stopCommand) {
            stopRecording();
        } else if (command == playCommand) {
            playRecording();
        } else if (command == audioInfoCommand) {
            inspectAudio();
        } else if (command == httpsCommand) {
            runHttpsTest();
        } else if (command == clearCommand) {
            status = "Log cleared";
            detail = "Press physical keys to identify their key codes.";
            canvas.repaint();
        }
    }

    private void setStatus(String s, String d) {
        status = s;
        detail = d;
        if (canvas != null) canvas.repaint();
    }

    private void inspectAudio() {
        StringBuffer b = new StringBuffer();
        try {
            String[] protocols = Manager.getSupportedProtocols("capture");
            b.append("Capture protocols: ");
            if (protocols == null || protocols.length == 0) b.append("none reported");
            else {
                for (int i = 0; i < protocols.length; i++) {
                    if (i > 0) b.append(", ");
                    b.append(protocols[i]);
                }
            }
        } catch (Throwable t) {
            b.append("Protocol query: ").append(errorName(t));
        }
        try {
            String[] types = Manager.getSupportedContentTypes("capture");
            b.append(" | Types: ");
            if (types == null || types.length == 0) b.append("none reported");
            else {
                for (int i = 0; i < types.length; i++) {
                    if (i > 0) b.append(", ");
                    b.append(types[i]);
                }
            }
        } catch (Throwable t) {
            b.append(" | Type query: ").append(errorName(t));
        }
        setStatus("Audio API probe", b.toString());
    }

    private void startRecording() {
        if (busy || recordingNow) return;
        busy = true;
        setStatus("Recording setup", "Requesting capture://audio");
        new Thread(new Runnable() {
            public void run() {
                try {
                    releaseRecorder();
                    recorder = Manager.createPlayer("capture://audio");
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
                    setStatus("RECORDING", "Speak now. Choose Stop recording after a few seconds.");
                } catch (Throwable t) {
                    busy = false;
                    recordingNow = false;
                    setStatus("Recording failed", errorName(t));
                    releaseRecorder();
                }
            }
        }).start();
    }

    private void stopRecording() {
        if (!recordingNow || busy) return;
        busy = true;
        setStatus("Finishing recording", "Stopping recorder and committing audio");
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
                    setStatus(count > 0 ? "Recording captured" : "Empty recording",
                        "Bytes: " + count + " | MIME: " + recordMime);
                } catch (Throwable t) {
                    recordingNow = false;
                    busy = false;
                    setStatus("Recording stop failed", errorName(t));
                } finally {
                    releaseRecorder();
                }
            }
        }).start();
    }

    private void playRecording() {
        if (recordedBytes == null || recordedBytes.length == 0 || busy || recordingNow) {
            setStatus("Nothing to play", "Record a short sample first.");
            return;
        }
        busy = true;
        final byte[] data = recordedBytes;
        final String mime = recordMime;
        new Thread(new Runnable() {
            public void run() {
                Player player = null;
                try {
                    player = Manager.createPlayer(new java.io.ByteArrayInputStream(data), mime);
                    player.realize();
                    player.start();
                    setStatus("Playing sample", "Listen to the phone loudspeaker.");
                    while (player.getState() == Player.STARTED) {
                        Thread.sleep(200);
                    }
                    setStatus("Playback finished", "Was the recording audible and clear?");
                } catch (Throwable t) {
                    setStatus("Playback failed", errorName(t));
                } finally {
                    if (player != null) {
                        try { player.close(); } catch (Throwable ignored) { }
                    }
                    busy = false;
                }
            }
        }).start();
    }

    private void runHttpsTest() {
        if (busy || recordingNow) return;
        busy = true;
        setStatus("HTTPS test", "Connecting to https://example.com/");
        new Thread(new Runnable() {
            public void run() {
                HttpConnection connection = null;
                InputStream in = null;
                try {
                    connection = (HttpConnection) Connector.open("https://example.com/",
                        Connector.READ, true);
                    connection.setRequestMethod(HttpConnection.GET);
                    int code = connection.getResponseCode();
                    in = connection.openInputStream();
                    int total = 0;
                    byte[] buffer = new byte[256];
                    int n;
                    while ((n = in.read(buffer)) != -1 && total < 1024) total += n;
                    setStatus("HTTPS response: " + code,
                        "TLS + HTTP succeeded. Read bytes: " + total);
                } catch (Throwable t) {
                    setStatus("HTTPS failed", errorName(t));
                } finally {
                    if (in != null) try { in.close(); } catch (Exception ignored) { }
                    if (connection != null) try { connection.close(); } catch (Exception ignored) { }
                    busy = false;
                }
            }
        }).start();
    }

    private String errorName(Throwable t) {
        String name = t.getClass().getName();
        String message = t.getMessage();
        if (message != null && message.length() > 0) name += ": " + message;
        return name;
    }

    private void releaseRecorder() {
        if (recorder != null) {
            try { recorder.stop(); } catch (Throwable ignored) { }
            try { recorder.close(); } catch (Throwable ignored) { }
        }
        recorder = null;
        recordControl = null;
    }

    private final class TestCanvas extends Canvas {
        protected void paint(Graphics g) {
            g.setColor(255, 255, 255);
            g.fillRect(0, 0, getWidth(), getHeight());
            g.setColor(0, 0, 0);
            g.drawString("AshaAI Hardware Test", 3, 3, Graphics.TOP | Graphics.LEFT);
            g.drawString(status, 3, 25, Graphics.TOP | Graphics.LEFT);
            drawWrapped(g, detail, 3, 48, getWidth() - 6);
            g.drawString("Key events appear below:", 3, getHeight() - 58,
                Graphics.TOP | Graphics.LEFT);
            g.drawString(lastKey, 3, getHeight() - 40, Graphics.TOP | Graphics.LEFT);
            g.drawString("Menu: tests    Back: exit", 3, getHeight() - 20,
                Graphics.TOP | Graphics.LEFT);
        }

        private String lastKey = "No key pressed yet";

        protected void keyPressed(int keyCode) {
            lastKey = "DOWN code=" + keyCode + " name=" + getKeyNameSafe(keyCode);
            repaint();
        }

        protected void keyReleased(int keyCode) {
            lastKey = "UP code=" + keyCode + " name=" + getKeyNameSafe(keyCode);
            repaint();
        }

        protected void keyRepeated(int keyCode) {
            lastKey = "HELD/REPEAT code=" + keyCode + " name=" + getKeyNameSafe(keyCode);
            repaint();
        }

        private String getKeyNameSafe(int code) {
            try { return getKeyName(code); }
            catch (Throwable t) { return "?"; }
        }

        private void drawWrapped(Graphics g, String value, int x, int y, int width) {
            String remaining = value;
            int lineY = y;
            while (remaining.length() > 0 && lineY < getHeight() - 65) {
                int chars = Math.min(remaining.length(), Math.max(12, width / 6));
                if (chars < remaining.length()) {
                    int split = remaining.lastIndexOf(' ', chars);
                    if (split > 0) chars = split;
                }
                g.drawString(remaining.substring(0, chars), x, lineY,
                    Graphics.TOP | Graphics.LEFT);
                remaining = remaining.substring(chars).trim();
                lineY += 15;
            }
        }
    }
}
