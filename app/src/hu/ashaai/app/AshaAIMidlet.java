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
 * Fully offline Hungarian question-and-answer companion for Nokia Asha 210.
 * Questions are entered with the phone keyboard; answers are spoken from
 * bundled Hungarian audio clips. No network or microphone permission is used.
 */
public final class AshaAIMidlet extends MIDlet
        implements CommandListener, AppStatusListener {
    private AppCanvas canvas;
    private OfflineBrain brain;
    private TextBox questionBox;
    private List optionsList;
    private Alert infoAlert;

    // Keep the Nokia's native softkey placement unchanged.
    private final Command optionsCommand =
        new Command("Options", Command.SCREEN, 1);
    private final Command exitCommand =
        new Command("Exit", Command.EXIT, 9);
    private final Command backCommand =
        new Command("Back", Command.BACK, 2);
    private final Command askCommand =
        new Command("Ask", Command.OK, 1);
    private final Command cancelCommand =
        new Command("Cancel", Command.CANCEL, 2);
    private final Command dismissCommand =
        new Command("OK", Command.OK, 1);

    protected void startApp() {
        if (canvas == null) {
            canvas = new AppCanvas();
            canvas.addCommand(optionsCommand);
            canvas.addCommand(exitCommand);
            canvas.setCommandListener(this);
            brain = new OfflineBrain(this);
        }
        Display.getDisplay(this).setCurrent(canvas);
        canvas.repaint();
    }

    protected void pauseApp() {
        if (brain != null) brain.pause();
    }

    protected void destroyApp(boolean unconditional) {
        if (brain != null) brain.shutdown();
    }

    public void commandAction(Command command, Displayable displayable) {
        if (displayable == questionBox) {
            if (command == askCommand) {
                String question = questionBox.getString();
                questionBox.setString("");
                questionBox = null;
                Display.getDisplay(this).setCurrent(canvas);
                if (brain != null) brain.answer(question);
            } else if (command == cancelCommand || command == backCommand) {
                questionBox = null;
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
                    openQuestionBox();
                } else if (selected == 1) {
                    brain.playGreeting();
                } else if (selected == 2) {
                    brain.playJoke();
                } else if (selected == 3) {
                    brain.playRiddle();
                } else if (selected == 4) {
                    showInfoAlert();
                }
            } else if (command == backCommand) {
                optionsList = null;
                Display.getDisplay(this).setCurrent(canvas);
            }
            return;
        }

        if (displayable == infoAlert) {
            if (command == dismissCommand) {
                infoAlert = null;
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
        if (brain != null) brain.shutdown();
        notifyDestroyed();
    }

    private void openOptions() {
        optionsList = new List("AshaAI Mini", List.IMPLICIT);
        optionsList.append("Ask a question", null);
        optionsList.append("Test voice", null);
        optionsList.append("Tell me a joke", null);
        optionsList.append("Ask a riddle", null);
        optionsList.append("About AshaAI Mini", null);
        optionsList.addCommand(backCommand);
        optionsList.setCommandListener(this);
        Display.getDisplay(this).setCurrent(optionsList);
    }

    private void openQuestionBox() {
        questionBox = new TextBox("Ask in Hungarian", "", 120, TextField.ANY);
        questionBox.addCommand(askCommand);
        questionBox.addCommand(cancelCommand);
        questionBox.setCommandListener(this);
        Display.getDisplay(this).setCurrent(questionBox);
    }

    private void showInfoAlert() {
        infoAlert = new Alert(
            "AshaAI Mini",
            "AshaAI Mini works offline. Type a short Hungarian question " +
            "and it will choose a local answer and speak it. This first " +
            "version understands a small set of topics; it does not yet " +
            "recognize spoken questions.",
            null,
            AlertType.INFO);
        infoAlert.addCommand(dismissCommand);
        infoAlert.setCommandListener(this);
        infoAlert.setTimeout(Alert.FOREVER);
        Display.getDisplay(this).setCurrent(infoAlert, canvas);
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
        infoAlert = new Alert("AshaAI", message, null, AlertType.ERROR);
        infoAlert.addCommand(dismissCommand);
        infoAlert.setCommandListener(this);
        infoAlert.setTimeout(Alert.FOREVER);
        Display.getDisplay(this).setCurrent(infoAlert, canvas);
    }

    private final class AppCanvas extends Canvas {
        private String state = "READY";
        private String detail = "Works without internet";
        private final Font font = Font.getDefaultFont();
        private final Font titleFont =
            Font.getFont(Font.FACE_SYSTEM, Font.STYLE_BOLD, Font.SIZE_LARGE);
        private final Font buttonFont =
            Font.getFont(Font.FACE_SYSTEM, Font.STYLE_BOLD, Font.SIZE_LARGE);
        private boolean askKeyDown;

        void setState(String nextState, String nextDetail) {
            state = nextState == null ? "READY" : nextState;
            detail = nextDetail == null ? "" : nextDetail;
            repaint();
        }

        protected void keyPressed(int keyCode) {
            if (isAskKey(keyCode) && !askKeyDown) {
                askKeyDown = true;
                Display.getDisplay(AshaAIMidlet.this).callSerially(
                    new Runnable() {
                        public void run() {
                            if (Display.getDisplay(AshaAIMidlet.this).getCurrent()
                                    == canvas) {
                                openQuestionBox();
                            }
                        }
                    });
            }
        }

        protected void keyReleased(int keyCode) {
            if (isAskKey(keyCode)) askKeyDown = false;
        }

        private boolean isAskKey(int keyCode) {
            if (keyCode == ' ' || keyCode == -5 || keyCode == FIRE) return true;
            try {
                return getGameAction(keyCode) == FIRE;
            } catch (IllegalArgumentException ignored) {
                return false;
            }
        }

        protected void paint(Graphics g) {
            int width = getWidth();
            int height = getHeight();
            int cx = width / 2;

            g.setColor(248, 250, 252);
            g.fillRect(0, 0, width, height);

            g.setColor(24, 39, 55);
            g.setFont(titleFont);
            String title = "AshaAI Mini";
            g.drawString(title, cx - titleFont.stringWidth(title) / 2,
                8, Graphics.TOP | Graphics.LEFT);

            int diameter = Math.min(width - 32,
                Math.min(width * 2 / 5, height / 3));
            if (diameter < 52) diameter = Math.max(40, width - 24);
            int cy = height / 2 - 12;

            if ("SPEAKING".equals(state)) {
                g.setColor(45, 139, 99);
            } else if ("THINKING".equals(state) || "CONNECTING".equals(state)) {
                g.setColor(220, 143, 38);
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
            if ("SPEAKING".equals(state)) buttonLabel = "TALK";
            else if ("THINKING".equals(state) || "CONNECTING".equals(state)) {
                buttonLabel = "WAIT";
            }
            g.drawString(buttonLabel,
                cx - buttonFont.stringWidth(buttonLabel) / 2,
                cy - buttonFont.getHeight() / 2,
                Graphics.TOP | Graphics.LEFT);

            g.setColor(35, 48, 62);
            g.setFont(font);
            String hint = "Select or SPACE: ask";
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
            g.drawString("OFFLINE",
                cx - font.stringWidth("OFFLINE") / 2,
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