package hu.ashaai.app;

import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.CommandListener;
import javax.microedition.lcdui.Display;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.Font;
import javax.microedition.lcdui.Graphics;
import javax.microedition.midlet.MIDlet;

public final class AshaAIMidlet extends MIDlet
        implements CommandListener, AppStatusListener {
    private AppCanvas canvas;
    private VoiceEngine engine;

    private final Command checkCommand =
        new Command("Test connection", Command.SCREEN, 1);
    private final Command helloCommand =
        new Command("Say hello", Command.SCREEN, 2);
    private final Command recordCommand =
        new Command("Record question", Command.SCREEN, 3);
    private final Command sendCommand =
        new Command("Stop and send", Command.SCREEN, 4);
    private final Command exitCommand =
        new Command("Exit", Command.EXIT, 9);

    protected void startApp() {
        if (canvas == null) {
            canvas = new AppCanvas();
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
        if (command == exitCommand) {
            if (engine != null) engine.shutdown();
            notifyDestroyed();
        } else if (command == checkCommand) {
            engine.checkGateway();
        } else if (command == helloCommand) {
            engine.sayHello();
        } else if (command == recordCommand) {
            engine.startRecording();
        } else if (command == sendCommand) {
            engine.stopAndAsk();
        }
    }

    public void onAppStatus(String state, String detail) {
        if (canvas != null) canvas.setState(state, detail);
    }

    private final class AppCanvas extends Canvas {
        private String state = "READY";
        private String detail = "";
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
