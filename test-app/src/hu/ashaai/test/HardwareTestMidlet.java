package hu.ashaai.test;

import java.io.InputStream;
import java.util.Vector;
import java.util.Calendar;
import javax.microedition.io.Connector;
import javax.microedition.io.HttpConnection;
import javax.microedition.io.HttpsConnection;
import javax.microedition.io.SecurityInfo;
import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.CommandListener;
import javax.microedition.lcdui.Display;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.Font;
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
    private final Command httpsCommand = new Command("HTTPS test (5 hosts)", Command.SCREEN, 5);
    private final Command scrollUpCommand = new Command("Scroll log up", Command.SCREEN, 6);
    private final Command scrollDownCommand = new Command("Scroll log down", Command.SCREEN, 7);
    private final Command clearCommand = new Command("Clear key display", Command.SCREEN, 8);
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
            canvas.addCommand(scrollUpCommand);
            canvas.addCommand(scrollDownCommand);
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
        } else if (command == scrollUpCommand) {
            if (canvas != null) canvas.scrollBy(-3);
        } else if (command == scrollDownCommand) {
            if (canvas != null) canvas.scrollBy(3);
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
        if (secure) {
            runHttpsDiagnostic();
            return;
        }
        if (busy) return;
        busy = true;
        final String scheme = "HTTP";
        final String url = "http://example.com/";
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

    /**
     * Probes independent HTTPS hosts and the exact Gemini API origin. A response code proves that the
     * handset completed TLS and received an HTTP response from that host.
     * SecurityInfo is collected separately so its failure does not turn a
     * successful HTTPS request into a false negative.
     */
    private void runHttpsDiagnostic() {
        if (busy) return;
        busy = true;
        final String[] urls = new String[] {
            "https://example.com/",
            "https://www.google.com/",
            // No API key is sent; any HTTP response still confirms TLS succeeded.
            "https://generativelanguage.googleapis.com/v1beta/models",
            "https://www.cloudflare.com/",
            "https://ashaai-tls-check.muzsielod.workers.dev/health"
        };
        setStatus("HTTPS diagnostic", "Phone clock: " + deviceClock() +
            "\nPlatform: " + systemProperty("microedition.platform") +
            "\nTesting five HTTPS hosts, including the AshaAI gateway host probe. No user data is sent.");
        new Thread(new Runnable() {
            public void run() {
                StringBuffer report = new StringBuffer();
                int successes = 0;
                try {
                    report.append("Phone clock: ").append(deviceClock()).append('\n');
                    report.append("Platform: ").append(systemProperty("microedition.platform")).append('\n');
                    report.append("Configuration: ").append(systemProperty("microedition.configuration")).append('\n');
                    report.append("Profile: ").append(systemProperty("microedition.profiles")).append("\n\n");
                    for (int i = 0; i < urls.length; i++) {
                        setStatus("HTTPS diagnostic " + (i + 1) + "/" + urls.length,
                            report.toString() + "Testing: " + urls[i]);
                        String outcome = probeHttps(urls[i]);
                        report.append(outcome).append("\n\n");
                        if (outcome.indexOf("TLS/HTTP OK") >= 0) successes++;
                        setStatus("HTTPS diagnostic " + (i + 1) + "/" + urls.length,
                            report.toString());
                    }
                    report.append("TLS/HTTP successes: ").append(successes)
                        .append("/").append(urls.length);
                    setStatus("HTTPS diagnostic complete", report.toString());
                } catch (Throwable t) {
                    report.append("\nDiagnostic error: ").append(errorName(t));
                    setStatus("HTTPS diagnostic interrupted", report.toString());
                } finally {
                    busy = false;
                }
            }
        }).start();
    }

    private String probeHttps(String url) {
        HttpConnection connection = null;
        String stage = "Connector.open";
        StringBuffer result = new StringBuffer();
        result.append(url);
        try {
            connection = (HttpConnection) Connector.open(url, Connector.READ, true);
            stage = "setRequestMethod";
            connection.setRequestMethod(HttpConnection.GET);
            connection.setRequestProperty("User-Agent", "AshaAI-Hardware-Test/0.1.6 (Nokia Asha 210; Java ME)");
            stage = "getResponseCode (TLS/HTTP handshake)";
            int code = connection.getResponseCode();
            result.append("\n  TLS/HTTP OK | HTTP status: ").append(code);

            stage = "getSecurityInfo";
            try {
                SecurityInfo info = ((HttpsConnection) connection).getSecurityInfo();
                if (info != null) {
                    result.append(" | Protocol: ").append(info.getProtocolName());
                    result.append(" | Cipher: ").append(info.getCipherSuite());
                } else {
                    result.append(" | TLS details: unavailable");
                }
            } catch (Throwable infoError) {
                result.append(" | TLS details unavailable: ").append(errorName(infoError));
            }
        } catch (Throwable t) {
            result.append("\n  FAILED at ").append(stage).append(" | ").append(errorName(t));
        } finally {
            if (connection != null) {
                try { connection.close(); } catch (Exception ignored) { }
            }
        }
        return result.toString();
    }

    private String deviceClock() {
        try {
            Calendar c = Calendar.getInstance();
            StringBuffer b = new StringBuffer();
            b.append(c.get(Calendar.YEAR)).append('-');
            appendTwoDigits(b, c.get(Calendar.MONTH) + 1);
            b.append('-');
            appendTwoDigits(b, c.get(Calendar.DAY_OF_MONTH));
            b.append(' ');
            appendTwoDigits(b, c.get(Calendar.HOUR_OF_DAY));
            b.append(':');
            appendTwoDigits(b, c.get(Calendar.MINUTE));
            return b.toString();
        } catch (Throwable t) {
            return "unavailable (" + errorName(t) + ")";
        }
    }

    private void appendTwoDigits(StringBuffer b, int value) {
        if (value < 10) b.append('0');
        b.append(value);
    }

    private String systemProperty(String name) {
        try {
            String value = System.getProperty(name);
            return value == null ? "not reported" : value;
        } catch (Throwable t) {
            return "unavailable";
        }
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
        private Font bodyFont = Font.getDefaultFont();

        protected void paint(Graphics g) {
            g.setColor(255, 255, 255);
            g.fillRect(0, 0, getWidth(), getHeight());
            g.setColor(0, 0, 0);
            g.setFont(bodyFont);
            g.drawString("AshaAI Hardware Test", 3, 2, Graphics.TOP | Graphics.LEFT);

            Vector lines = new Vector();
            int textWidth = Math.max(20, getWidth() - 8);
            appendWrapped(lines, status, bodyFont, textWidth);
            lines.addElement("");
            appendWrapped(lines, detail, bodyFont, textWidth);

            int lineHeight = bodyFont.getHeight() + 2;
            int firstY = bodyFont.getHeight() + 7;
            int footerHeight = lineHeight * 3 + 5;
            int footerY = getHeight() - footerHeight;
            int visibleLines = Math.max(1, (footerY - firstY) / lineHeight);
            int maxScroll = Math.max(0, lines.size() - visibleLines);
            if (scrollOffset > maxScroll) scrollOffset = maxScroll;
            if (scrollOffset < 0) scrollOffset = 0;

            int lineY = firstY;
            int end = Math.min(lines.size(), scrollOffset + visibleLines);
            for (int i = scrollOffset; i < end; i++) {
                String line = (String) lines.elementAt(i);
                if (line.length() > 0) {
                    g.drawString(line, 3, lineY, Graphics.TOP | Graphics.LEFT);
                }
                lineY += lineHeight;
            }

            g.setClip(0, footerY - 2, getWidth(), footerHeight + 2);
            String keyLine = fitText("Key: " + lastKey, bodyFont, textWidth);
            g.drawString(keyLine, 3, footerY, Graphics.TOP | Graphics.LEFT);
            String pageLine = "Log " + (scrollOffset + 1) + "-" +
                Math.min(lines.size(), scrollOffset + visibleLines) + "/" + lines.size();
            g.drawString(fitText(pageLine + "  UP/DOWN: scroll", bodyFont, textWidth),
                3, footerY + lineHeight, Graphics.TOP | Graphics.LEFT);
            g.drawString(fitText("Menu: tests    Back: exit", bodyFont, textWidth),
                3, footerY + lineHeight * 2, Graphics.TOP | Graphics.LEFT);
            g.setClip(0, 0, getWidth(), getHeight());
        }

        /**
         * Wrap against actual font pixel width, not an estimated character count.
         * Long unbroken exception/class names are split as well.
         */
        private void appendWrapped(Vector lines, String value, Font font, int maxWidth) {
            if (value == null || value.length() == 0) {
                lines.addElement("");
                return;
            }

            int logicalStart = 0;
            while (logicalStart < value.length()) {
                int newline = value.indexOf('\n', logicalStart);
                int logicalEnd = newline < 0 ? value.length() : newline;

                if (logicalEnd == logicalStart) {
                    lines.addElement("");
                    logicalStart++;
                    continue;
                }

                int lineStart = logicalStart;
                while (lineStart < logicalEnd) {
                    int pos = lineStart;
                    int lastSpace = -1;
                    while (pos < logicalEnd) {
                        String candidate = value.substring(lineStart, pos + 1);
                        if (font.stringWidth(candidate) > maxWidth) break;
                        if (value.charAt(pos) == ' ') lastSpace = pos;
                        pos++;
                    }

                    int lineEnd;
                    if (pos >= logicalEnd) {
                        lineEnd = logicalEnd;
                    } else if (pos == lineStart) {
                        // At least one character must be consumed for very narrow displays.
                        lineEnd = lineStart + 1;
                    } else if (lastSpace > lineStart) {
                        lineEnd = lastSpace;
                    } else {
                        lineEnd = pos;
                    }

                    String line = value.substring(lineStart, lineEnd).trim();
                    if (line.length() > 0) lines.addElement(line);
                    lineStart = lineEnd;
                    while (lineStart < logicalEnd && value.charAt(lineStart) == ' ') lineStart++;
                }

                logicalStart = logicalEnd + 1;
            }
        }

        private String fitText(String value, Font font, int maxWidth) {
            if (font.stringWidth(value) <= maxWidth) return value;
            String suffix = "...";
            int end = value.length();
            while (end > 0 && font.stringWidth(value.substring(0, end) + suffix) > maxWidth) {
                end--;
            }
            return value.substring(0, end) + suffix;
        }

        private int gameActionFor(int keyCode) {
            try { return getGameAction(keyCode); }
            catch (Throwable t) { return 0; }
        }

        private void moveScrollForKey(int keyCode) {
            int action = gameActionFor(keyCode);
            if (keyCode == UP || action == UP) scrollBy(-1);
            else if (keyCode == DOWN || action == DOWN) scrollBy(1);
        }

        protected void keyPressed(int keyCode) {
            int action = gameActionFor(keyCode);
            if (keyCode == UP || keyCode == DOWN || action == UP || action == DOWN) {
                moveScrollForKey(keyCode);
                lastKey = "NAV " + keyCode;
            } else {
                lastKey = "DOWN " + keyCode + " " + getKeyNameSafe(keyCode);
            }
            repaint();
        }

        protected void keyReleased(int keyCode) {
            if (keyCode != UP && keyCode != DOWN) {
                lastKey = "UP " + keyCode + " " + getKeyNameSafe(keyCode);
            }
            repaint();
        }

        protected void keyRepeated(int keyCode) {
            int action = gameActionFor(keyCode);
            if (keyCode == UP || keyCode == DOWN || action == UP || action == DOWN) {
                moveScrollForKey(keyCode);
            } else {
                lastKey = "HELD " + keyCode + " " + getKeyNameSafe(keyCode);
            }
            repaint();
        }

        private String getKeyNameSafe(int code) {
            try { return getKeyName(code); }
            catch (Throwable t) { return "?"; }
        }

        void scrollBy(int amount) {
            scrollOffset += amount;
            if (scrollOffset < 0) scrollOffset = 0;
            repaint();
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
