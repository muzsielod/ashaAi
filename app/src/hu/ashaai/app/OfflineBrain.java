package hu.ashaai.app;

import java.io.InputStream;
import javax.microedition.media.Manager;
import javax.microedition.media.Player;

/** Offline Hungarian companion with short, child-friendly spoken answers. */
public final class OfflineBrain {
    private final AppStatusListener listener;
    private volatile boolean busy;
    private volatile boolean stopRequested;
    private Player player;

    public OfflineBrain(AppStatusListener statusListener) { listener = statusListener; }
    public void answer(String question) { play(chooseAnswer(question)); }
    public void playGreeting() { play("greeting"); }
    public void playJoke() { play("joke"); }
    public void playRiddle() { play("riddle"); }

    private String chooseAnswer(String question) {
        String text = normalize(question);
        if (text.length() == 0) return "fallback";
        if (has(text,"szia") || has(text,"hello") || has(text,"ki vagy") || has(text,"mi vagy")) return "greeting";
        if (has(text,"koszon") || has(text,"koszi")) return "thanks";
        if (has(text,"viszlat") || has(text,"vege")) return "goodbye";
        if (has(text,"vicc") || has(text,"nevet")) return "joke";
        if (has(text,"talalos") || has(text,"rejtv")) return "riddle";

        if (has(text,"idegen") || has(text,"ismeretlen") || has(text,"elvesztem") || has(text,"elvesz")) return "stranger";
        if (has(text,"kozleked") || has(text,"zebra") || has(text,"lampanal")) return "traffic";
        if (has(text,"tuz") || has(text,"lang") || has(text,"gyufa")) return "fire";
        if (has(text,"kezet mos") || has(text,"kezmos")) return "handwash";
        if (has(text,"fogat mos") || has(text,"fogmos")) return "teethcare";
        if (has(text,"szomoru") || has(text,"szomor")) return "sad";
        if (has(text,"merge") || has(text,"ideges")) return "angry";
        if (has(text,"mennyi") || has(text,"szamolj") || has(text,"3+2") || has(text,"harom meg ketto")) return "math";

        if (has(text,"nap") || has(text,"csillag")) return "sun";
        if (has(text,"hold")) return "moon";
        if (has(text,"bolygo") || has(text,"fold")) return "earth";
        if (has(text,"urhajo") || has(text,"urben") || has(text,"urkutat")) return "space";
        if (has(text,"egbolt") || has(text,"eg szine") || has(text,"kek az eg")) return "sky";
        if (has(text,"szivarvany")) return "rainbow";
        if (has(text,"eso")) return "rain";
        if (has(text,"havaz") || has(text,"hopehely")) return "snow";
        if (has(text,"menydorg") || has(text,"villam") || has(text,"vihar")) return "storm";
        if (has(text,"szel")) return "wind";
        if (has(text,"felho") || has(text,"vizkorforg")) return "cloud";
        if (has(text,"vulkan")) return "volcano";
        if (has(text,"dinoszaur")) return "dinosaur";
        if (has(text,"noveny") || has(text,"virag") || has(text,"fa")) return "plant";
        if (has(text,"viz") || has(text,"szomjas")) return "water";

        if (has(text,"pok")) return "spider";
        if (has(text,"kutya")) return "dog";
        if (has(text,"macska") || has(text,"cica")) return "cat";
        if (has(text,"delfin")) return "dolphin";
        if (has(text,"elefant")) return "elephant";
        if (has(text,"oroszlan")) return "lion";
        if (has(text,"pingvin")) return "penguin";
        if (has(text,"capa")) return "shark";
        if (has(text,"mehecske") || has(text,"meh")) return "bee";
        if (has(text,"pillango")) return "butterfly";
        if (has(text,"hangya")) return "ant";
        if (has(text,"lovak") || has(text,"lo")) return "horse";
        if (has(text,"tehen")) return "cow";
        if (has(text,"madar") || has(text,"repul")) return "bird";
        if (has(text,"hal")) return "fish";

        if (has(text,"sziv")) return "heart";
        if (has(text,"agy")) return "brain";
        if (has(text,"csont")) return "bones";
        if (has(text,"alvas") || has(text,"alszom")) return "sleep";
        if (has(text,"emberi test") || has(text,"testunk")) return "body";
        if (has(text,"zoldseg") || has(text,"gyumolcs")) return "food";
        if (has(text,"kenyer")) return "bread";
        if (has(text,"tej")) return "milk";
        if (has(text,"iskola") || has(text,"tanulas")) return "school";
        return "fallback";
    }

    private boolean has(String text, String stem) { return text.indexOf(stem) >= 0; }

    private String normalize(String value) {
        if (value == null) return "";
        String lower = value.toLowerCase();
        StringBuffer result = new StringBuffer(lower.length());
        for (int i = 0; i < lower.length(); i++) {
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
                    stream = getClass().getResourceAsStream("/audio/hu/" + clip + ".mp3");
                    if (stream == null) throw new Exception("Missing offline voice clip: " + clip);
                    active = Manager.createPlayer(stream, "audio/mpeg");
                    if (active == null) throw new Exception("This phone cannot play the bundled MP3 voice");
                    synchronized (OfflineBrain.this) { player = active; }
                    active.realize();
                    active.start();
                    status("SPEAKING", "Speaking offline answer");
                    int waited = 0;
                    while (!stopRequested && active.getState() == Player.STARTED && waited < 30000) {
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
                        if (message == null || message.length() == 0) message = error.getClass().getName();
                        status("ERROR", message);
                    }
                } finally {
                    synchronized (OfflineBrain.this) {
                        if (player == active) player = null;
                        busy = false;
                    }
                    if (active != null) try { active.close(); } catch (Throwable ignored) { }
                    if (stream != null) try { stream.close(); } catch (Throwable ignored) { }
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