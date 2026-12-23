package hu.ashaai.test;

import java.io.InputStream;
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

/**
 * Diagnostic MIDlet for Nokia Asha 210 / Series 40.
 * Targets CLDC 1.1 + MIDP 2.0/2.1.
 * JSR-135 is isolated in AudioTestBridge.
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
    private final Command httpCommand = new Command("HTTP test", Command.SCREEN, 4);
    private final Command httpsCommand = new Command("HTTPS test", Command.SCREEN, 5);
    private final Command clearCommand = new Command("Clear key display", Command.SCREEN, 6);
    private final Command exitCommand = new Command("Exit", Command.EXIT, 9);

    protected void startApp() {
        if (canvas == null) {
            canvas = new TestCanvas();
            canvas.addCommand(recordCommand);
            canvas.addCommand(stopCommand);
            canvas.addCommand(playCommand);
            canvas.addCommand(audioInfoCommand);
            canvas.addCommand(httpCommand);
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
        } else if (command == httpCommand) {
            runHttpTest(false);
        } else if (command == httpsCommand) {
            runHttpTest(true);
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
        if (canvas != null) canvas.resetScrollAndPaint();
    }

    private void runHttpTest(final boolean secure) {
        if (busy) return;
        busy = true;
        final String scheme = secure ? "HTTPS" : "HTTP";
        final String url = (secure ? "https" : "http") + "://example.com/";
        setStatus(scheme + " test", "Opening " + url);
        new Thread(new Runnable() {
            public void run() {
                HttpConnection connection = null;
                InputStream in = null;
                String stage = "Connector.open";
                try {
                    connection = (HttpConnection) Connector.open(url, Connector.READ, true);
                    stage = "setRequestMethod";
                    connection.setRequestMethod(HttpConnection.GET);
                    stage = "getResponseCode";
                    int code = connection.getResponseCode();
                    stage = "openInputStream";
                    in = connection.openInputStream();
                    stage = "read response";
                    int total = 0;
                    byte[] buffer = new byte[128];
                    int n;
                    while ((n = in.read(buffer)) != -1 && total < 512) total += n;
                    setStatus(scheme + " response: " + code,
                        "Connected to example.com. Read bytes: " + total);
                } catch (Throwable t) {
                    setStatus(scheme + " failed at " + stage,
                        "URL: " + url + " | " + errorName(t));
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
        private int scrollOffset;

        protected void paint(Graphics g) {
            g.setColor(255, 255, 255);
            g.fillRect(0, 0, getWidth(), getHeight());
            g.setColor(0, 0, 0);
            g.drawString("AshaAI Hardware Test", 3, 3, Graphics.TOP | Graphics.LEFT);

            Vector lines = new Vector();
            int maxChars = Math.max(14, (getWidth() - 8) / 6);
            appendWrapped(lines, status, maxChars);
            lines.addElement("");
            appendWrapped(lines, detail, maxChars);

            int firstY = 23;
            int footerY = getHeight() - 55;
            int visibleLines = Math.max(1, (footerY - firstY) / 14);
            int maxScroll = Math.max(0, lines.size() - visibleLines);
            if (scrollOffset > maxScroll) scrollOffset = maxScroll;

            int lineY = firstY;
            int end = Math.min(lines.size(), scrollOffset + visibleLines);
            for (int i = scrollOffset; i < end; i++) {
                String line = (String) lines.elementAt(i);
                if (line.length() > 0) {
                    g.drawString(line, 3, lineY, Graphics.TOP | Graphics.LEFT);
                }
                lineY += 14;
            }

            g.drawString("Key: " + lastKey, 3, getHeight() - 49,
                Graphics.TOP | Graphics.LEFT);
            g.drawString("UP/DOWN: scroll  |  Menu: tests", 3, getHeight() - 31,
                Graphics.TOP | Graphics.LEFT);
            g.drawString("Back: exit", 3, getHeight() - 15,
                Graphics.TOP | Graphics.LEFT);
        }

        private void appendWrapped(Vector lines, String value, int maxChars) {
            if (value == null || value.length() == 0) {
                lines.addElement("");
                return;
            }
            int start = 0;
            while (start < value.length()) {
                int newline = value.indexOf('\n', start);
                int logicalEnd = newline < 0 ? value.length() : newline;
                if (logicalEnd == start) {
                    lines.addElement("");
                    start++;
                    continue;
                }
                int lineStart = start;
                while (lineStart < logicalEnd) {
                    int end = Math.min(logicalEnd, lineStart + maxChars);
                    if (end < logicalEnd) {
                        int split = value.lastIndexOf(' ', end);
                        if (split > lineStart) end = split;
                    }
                    if (end <= lineStart) end = Math.min(logicalEnd, lineStart + maxChars);
                    String line = value.substring(lineStart, end).trim();
                    lines.addElement(line);
                    lineStart = end;
                    while (lineStart < logicalEnd && value.charAt(lineStart) == ' ') lineStart++;
                }
                start = logicalEnd + 1;
            }
        }

        protected void keyPressed(int keyCode) {
            lastKey = "DOWN " + keyCode + " " + getKeyNameSafe(keyCode);
            if (keyCode == UP) scrollOffset = Math.max(0, scrollOffset - 1);
            else if (keyCode == DOWN) scrollOffset++;
            repaint();
        }

        protected void keyReleased(int keyCode) {
            lastKey = "UP " + keyCode + " " + getKeyNameSafe(keyCode);
            repaint();
        }

        protected void keyRepeated(int keyCode) {
            lastKey = "HELD " + keyCode + " " + getKeyNameSafe(keyCode);
            if (keyCode == UP) scrollOffset = Math.max(0, scrollOffset - 1);
            else if (keyCode == DOWN) scrollOffset++;
            repaint();
        }

        private String getKeyNameSafe(int code) {
            try { return getKeyName(code); }
            catch (Throwable t) { return "?"; }
        }

        void clearKeyDisplay() {
            lastKey = "No key pressed yet";
            repaint();
        }

        void resetScrollAndPaint() {
            scrollOffset = 0;
            repaint();
        }
    }
}
