package hu.ashaai.test;

import java.io.InputStream;
import javax.microedition.io.Connector;
import javax.microedition.io.HttpConnection;
import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.CommandListener;
import javax.microedition.lcdui.Display;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.Graphics;
import javax.microedition.midlet.MIDlet;

/**
 * Diagnostic MIDlet for Nokia Asha 210 / Series 40.
 * Targets CLDC 1.1 + MIDP 2.0/2.1.
 * JSR-135 is isolated in AudioTestBridge so key/network tests remain usable
 * on firmware which does not provide the optional Mobile Media API.
 */
public final class HardwareTestMidlet extends MIDlet
        implements CommandListener, TestStatusListener {
    private TestCanvas canvas;
    private AudioTestBridge audioTest;
    private volatile String status = "Ready";
    private volatile String detail = "Open Menu to select a test. Try the Facebook key.";
    private volatile boolean busy;

    private final Command recordCommand = new Command("Start recording", Command.SCREEN, 1);
    private final Command stopCommand = new Command("Stop recording", Command.SCREEN, 1);
    private final Command playCommand = new Command("Play recording", Command.SCREEN, 2);
    private final Command audioInfoCommand = new Command("Audio capabilities", Command.SCREEN, 3);
    private final Command httpsCommand = new Command("HTTPS test", Command.SCREEN, 4);
    private final Command clearCommand = new Command("Clear key display", Command.SCREEN, 5);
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

    protected void pauseApp() {
        if (audioTest != null) audioTest.shutdown();
    }

    protected void destroyApp(boolean unconditional) {
        if (audioTest != null) audioTest.shutdown();
    }

    public void commandAction(Command command, Displayable displayable) {
        if (command == exitCommand) {
            try { destroyApp(true); } catch (Throwable ignored) { }
            notifyDestroyed();
        } else if (command == recordCommand) {
            AudioTestBridge test = audio();
            if (test != null) test.startRecording();
        } else if (command == stopCommand) {
            AudioTestBridge test = audio();
            if (test != null) test.stopRecording();
        } else if (command == playCommand) {
            AudioTestBridge test = audio();
            if (test != null) test.playRecording();
        } else if (command == audioInfoCommand) {
            AudioTestBridge test = audio();
            if (test != null) test.inspectAudio();
        } else if (command == httpsCommand) {
            runHttpsTest();
        } else if (command == clearCommand) {
            if (canvas != null) canvas.clearKeyDisplay();
            setStatus("Ready", "Key display cleared. Press a key to identify it.");
        }
    }

    private AudioTestBridge audio() {
        if (audioTest == null) {
            try {
                audioTest = new AudioTestBridge(this);
            } catch (Throwable t) {
                setStatus("Audio API unavailable", errorName(t));
            }
        }
        return audioTest;
    }

    public void onTestStatus(String newStatus, String newDetail) {
        setStatus(newStatus, newDetail);
    }

    private void setStatus(String newStatus, String newDetail) {
        status = newStatus;
        detail = newDetail;
        if (canvas != null) canvas.repaint();
    }

    private void runHttpsTest() {
        if (busy) return;
        busy = true;
        setStatus("HTTPS test", "Connecting to https://example.com/");
        new Thread(new Runnable() {
            public void run() {
                HttpConnection connection = null;
                InputStream in = null;
                try {
                    connection = (HttpConnection) Connector.open(
                        "https://example.com/", Connector.READ, true);
                    connection.setRequestMethod(HttpConnection.GET);
                    int code = connection.getResponseCode();
                    in = connection.openInputStream();
                    int total = 0;
                    byte[] buffer = new byte[256];
                    int n;
                    while ((n = in.read(buffer)) != -1 && total < 1024) {
                        total += n;
                    }
                    setStatus("HTTPS response: " + code,
                        "TLS + HTTPS succeeded. Bytes read: " + total);
                } catch (Throwable t) {
                    setStatus("HTTPS failed", errorName(t));
                } finally {
                    if (in != null) {
                        try { in.close(); } catch (Exception ignored) { }
                    }
                    if (connection != null) {
                        try { connection.close(); } catch (Exception ignored) { }
                    }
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

    private final class TestCanvas extends Canvas {
        private String lastKey = "No key pressed yet";

        protected void paint(Graphics g) {
            g.setColor(255, 255, 255);
            g.fillRect(0, 0, getWidth(), getHeight());
            g.setColor(0, 0, 0);
            g.drawString("AshaAI Hardware Test", 3, 3, Graphics.TOP | Graphics.LEFT);
            g.drawString(status, 3, 25, Graphics.TOP | Graphics.LEFT);
            drawWrapped(g, detail, 3, 48, getWidth() - 6);
            g.drawString("Physical key event:", 3, getHeight() - 58,
                Graphics.TOP | Graphics.LEFT);
            g.drawString(lastKey, 3, getHeight() - 40,
                Graphics.TOP | Graphics.LEFT);
            g.drawString("Menu: tests    Back: exit", 3, getHeight() - 20,
                Graphics.TOP | Graphics.LEFT);
        }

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

        void clearKeyDisplay() {
            lastKey = "No key pressed yet";
            repaint();
        }
    }
}
