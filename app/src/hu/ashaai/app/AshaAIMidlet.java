package hu.ashaai.app;

import javax.microedition.lcdui.Alert;
import javax.microedition.lcdui.AlertType;
import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.CommandListener;
import javax.microedition.lcdui.Display;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.Font;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.TextBox;
import javax.microedition.lcdui.TextField;
import javax.microedition.midlet.MIDlet;

/**
 * First real-device MVP. The temporary API-key editor is only for direct
 * Gemini connectivity testing; the key is held in memory and never stored.
 */
public final class AshaAIMidlet extends MIDlet
        implements CommandListener, AppStatusListener {
    private AppCanvas canvas;
    private VoiceEngine engine;
    private TextBox keyBox;
    private boolean keyPasteMode;

    private final Command keyCommand =
        new Command("Set Gemini API key", Command.SCREEN, 1);
    private final Command checkCommand =
        new Command("Test Gemini", Command.SCREEN, 2);
    private final Command helloCommand =
        new Command("Say hello", Command.SCREEN, 3);
    private final Command recordCommand =
        new Command("Record question", Command.SCREEN, 4);
    private final Command sendCommand =
        new Command("Stop and send", Command.SCREEN, 5);
    private final Command saveKeyCommand =
        new Command("Use key", Command.OK, 1);
    private final Command pasteKeyCommand =
        new Command("Paste key", Command.SCREEN, 2);
    private final Command hideKeyCommand =
        new Command("Hide key", Command.SCREEN, 2);
    private final Command cancelKeyCommand =
        new Command("Cancel", Command.CANCEL, 3);
    private final Command exitCommand =
        new Command("Exit", Command.EXIT, 9);

    protected void startApp() {
        if (canvas == null) {
            canvas = new AppCanvas();
            canvas.addCommand(keyCommand);
            canvas.addCommand(checkCommand);
            canvas.addCommand(helloCommand);
            canvas.addCommand(recordCommand);
            canvas.addCommand(sendCommand);
            canvas.addCommand(exitCommand);
            canvas.setCommandListener(this);
            engine = new VoiceEngine(this);
        }
        Display.getDisplay(this).setCurrent(canvas);
        canvas.repaint();
    }

    protected void pauseApp() {
        if (engine != null) engine.pause();
    }

    protected void destroyApp(boolean unconditional) {
        if (engine != null) engine.shutdown();
    }

    public void commandAction(Command command, Displayable displayable) {
        if (displayable == keyBox) {
            if (command == saveKeyCommand) {
                String value = keyBox.getString();
                if (engine != null) engine.setApiKey(value);
                keyBox.setString("");
                keyBox = null;
                keyPasteMode = false;
                Display.getDisplay(this).setCurrent(canvas);
                onAppStatus("READY", "Key held in memory only");
            } else if (command == pasteKeyCommand) {
                prepareNativePaste();
            } else if (command == hideKeyCommand) {
                setKeyPasteMode(false);
            } else if (command == cancelKeyCommand) {
                keyBox.setString("");
                keyBox = null;
                keyPasteMode = false;
                Display.getDisplay(this).setCurrent(canvas);
            }
            return;
        }

        if (command == exitCommand) {
            if (engine != null) engine.shutdown();
            notifyDestroyed();
        } else if (command == keyCommand) {
            openKeyEditor();
        } else if (command == checkCommand) {
            engine.testGeminiConnection();
        } else if (command == helloCommand) {
            engine.sayHello();
        } else if (command == recordCommand) {
            engine.startRecording();
        } else if (command == sendCommand) {
            engine.stopAndAsk();
        }
    }

    private void openKeyEditor() {
        keyPasteMode = false;
        keyBox = new TextBox("Gemini API key", "", 256, TextField.PASSWORD);
        keyBox.addCommand(saveKeyCommand);
        keyBox.addCommand(pasteKeyCommand);
        keyBox.addCommand(cancelKeyCommand);
        keyBox.setCommandListener(this);
        Display.getDisplay(this).setCurrent(keyBox);
    }

    /**
     * MIDP has no standard clipboard-read API. On supported Nokia firmware,
     * the device's native text editor can handle Paste once the field is no
     * longer in PASSWORD mode. The actual paste remains a handset UI action.
     */
    private void prepareNativePaste() {
        if (keyBox == null) return;
        keyBox.setString("");
        setKeyPasteMode(true);

        Alert alert = new Alert(
            "Paste Gemini key",
            "Paste mode is enabled. Close this message, then use the phone's " +
            "own text-editor Paste option in the key field. The key will be " +
            "visible while paste mode is on. Choose Use key when finished.",
            null,
            AlertType.INFO);
        alert.setTimeout(Alert.FOREVER);
        Display.getDisplay(this).setCurrent(alert, keyBox);
    }

    private void setKeyPasteMode(boolean enabled) {
        if (keyBox == null) return;
        keyPasteMode = enabled;
        keyBox.setConstraints(enabled ? TextField.ANY : TextField.PASSWORD);
        keyBox.setTitle(enabled ? "Paste Gemini API key" : "Gemini API key");
        if (enabled) {
            keyBox.removeCommand(pasteKeyCommand);
            keyBox.addCommand(hideKeyCommand);
        } else {
            keyBox.removeCommand(hideKeyCommand);
            keyBox.addCommand(pasteKeyCommand);
        }
    }

    public void onAppStatus(String state, String detail) {
        if (canvas != null) canvas.setState(state, detail);
    }

    private final class AppCanvas extends Canvas {
        private String state = "READY";
        private String detail = "Set Gemini API key first";
        private Font font = Font.getDefaultFont();

        void setState(String nextState, String nextDetail) {
            state = nextState == null ? "READY" : nextState;
            detail = nextDetail == null ? "" : nextDetail;
            repaint();
        }

        protected void paint(Graphics g) {
            int width = getWidth();
            int height = getHeight();
            int cx = width / 2;
            int cy = height / 2 - 8;
            int diameter = Math.min(width, height) / 2;

            g.setColor(248, 250, 252);
            g.fillRect(0, 0, width, height);

            if ("RECORDING".equals(state)) {
                g.setColor(205, 55, 55);
            } else if ("CONNECTING".equals(state) || "THINKING".equals(state)) {
                g.setColor(225, 148, 42);
            } else if ("SPEAKING".equals(state)) {
                g.setColor(48, 145, 104);
            } else if ("ERROR".equals(state)) {
                g.setColor(170, 45, 45);
            } else {
                g.setColor(44, 104, 160);
            }
            g.fillArc(cx - diameter / 2, cy - diameter / 2,
                diameter, diameter, 0, 360);

            g.setColor(255, 255, 255);
            int eyeY = cy - diameter / 8;
            int eyeSize = Math.max(4, diameter / 12);
            g.fillArc(cx - diameter / 5 - eyeSize / 2, eyeY,
                eyeSize, eyeSize, 0, 360);
            g.fillArc(cx + diameter / 5 - eyeSize / 2, eyeY,
                eyeSize, eyeSize, 0, 360);
            g.drawArc(cx - diameter / 5, cy + diameter / 10,
                diameter * 2 / 5, diameter / 4, 200, 140);

            g.setColor(20, 32, 45);
            g.setFont(font);
            String label = "AshaAI";
            g.drawString(label, cx - font.stringWidth(label) / 2,
                cy + diameter / 2 + 5, Graphics.TOP | Graphics.LEFT);

            if (detail != null && detail.length() > 0) {
                String diagnostic = fitText(detail, width - 10);
                int detailY = height - font.getHeight() * 2 - 8;
                g.drawString(diagnostic, cx - font.stringWidth(diagnostic) / 2,
                    detailY, Graphics.TOP | Graphics.LEFT);
            }

            String stateLabel = state;
            int stateY = height - font.getHeight() - 5;
            g.drawString(stateLabel, cx - font.stringWidth(stateLabel) / 2,
                stateY, Graphics.TOP | Graphics.LEFT);
        }

        private String fitText(String value, int maxWidth) {
            if (font.stringWidth(value) <= maxWidth) return value;
            int end = value.length();
            while (end > 0 &&
                    font.stringWidth(value.substring(0, end) + "...") > maxWidth) {
                end--;
            }
            return value.substring(0, end) + "...";
        }
    }
}
