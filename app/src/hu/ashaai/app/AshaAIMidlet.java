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
 * Hybrid AshaAI for Nokia Asha 210.
 * Press the centre navigation key to start recording; press it again to send.
 * The Gemini API key is saved in the MIDlet's local RecordStore on this phone.
 * Offline prepared answers remain available.
 */
public final class AshaAIMidlet extends MIDlet
        implements CommandListener, AppStatusListener {
    private AppCanvas canvas;
    private VoiceEngine engine;
    private OfflineBrain brain;
    private TextBox keyBox;
    private TextBox questionBox;
    private boolean onlineQuestion;
    private TextBox answerBox;
    private List optionsList;
    private Alert errorAlert;
    private Alert infoAlert;

    private final Command backCommand = new Command("Back", Command.BACK, 2);
    private final Command saveKeyCommand = new Command("Use key", Command.OK, 1);
    private final Command pasteKeyCommand = new Command("Paste key", Command.SCREEN, 2);
    private final Command hideKeyCommand = new Command("Hide key", Command.SCREEN, 2);
    private final Command cancelKeyCommand = new Command("Cancel", Command.CANCEL, 3);
    private final Command askCommand = new Command("Ask", Command.OK, 1);
    private final Command dismissCommand = new Command("OK", Command.OK, 1);

    protected void startApp() {
        if (canvas == null) {
            canvas = new AppCanvas();
            engine = new VoiceEngine(this);
            brain = new OfflineBrain(this);
        }
        Display.getDisplay(this).setCurrent(canvas);
        canvas.repaint();
    }

    protected void pauseApp() {
        if (engine != null) engine.pause();
        if (brain != null) brain.pause();
    }

    protected void destroyApp(boolean unconditional) {
        if (engine != null) engine.shutdown();
        if (brain != null) brain.shutdown();
    }

    public void commandAction(Command command, Displayable displayable) {
        if (displayable == keyBox) {
            if (command == saveKeyCommand) {
                String value = keyBox.getString();
                if (engine != null) engine.setApiKey(value);
                keyBox.setString("");
                keyBox = null;
                Display.getDisplay(this).setCurrent(canvas);
            } else if (command == pasteKeyCommand) {
                prepareNativePaste();
            } else if (command == hideKeyCommand) {
                setKeyPasteMode(false);
            } else if (command == cancelKeyCommand || command == backCommand) {
                keyBox.setString("");
                keyBox = null;
                Display.getDisplay(this).setCurrent(canvas);
            }
            return;
        }

        if (displayable == questionBox) {
            if (command == askCommand) {
                String question = questionBox.getString();
                questionBox.setString("");
                questionBox = null;
                Display.getDisplay(this).setCurrent(canvas);
                if (onlineQuestion) {
                    if (engine != null) engine.askText(question);
                } else {
                    if (brain != null) brain.answer(question);
                }
                onlineQuestion = false;
            } else if (command == cancelKeyCommand || command == backCommand) {
                questionBox = null;
                Display.getDisplay(this).setCurrent(canvas);
            }
            return;
        }

        if (displayable == answerBox) {
            if (command == dismissCommand || command == backCommand) {
                answerBox = null;
                Display.getDisplay(this).setCurrent(canvas);
            }
            return;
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
                    openOnlineQuestionBox();
                } else if (selected == 3) {
                    openOfflineQuestionBox();
                } else if (selected == 4) {
                    brain.playGreeting();
                } else if (selected == 5) {
                    brain.playJoke();
                } else if (selected == 6) {
                    brain.playRiddle();
                } else if (selected == 7) {
                    showCaptureDiagnostics();
                } else if (selected == 8) {
                    showInfoAlert();
                } else if (selected == 9) {
                    if (engine != null) engine.forgetApiKey();
                } else if (selected == 10) {
                    showMicrophonePermissionHelp();
                } else if (selected == 11) {
                    if (engine != null) engine.clearConversation();
                }
            } else if (command == backCommand) {
                optionsList = null;
                Display.getDisplay(this).setCurrent(canvas);
            }
            return;
        }

        if (displayable == errorAlert || displayable == infoAlert) {
            if (command == dismissCommand || command == backCommand) {
                errorAlert = null;
                infoAlert = null;
                Display.getDisplay(this).setCurrent(canvas);
            }
            return;
        }

    }

    private void exitApp() {
        if (engine != null) engine.shutdown();
        if (brain != null) brain.shutdown();
        notifyDestroyed();
    }

    private void openSettings() {
        optionsList = new List("Settings", List.IMPLICIT);
        optionsList.append("Set Gemini API key", null);
        optionsList.append("Test Gemini connection", null);
        optionsList.append("Online: ask by text", null);
        optionsList.append("Offline: ask by text", null);
        optionsList.append("Offline: greeting", null);
        optionsList.append("Offline: joke", null);
        optionsList.append("Offline: riddle", null);
        optionsList.append("Check microphone formats", null);
        optionsList.append("About this version", null);
        optionsList.append("Forget saved Gemini key", null);
        optionsList.append("Microphone permission help", null);
        optionsList.append("Start new conversation", null);
        optionsList.addCommand(backCommand);
        optionsList.setCommandListener(this);
        Display.getDisplay(this).setCurrent(optionsList);
    }

    private void openKeyEditor() {
        keyBox = new TextBox(
            engine != null && engine.hasApiKey()
                ? "Replace saved Gemini API key" : "Gemini API key",
            "", 256, TextField.PASSWORD);
        keyBox.addCommand(saveKeyCommand);
        keyBox.addCommand(pasteKeyCommand);
        keyBox.addCommand(cancelKeyCommand);
        keyBox.setCommandListener(this);
        Display.getDisplay(this).setCurrent(keyBox);
    }

    private void prepareNativePaste() {
        if (keyBox == null) return;
        keyBox.setString("");
        setKeyPasteMode(true);
        Alert alert = new Alert("Paste Gemini key",
            "Paste mode is enabled. Close this message, then use the phone's " +
            "own Paste option in the key field. The key will be visible. " +
            "Choose Use key when finished.", null, AlertType.INFO);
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

    private void openOnlineQuestionBox() {
        onlineQuestion = true;
        questionBox = new TextBox("Ask Gemini in Hungarian", "", 120, TextField.ANY);
        questionBox.addCommand(askCommand);
        questionBox.addCommand(cancelKeyCommand);
        questionBox.setCommandListener(this);
        Display.getDisplay(this).setCurrent(questionBox);
    }

    private void openOfflineQuestionBox() {
        onlineQuestion = false;
        questionBox = new TextBox("Offline Hungarian question", "", 120, TextField.ANY);
        questionBox.addCommand(askCommand);
        questionBox.addCommand(cancelKeyCommand);
        questionBox.setCommandListener(this);
        Display.getDisplay(this).setCurrent(questionBox);
    }

    private void showCaptureDiagnostics() {
        String detail = engine == null ? "Voice engine is unavailable" :
            engine.getCaptureDiagnostics();
        showAnswerBox(detail);
    }

    private void showAnswerBox(String answer) {
        String value = answer == null ? "" : answer;
        answerBox = new TextBox("Gemini answer", value, 1200, TextField.UNEDITABLE);
        answerBox.addCommand(dismissCommand);
        answerBox.setCommandListener(this);
        Display.getDisplay(this).setCurrent(answerBox);
    }

    private void showErrorAlert(String detail) {
        String message = detail == null || detail.length() == 0
            ? "An unknown error occurred." : detail;
        errorAlert = new Alert("AshaAI error", message, null, AlertType.ERROR);
        errorAlert.addCommand(dismissCommand);
        errorAlert.setCommandListener(this);
        errorAlert.setTimeout(Alert.FOREVER);
        Display.getDisplay(this).setCurrent(errorAlert, canvas);
    }

    private void showMicrophonePermissionHelp() {
        infoAlert = new Alert("Microphone permission",
            "In the phone's app list, highlight AshaAI and choose Options > " +
            "App. access > Data access > Multimedia rec. Set it to " +
            "Ask first time only, then save. This lets the phone remember " +
            "your choice instead of prompting for every recording. " +
            "The exact menu wording can vary by firmware. AshaAI cannot " +
            "override the phone's permission settings.",
            null, AlertType.INFO);
        infoAlert.addCommand(dismissCommand);
        infoAlert.setCommandListener(this);
        infoAlert.setTimeout(Alert.FOREVER);
        Display.getDisplay(this).setCurrent(infoAlert, canvas);
    }

    private void showInfoAlert() {
        infoAlert = new Alert("AshaAI Mini 0.6.4",
            "Centre SELECT key: press once to start speaking and again to send. " +
            "SPACE does not start recording. Left softkey opens Settings; " +
            "right softkey exits. Gemini answers are spoken aloud. AshaAI " +
            "remembers the last four exchanges while open. Context is cleared " +
            "when the app exits. Choose Start new conversation to clear it " +
            "sooner. The Gemini key is saved locally but is not encrypted.",
            null, AlertType.INFO);
        infoAlert.addCommand(dismissCommand);
        infoAlert.setCommandListener(this);
        infoAlert.setTimeout(Alert.FOREVER);
        Display.getDisplay(this).setCurrent(infoAlert, canvas);
    }

    public void onAppStatus(final String state, final String detail) {
        final Display display = Display.getDisplay(this);
        display.callSerially(new Runnable() {
            public void run() {
                if (canvas != null) {
                    if ("ANSWER".equals(state)) {
                        canvas.setState("READY", "Answer spoken. Press centre key to ask again.");
                    } else if ("INFO".equals(state)) {
                        canvas.setState("READY", "Diagnostic information");
                        showAnswerBox(detail);
                    } else {
                        canvas.setState(state, detail);
                    }
                }
                if ("ERROR".equals(state)) showErrorAlert(detail);
            }
        });
    }

    private final class AppCanvas extends Canvas {
        // Nokia Series 40 / Nokia UI API key codes:
        // -6 = left softkey, -7 = right softkey, -5 = select key.
        private static final int KEY_SOFTKEY1 = -6;
        private static final int KEY_SOFTKEY2 = -7;
        private static final int KEY_SOFTKEY3 = -5;

        AppCanvas() {
            // Use raw Nokia key events and draw our own left/right softkey labels.
            setFullScreenMode(true);
        }

        private String state = "READY";
        private String detail = "Set key in Settings; press centre key to speak";
        private final Font font = Font.getDefaultFont();
        private final Font titleFont =
            Font.getFont(Font.FACE_SYSTEM, Font.STYLE_BOLD, Font.SIZE_LARGE);
        private final Font buttonFont =
            Font.getFont(Font.FACE_SYSTEM, Font.STYLE_BOLD, Font.SIZE_LARGE);
        private boolean conversationKeyActive;

        void setState(String nextState, String nextDetail) {
            String normalizedState = nextState == null ? "READY" : nextState;
            if ("ERROR".equals(normalizedState) ||
                    ("READY".equals(normalizedState) && !"READY".equals(state))) {
                conversationKeyActive = false;
            }
            state = normalizedState;
            detail = nextDetail == null ? "" : nextDetail;
            repaint();
        }

        protected void keyPressed(int keyCode) {
            // Do not use getGameAction(FIRE): on this QWERTY handset that
            // action can be generated by SPACE. Use Nokia's raw key codes.
            if (keyCode == KEY_SOFTKEY1) {
                openSettings();
                return;
            }
            if (keyCode == KEY_SOFTKEY2) {
                exitApp();
                return;
            }
            if (keyCode != KEY_SOFTKEY3) return;

            if (conversationKeyActive) {
                conversationKeyActive = false;
                if (engine != null) engine.stopAndAsk();
            } else if ("READY".equals(state) || "ERROR".equals(state)) {
                conversationKeyActive = true;
                if (engine != null) engine.startRecording();
            }
        }

        protected void keyRepeated(int keyCode) {
            // Ignore key-repeat events: one press starts recording, the next
            // distinct press stops recording and submits the question.
        }

        protected void keyReleased(int keyCode) {
            // Recording is toggled by successive FIRE presses, not key hold time.
        }

        void resetConversationKeyState() {
            conversationKeyActive = false;
        }

        protected void paint(Graphics g) {
            int width = getWidth();
            int height = getHeight();
            int cx = width / 2;

            g.setColor(248, 250, 252);
            g.fillRect(0, 0, width, height);

            g.setColor(24, 39, 55);
            g.setFont(titleFont);
            String title = "AshaAI 0.6.4";
            g.drawString(title, cx - titleFont.stringWidth(title) / 2,
                8, Graphics.TOP | Graphics.LEFT);

            int diameter = Math.min(width - 32,
                Math.min(width * 2 / 5, height / 3));
            if (diameter < 52) diameter = Math.max(40, width - 24);
            int cy = height / 2 - 12;

            if ("RECORDING".equals(state)) g.setColor(196, 54, 54);
            else if ("CONNECTING".equals(state) || "THINKING".equals(state)) {
                g.setColor(220, 143, 38);
            } else if ("SPEAKING".equals(state)) g.setColor(45, 139, 99);
            else if ("ERROR".equals(state)) g.setColor(170, 45, 45);
            else g.setColor(44, 104, 160);
            g.fillArc(cx - diameter / 2, cy - diameter / 2,
                diameter, diameter, 0, 360);

            g.setColor(255, 255, 255);
            g.setFont(buttonFont);
            String buttonLabel = "ASK";
            if ("RECORDING".equals(state)) buttonLabel = "TALK";
            else if ("CONNECTING".equals(state) || "THINKING".equals(state)) {
                buttonLabel = "WAIT";
            } else if ("SPEAKING".equals(state)) buttonLabel = "PLAY";
            g.drawString(buttonLabel,
                cx - buttonFont.stringWidth(buttonLabel) / 2,
                cy - buttonFont.getHeight() / 2,
                Graphics.TOP | Graphics.LEFT);

            g.setColor(35, 48, 62);
            g.setFont(font);
            String hint = "Centre SELECT: start / send";
            hint = fitText(hint, width - 12);
            g.drawString(hint, cx - font.stringWidth(hint) / 2,
                cy + diameter / 2 + 9, Graphics.TOP | Graphics.LEFT);

            String diagnostic = fitText(detail, width - 12);
            if (diagnostic.length() > 0) {
                int detailY = height - font.getHeight() * 2 - 7;
                g.drawString(diagnostic,
                    cx - font.stringWidth(diagnostic) / 2,
                    detailY, Graphics.TOP | Graphics.LEFT);
            }

            g.setFont(font);
            String leftSoftkey = "Settings";
            String rightSoftkey = "Exit";
            int softkeyY = height - font.getHeight() - 2;
            g.drawString(leftSoftkey, 3, softkeyY,
                Graphics.TOP | Graphics.LEFT);
            g.drawString(rightSoftkey,
                width - font.stringWidth(rightSoftkey) - 3, softkeyY,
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
