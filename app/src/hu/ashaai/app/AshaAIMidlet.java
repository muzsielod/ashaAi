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
import javax.microedition.lcdui.List;
import javax.microedition.lcdui.TextBox;
import javax.microedition.lcdui.TextField;
import javax.microedition.midlet.MIDlet;

/**
 * Voice-first AshaAI interface for Nokia Asha 210.
 * The center/select key is used as push-to-talk: press to record,
 * release to send. The API key remains in memory only.
 */
public final class AshaAIMidlet extends MIDlet
        implements CommandListener, AppStatusListener {
    private AppCanvas canvas;
    private VoiceEngine engine;
    private TextBox keyBox;
    private List optionsList;
    private Alert errorAlert;

    // Use native MIDP softkey placement: SCREEN on the left, EXIT on the right.
    private final Command optionsCommand =
        new Command("Options", Command.SCREEN, 1);
    private final Command exitCommand =
        new Command("Exit", Command.EXIT, 9);
    private final Command backCommand =
        new Command("Back", Command.BACK, 2);
    private final Command saveKeyCommand =
        new Command("Use key", Command.OK, 1);
    private final Command pasteKeyCommand =
        new Command("Paste key", Command.SCREEN, 2);
    private final Command hideKeyCommand =
        new Command("Hide key", Command.SCREEN, 2);
    private final Command cancelKeyCommand =
        new Command("Cancel", Command.CANCEL, 3);
    private final Command dismissErrorCommand =
        new Command("OK", Command.OK, 1);

    protected void startApp() {
        if (canvas == null) {
            canvas = new AppCanvas();
            // Let the phone's MIDP runtime own softkey placement.
            // Options remains on the left; Exit remains on the right.
            // The center FIRE/select key is handled by AppCanvas key events.
            canvas.addCommand(optionsCommand);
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
                Display.getDisplay(this).setCurrent(canvas);
                return;
            } else if (command == pasteKeyCommand) {
                prepareNativePaste();
                return;
            } else if (command == hideKeyCommand) {
                setKeyPasteMode(false);
                return;
            } else if (command == cancelKeyCommand) {
                keyBox.setString("");
                keyBox = null;
                Display.getDisplay(this).setCurrent(canvas);
                return;
            }
        }

        if (displayable == optionsList) {
            if (command == List.SELECT_COMMAND) {
                int selected = optionsList.getSelectedIndex();
                optionsList = null;
                Display.getDisplay(this).setCurrent(canvas);
                if (selected == 0) {
                    openKeyEditor();
                } else if (selected == 1) {
                    engine.testGeminiConnection();
                } else if (selected == 2) {
                    engine.sayHello();
                } else if (selected == 3) {
                    canvas.setKeyDiagnostic(true);
                }
            } else if (command == backCommand) {
                optionsList = null;
                Display.getDisplay(this).setCurrent(canvas);
            }
            return;
        }

        if (displayable == errorAlert) {
            if (command == dismissErrorCommand) {
                errorAlert = null;
                Display.getDisplay(this).setCurrent(canvas);
            }
            return;
        }

        if (displayable == canvas) {
            if (command == optionsCommand) {
                openOptions();
            } else if (command == exitCommand) {
                exitApp();
            }
        }
    }

    private void exitApp() {
        if (engine != null) engine.shutdown();
        notifyDestroyed();
    }

    private void openOptions() {
        optionsList = new List("Options", List.IMPLICIT);
        optionsList.append("Set Gemini API key", null);
        optionsList.append("Test Gemini", null);
        optionsList.append("Say hello", null);
        optionsList.append(canvas.isKeyDiagnostic()
            ? "End key test" : "Test key codes", null);
        optionsList.addCommand(backCommand);
        optionsList.setCommandListener(this);
        Display.getDisplay(this).setCurrent(optionsList);
    }

    private void openKeyEditor() {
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

    public void onAppStatus(final String state, final String detail) {
        final Display display = Display.getDisplay(this);
        display.callSerially(new Runnable() {
            public void run() {
                if (canvas != null) canvas.setState(state, detail);
                if ("ERROR".equals(state)) showErrorAlert(detail);
            }
        });
    }

    private void showErrorAlert(String detail) {
        String message = detail == null || detail.length() == 0
            ? "An unknown error occurred." : detail;
        errorAlert = new Alert("AshaAI error", message, null, AlertType.ERROR);
        errorAlert.addCommand(dismissErrorCommand);
        errorAlert.setCommandListener(this);
        errorAlert.setTimeout(Alert.FOREVER);
        Display.getDisplay(this).setCurrent(errorAlert, canvas);
    }

    private final class AppCanvas extends Canvas {
        private String state = "READY";
        private String detail = "Set your key in Options";
        private final Font font = Font.getDefaultFont();
        private final Font titleFont =
            Font.getFont(Font.FACE_SYSTEM, Font.STYLE_BOLD, Font.SIZE_LARGE);
        private final Font buttonFont =
            Font.getFont(Font.FACE_SYSTEM, Font.STYLE_BOLD, Font.SIZE_LARGE);
        private boolean askKeyDown;
        private boolean keyDiagnostic;
        private String keyDownInfo = "not received";
        private String keyUpInfo = "not received";

        boolean isKeyDiagnostic() {
            return keyDiagnostic;
        }

        void setKeyDiagnostic(boolean enabled) {
            keyDiagnostic = enabled;
            askKeyDown = false;
            if (enabled) {
                keyDownInfo = "not received";
                keyUpInfo = "not received";
                state = "KEY TEST";
                detail = "Press the center navigation key";
            } else {
                state = "READY";
                detail = "Hold center key to talk";
            }
            repaint();
        }

        void setState(String nextState, String nextDetail) {
            state = nextState == null ? "READY" : nextState;
            detail = nextDetail == null ? "" : nextDetail;
            repaint();
        }

        protected void keyPressed(int keyCode) {
            if (keyDiagnostic) {
                keyDownInfo = describeKey(keyCode);
                repaint();
                return;
            }
            if (isAskKey(keyCode) && !askKeyDown) {
                askKeyDown = true;
                if (engine != null) engine.startRecording();
            }
        }

        protected void keyReleased(int keyCode) {
            if (keyDiagnostic) {
                keyUpInfo = describeKey(keyCode);
                repaint();
                return;
            }
            if (isAskKey(keyCode) && askKeyDown) {
                askKeyDown = false;
                if (engine != null) engine.stopAndAsk();
            }
        }

        private boolean isAskKey(int keyCode) {
            // The Asha 210 keyboard spacebar can also be mapped to FIRE.
            // Never let typing a space start a recording.
            if (keyCode == ' ') return false;
            if (keyCode == -5 || keyCode == KEY_NUM5) return true;
            try {
                return getGameAction(keyCode) == FIRE;
            } catch (IllegalArgumentException ignored) {
                return false;
            }
        }

        private String describeKey(int keyCode) {
            String action = "none";
            try {
                int value = getGameAction(keyCode);
                if (value == FIRE) action = "FIRE";
                else if (value == UP) action = "UP";
                else if (value == DOWN) action = "DOWN";
                else if (value == LEFT) action = "LEFT";
                else if (value == RIGHT) action = "RIGHT";
            } catch (IllegalArgumentException ignored) { }
            return keyCode + " / " + action;
        }

        protected void paint(Graphics g) {
            int width = getWidth();
            int height = getHeight();
            int cx = width / 2;

            g.setColor(248, 250, 252);
            g.fillRect(0, 0, width, height);

            g.setColor(24, 39, 55);
            g.setFont(titleFont);
            String title = "AshaAI";
            g.drawString(title, cx - titleFont.stringWidth(title) / 2,
                8, Graphics.TOP | Graphics.LEFT);

            int diameter = Math.min(width - 32,
                Math.min(width * 2 / 5, height / 3));
            if (diameter < 52) diameter = Math.max(40, width - 24);
            int cy = height / 2 - 12;

            if ("RECORDING".equals(state)) {
                g.setColor(196, 54, 54);
            } else if ("CONNECTING".equals(state) || "THINKING".equals(state)) {
                g.setColor(220, 143, 38);
            } else if ("SPEAKING".equals(state)) {
                g.setColor(45, 139, 99);
            } else if ("ERROR".equals(state)) {
                g.setColor(170, 45, 45);
            } else {
                g.setColor(44, 104, 160);
            }
            g.fillArc(cx - diameter / 2, cy - diameter / 2,
                diameter, diameter, 0, 360);

            g.setColor(255, 255, 255);
            g.setFont(buttonFont);
            String buttonLabel = "ASK";
            if ("RECORDING".equals(state)) buttonLabel = "TALK";
            else if ("CONNECTING".equals(state) ||
                     "THINKING".equals(state)) buttonLabel = "WAIT";
            else if ("SPEAKING".equals(state)) buttonLabel = "PLAY";
            int labelWidth = buttonFont.stringWidth(buttonLabel);
            g.drawString(buttonLabel, cx - labelWidth / 2,
                cy - buttonFont.getHeight() / 2,
                Graphics.TOP | Graphics.LEFT);

            g.setColor(35, 48, 62);
            g.setFont(font);
            String hint;
            if (keyDiagnostic) {
                hint = "Press center key, then space for comparison";
            } else {
                hint = "RECORDING".equals(state)
                    ? "Release center key to send"
                    : "Hold center key to talk";
            }
            hint = fitText(hint, width - 12);
            g.drawString(hint, cx - font.stringWidth(hint) / 2,
                cy + diameter / 2 + 9, Graphics.TOP | Graphics.LEFT);

            if (keyDiagnostic) {
                String down = fitText("DOWN: " + keyDownInfo, width - 12);
                String up = fitText("UP: " + keyUpInfo, width - 12);
                g.drawString(down, 5, height - font.getHeight() * 3 - 7,
                    Graphics.TOP | Graphics.LEFT);
                g.drawString(up, 5, height - font.getHeight() * 2 - 5,
                    Graphics.TOP | Graphics.LEFT);
            } else {
                String diagnostic = fitText(detail, width - 12);
                if (diagnostic.length() > 0) {
                    int detailY = height - font.getHeight() * 2 - 7;
                    g.drawString(diagnostic,
                        cx - font.stringWidth(diagnostic) / 2,
                        detailY, Graphics.TOP | Graphics.LEFT);
                }
            }

            g.setFont(font);
            String stateLabel = state;
            g.drawString(stateLabel,
                cx - font.stringWidth(stateLabel) / 2,
                height - font.getHeight() - 4,
                Graphics.TOP | Graphics.LEFT);
        }

        private String fitText(String value, int maxWidth) {
            if (value == null || value.length() == 0) return "";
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
