package hu.ashaai.app;

import java.io.InputStream;
import javax.microedition.media.Manager;
import javax.microedition.media.Player;

/**
 * Tiny offline Hungarian intent matcher with bundled spoken responses.
 * This deliberately uses a small, transparent knowledge set rather than
 * pretending to be a large language model.
 */
public final class OfflineBrain {
    private final AppStatusListener listener;
    private volatile boolean busy;
    private volatile boolean stopRequested;
    private Player player;

    public OfflineBrain(AppStatusListener statusListener) {
        listener = statusListener;
    }

    public void answer(String question) {
        play(chooseAnswer(question));
    }

    public void playGreeting() {
        play("greeting");
    }

    public void playJoke() {
        play("joke");
    }

    public void playRiddle() {
        play("riddle");
    }

    private String chooseAnswer(String question) {
        String text = normalize(question);
        if (text.length() == 0) return "fallback";

        if (contains(text, "szia") || contains(text, "hello") ||
                contains(text, "ki vagy") || contains(text, "mi vagy")) {
            return "greeting";
        }
        if (contains(text, "nap") || contains(text, "csillag")) return "sun";
        if (contains(text, "hold")) return "moon";
        if (contains(text, "pok")) return "spider";
        if (contains(text, "kutya")) return "dog";
        if (contains(text, "delfin")) return "dolphin";
        if (contains(text, "kek") || contains(text, "egbolt") ||
                contains(text, "eg szine")) return "sky";
        if (contains(text, "fold") || contains(text, "bolygo")) return "earth";
        if (contains(text, "vicc") || contains(text, "nevet")) return "joke";
        if (contains(text, "talalos") || contains(text, "rejtv")) return "riddle";
        if (contains(text, "mennyi") || contains(text, "szamolj") ||
                contains(text, "3+2") || contains(text, "harom meg ketto")) {
            return "math";
        }
        if (contains(text, "koszon") || contains(text, "koszi")) return "thanks";
        if (contains(text, "viszlat") || contains(text, "vege")) return "goodbye";
        return "fallback";
    }

    private boolean contains(String text, String stem) {
        return text.indexOf(stem) >= 0;
    }

    private String normalize(String value) {
        if (value == null) return "";
        String lower = value.toLowerCase();
        StringBuffer result = new StringBuffer(lower.length());
        int i;
        for (i = 0; i < lower.length(); i++) {
            char ch = lower.charAt(i);
            if (ch == 'á') ch = 'a';
            else if (ch == 'é') ch = 'e';
            else if (ch == 'í') ch = 'i';
            else if (ch == 'ó' || ch == 'ö' || ch == 'ő') ch = 'o';
            else if (ch == 'ú' || ch == 'ü' || ch == 'ű') ch = 'u';
            result.append(ch);
        }
        return result.toString();
    }

    private synchronized void play(final String clip) {
        if (busy) return;
        busy = true;
        stopRequested = false;
        status("THINKING", "Preparing offline answer");
        new Thread(new Runnable() {
            public void run() {
                InputStream stream = null;
                Player active = null;
                try {
                    String resource = "/audio/hu/" + clip + ".mp3";
                    stream = getClass().getResourceAsStream(resource);
                    if (stream == null) {
                        throw new Exception("Missing offline voice clip: " + clip);
                    }

                    active = Manager.createPlayer(stream, "audio/mpeg");
                    if (active == null) {
                        throw new Exception("This phone cannot play the bundled MP3 voice");
                    }
                    synchronized (OfflineBrain.this) {
                        player = active;
                    }
                    active.realize();
                    active.start();
                    status("SPEAKING", "Speaking offline answer");
                    int waited = 0;
                    while (!stopRequested && active.getState() == Player.STARTED &&
                            waited < 20000) {
                        Thread.sleep(200);
                        waited += 200;
                    }
                    if (!stopRequested && active.getState() == Player.STARTED) {
                        throw new Exception("Offline speech playback timed out");
                    }
                    if (!stopRequested) status("READY", "Works without internet");
                } catch (Throwable error) {
                    if (!stopRequested) {
                        String message = error.getMessage();
                        if (message == null || message.length() == 0) {
                            message = error.getClass().getName();
                        }
                        status("ERROR", message);
                    }
                } finally {
                    synchronized (OfflineBrain.this) {
                        if (player == active) player = null;
                        busy = false;
                    }
                    if (active != null) {
                        try { active.close(); } catch (Throwable ignored) { }
                    }
                    if (stream != null) {
                        try { stream.close(); } catch (Throwable ignored) { }
                    }
                }
            }
        }).start();
    }

    public synchronized void pause() {
        stopRequested = true;
        if (player != null) {
            try { player.stop(); } catch (Throwable ignored) { }
            try { player.close(); } catch (Throwable ignored) { }
            player = null;
        }
    }

    public synchronized void shutdown() {
        stopRequested = true;
        if (player != null) {
            try { player.stop(); } catch (Throwable ignored) { }
            try { player.close(); } catch (Throwable ignored) { }
            player = null;
        }
    }

    private void status(String state, String detail) {
        if (listener != null) listener.onAppStatus(state, detail);
    }
}