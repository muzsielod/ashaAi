package hu.ashaai.app;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import javax.microedition.io.Connector;
import javax.microedition.io.HttpConnection;
import javax.microedition.media.Manager;
import javax.microedition.media.Player;
import javax.microedition.media.control.RecordControl;

/**
 * Direct-to-Gemini proof-of-life path.
 * The API key is supplied at runtime and kept in memory only.
 * No Gemini key is embedded in the MIDlet or repository.
 */
public final class VoiceEngine {
    private static final String API_BASE =
        "https://generativelanguage.googleapis.com/v1beta/models/";
    private static final String TEXT_MODEL = "gemini-3.8-flash";
    private static final String FALLBACK_TEXT_MODEL = "gemini-3.5-flash-lite";
    private static final String TTS_MODEL = "gemini-3.8-flash-tts";
    private static final int MAX_HTTP_BYTES = 700 * 1024;
    private static final int MAX_ERROR_BYTES = 8 * 1024;
    private static final int MAX_GEMINI_ATTEMPTS = 3;
    private static final int MAX_RECORDING_BYTES = 180 * 1024;
    private static final int MAX_RECORDING_MS = 5000;

    private final AppStatusListener listener;
    private volatile String apiKey;
    private volatile boolean busy;
    private volatile boolean recordingNow;
    private Player recorder;
    private RecordControl recordControl;
    private ByteArrayOutputStream recording;
    private int recordingSession;

    public VoiceEngine(AppStatusListener statusListener) {
        listener = statusListener;
        status("READY", "Set your key in Options");
    }

    public void setApiKey(String value) {
        if (value == null) value = "";
        apiKey = value.trim();
        status(apiKey.length() > 0 ? "READY" : "ERROR",
            apiKey.length() > 0 ? "Key held in memory only" : "API key is empty");
    }

    public void testGeminiConnection() {
        if (busy || recordingNow) return;
        final String key = apiKey;
        if (key == null || key.length() == 0) {
            status("ERROR", "Set Gemini API key in Options first");
            return;
        }
        busy = true;
        status("CONNECTING", "Checking Google Gemini API");
        new Thread(new Runnable() {
            public void run() {
                HttpConnection connection = null;
                try {
                    String url = API_BASE + TTS_MODEL;
                    connection = (HttpConnection) Connector.open(
                        url, Connector.READ, true);
                    connection.setRequestMethod(HttpConnection.GET);
                    connection.setRequestProperty("x-goog-api-key", key);
                    connection.setRequestProperty("User-Agent",
                        "AshaAI-JavaME/0.1.9 Nokia-Asha-210");
                    int code = connection.getResponseCode();
                    if (code == HttpConnection.HTTP_OK) {
                        status("READY", "Gemini HTTPS and API key OK");
                    } else {
                        status("ERROR", formatHttpError(connection, code));
                    }
                } catch (Throwable t) {
                    status("ERROR", errorName(t));
                } finally {
                    if (connection != null) {
                        try { connection.close(); } catch (Throwable ignored) { }
                    }
                    busy = false;
                }
            }
        }).start();
    }

    public void sayHello() {
        if (busy || recordingNow) return;
        final String key = apiKey;
        if (key == null || key.length() == 0) {
            status("ERROR", "Set Gemini API key in Options first");
            return;
        }
        busy = true;
        status("CONNECTING", "Asking Gemini to speak");
        new Thread(new Runnable() {
            public void run() {
                try {
                    byte[] audio = requestSpeech(key,
                        "Szia! Én vagyok AshaAI. Örülök, hogy hallak!");
                    playAudio(audio, "audio/wav");
                    status("READY", "");
                } catch (Throwable t) {
                    status("ERROR", errorName(t));
                } finally {
                    busy = false;
                }
            }
        }).start();
    }

    public void startRecording() {
        if (busy || recordingNow) return;
        if (apiKey == null || apiKey.length() == 0) {
            status("ERROR", "Set Gemini API key in Options first");
            return;
        }
        busy = true;
        status("CONNECTING", "Opening microphone");
        new Thread(new Runnable() {
            public void run() {
                try {
                    releaseRecorder();
                    recorder = Manager.createPlayer("capture://audio");
                    if (recorder == null) {
                        throw new Exception("No audio capture player");
                    }
                    recorder.realize();
                    recordControl = (RecordControl) recorder.getControl(
                        "javax.microedition.media.control.RecordControl");
                    if (recordControl == null) {
                        throw new Exception("RecordControl unavailable");
                    }
                    recording = new ByteArrayOutputStream();
                    recordControl.setRecordStream(recording);
                    recordControl.startRecord();
                    recorder.start();
                    recordingNow = true;
                    busy = false;
                    final int session = ++recordingSession;
                    status("RECORDING", "Release center key to send");

                    new Thread(new Runnable() {
                        public void run() {
                            try { Thread.sleep(MAX_RECORDING_MS); }
                            catch (InterruptedException ignored) { }
                            if (recordingNow && recordingSession == session) {
                                stopAndAsk();
                            }
                        }
                    }).start();
                } catch (Throwable t) {
                    busy = false;
                    recordingNow = false;
                    releaseRecorder();
                    status("ERROR", errorName(t));
                }
            }
        }).start();
    }

    public synchronized void stopAndAsk() {
        if (!recordingNow || busy) return;
        final String key = apiKey;
        busy = true;
        recordingNow = false;
        status("THINKING", "Finishing your question");
        new Thread(new Runnable() {
            public void run() {
                try {
                    String mime = recordControl.getContentType();
                    recordControl.stopRecord();
                    recordControl.commit();
                    byte[] audio = recording.toByteArray();
                    releaseRecorder();
                    recording = null;

                    if (audio == null || audio.length == 0) {
                        throw new Exception("Empty recording; hold the key a little longer");
                    }
                    if (audio.length > MAX_RECORDING_BYTES) {
                        throw new Exception("Recording exceeded size limit");
                    }
                    if (mime == null || mime.length() == 0) {
                        throw new Exception("Recorder did not report audio MIME type");
                    }

                    status("THINKING", "Sending " + mime + " audio (" +
                        audio.length + " bytes) to Gemini");
                    String answer;
                    try {
                        answer = requestAnswer(key, audio, mime, TEXT_MODEL);
                    } catch (Exception primaryError) {
                        if (!isHttp503(primaryError)) throw primaryError;

                        status("THINKING",
                            "Gemini 3.8 is unavailable; trying Flash-Lite");
                        try {
                            answer = requestAnswer(
                                key, audio, mime, FALLBACK_TEXT_MODEL);
                        } catch (Exception fallbackError) {
                            throw new Exception(
                                "Both Gemini answer models are unavailable. " +
                                "3.8 Flash: " + shorten(primaryError.getMessage(), 180) +
                                " | 3.5 Flash-Lite: " +
                                shorten(fallbackError.getMessage(), 180));
                        }
                    }
                    status("THINKING", "Preparing spoken answer");
                    byte[] spoken = requestSpeech(key, answer);
                    playAudio(spoken, "audio/wav");
                    status("READY", "");
                } catch (Throwable t) {
                    status("ERROR", errorName(t));
                } finally {
                    releaseRecorder();
                    recording = null;
                    busy = false;
                }
            }
        }).start();
    }

    private byte[] requestSpeech(String key, String text) throws Exception {
        StringBuffer body = new StringBuffer();
        body.append("{\"contents\":[{\"role\":\"user\",\"parts\":[{");
        body.append("\"text\":\"").append(jsonEscape(text)).append("\",");
        body.append("\"speechMetadata\":{\"style\":");
        body.append("\"warm, friendly, gentle Hungarian speech, clear pronunciation, ");
        body.append("natural pace, like a kind and cheerful companion speaking to a child\"}");
        body.append("}]}],");
        body.append("\"generationConfig\":{");
        body.append("\"responseModalities\":[\"AUDIO\"],");
        body.append("\"speechConfig\":{\"voiceConfig\":{\"voice\":\"Leda\"}}");
        body.append("}}");

        String response = postGemini(key, TTS_MODEL, body.toString());
        int inline = response.indexOf("\"inlineData\"");
        if (inline < 0) throw new Exception("Gemini returned no audio");
        String encoded = jsonStringValue(response, "data", inline);
        if (encoded == null || encoded.length() == 0) {
            throw new Exception("Gemini returned empty audio data");
        }
        byte[] audio = decodeBase64(encoded);
        if (audio.length == 0 || audio.length > MAX_HTTP_BYTES) {
            throw new Exception("Gemini audio size invalid: " + audio.length);
        }
        return audio;
    }

    private String requestAnswer(String key, byte[] audio, String mime,
            String model) throws Exception {
        String prompt = "You are AshaAI, a friendly Hungarian voice assistant for a child. " +
            "Listen to the attached Hungarian audio question. Answer in Hungarian, " +
            "using simple words and at most two short sentences. Be warm, accurate " +
            "and age-appropriate. Do not give dangerous instructions; for risky " +
            "situations tell the child to ask a trusted adult. If unclear, ask them " +
            "to repeat the question.";

        StringBuffer body = new StringBuffer();
        body.append("{\"contents\":[{\"role\":\"user\",\"parts\":[");
        body.append("{\"text\":\"").append(jsonEscape(prompt)).append("\"},");
        body.append("{\"inlineData\":{\"mimeType\":\"");
        body.append(jsonEscape(mime)).append("\",\"data\":\"");
        body.append(encodeBase64(audio)).append("\"}}]}],");
        body.append("\"generationConfig\":{\"maxOutputTokens\":100,");
        body.append("\"temperature\":0.4}}");

        String response = postGemini(key, model, body.toString());
        int content = response.indexOf("\"content\"");
        int parts = content < 0 ? 0 : response.indexOf("\"parts\"", content);
        String answer = jsonStringValue(response, "text", parts < 0 ? 0 : parts);
        if (answer == null || answer.trim().length() == 0) {
            throw new Exception("Gemini returned no answer text");
        }
        return answer.trim();
    }

    private String postGemini(String key, String model, String json)
            throws Exception {
        Exception lastError = null;
        int delayMs = 1000;
        for (int attempt = 0; attempt < MAX_GEMINI_ATTEMPTS; attempt++) {
            try {
                return postGeminiOnce(key, model, json);
            } catch (Exception error) {
                lastError = error;
                if (!isRetryableGeminiError(error) ||
                        attempt == MAX_GEMINI_ATTEMPTS - 1) {
                    throw error;
                }
                status("THINKING", "Gemini busy; retry " +
                    (attempt + 2) + " of " + MAX_GEMINI_ATTEMPTS);
                try {
                    Thread.sleep(delayMs);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw error;
                }
                delayMs = delayMs * 2;
            }
        }
        throw lastError == null
            ? new Exception("Gemini request failed") : lastError;
    }

    private boolean isRetryableGeminiError(Exception error) {
        String message = error.getMessage();
        if (message == null) return false;
        return message.indexOf("Gemini HTTP 408") >= 0 ||
            message.indexOf("Gemini HTTP 429") >= 0 ||
            message.indexOf("Gemini HTTP 500") >= 0 ||
            message.indexOf("Gemini HTTP 502") >= 0 ||
            message.indexOf("Gemini HTTP 503") >= 0 ||
            message.indexOf("Gemini HTTP 504") >= 0;
    }

    private boolean isHttp503(Exception error) {
        String message = error.getMessage();
        return message != null && message.indexOf("Gemini HTTP 503") >= 0;
    }

    private String shorten(String value, int maximum) {
        if (value == null) return "no details";
        if (value.length() <= maximum) return value;
        return value.substring(0, maximum) + "...";
    }

    private String postGeminiOnce(String key, String model, String json)
            throws Exception {
        HttpConnection connection = null;
        OutputStream output = null;
        InputStream input = null;
        try {
            String url = API_BASE + model + ":generateContent";
            connection = (HttpConnection) Connector.open(
                url, Connector.READ_WRITE, true);
            connection.setRequestMethod(HttpConnection.POST);
            connection.setRequestProperty("x-goog-api-key", key);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("User-Agent",
                "AshaAI-JavaME/0.1.9 Nokia-Asha-210");

            byte[] request = json.getBytes("UTF-8");
            output = connection.openOutputStream();
            output.write(request);
            output.flush();
            output.close();
            output = null;

            int code = connection.getResponseCode();
            if (code != HttpConnection.HTTP_OK) {
                throw new Exception(formatHttpError(connection, code));
            }
            input = connection.openInputStream();
            byte[] bytes = readLimited(input, MAX_HTTP_BYTES);
            return new String(bytes, "UTF-8");
        } finally {
            if (input != null) {
                try { input.close(); } catch (Throwable ignored) { }
            }
            if (output != null) {
                try { output.close(); } catch (Throwable ignored) { }
            }
            if (connection != null) {
                try { connection.close(); } catch (Throwable ignored) { }
            }
        }
    }

    /**
     * Captures Google's JSON error message when the Series 40 HTTP stack
     * exposes an error response stream. The status and HTTP reason are kept
     * even when the handset refuses to provide the response body.
     */
    private String formatHttpError(HttpConnection connection, int code) {
        StringBuffer result = new StringBuffer("Gemini HTTP ");
        result.append(code);
        try {
            String reason = connection.getResponseMessage();
            if (reason != null && reason.length() > 0) {
                result.append(" (").append(reason).append(")");
            }
        } catch (Throwable ignored) { }

        String body = readErrorBody(connection);
        if (body.length() > 0) {
            String googleStatus = jsonStringValue(body, "status", 0);
            String googleMessage = jsonStringValue(body, "message", 0);
            if (googleStatus != null && googleStatus.length() > 0) {
                result.append("\nGoogle status: ").append(googleStatus);
            }
            if (googleMessage != null && googleMessage.length() > 0) {
                result.append("\nGoogle says: ").append(shorten(googleMessage, 360));
            } else {
                result.append("\nResponse: ").append(shorten(compact(body), 360));
            }
        } else {
            result.append("\nThe phone could not read Google's error response body.");
            try {
                String contentType = connection.getHeaderField("Content-Type");
                if (contentType != null && contentType.length() > 0) {
                    result.append("\nContent type: ").append(contentType);
                }
            } catch (Throwable ignored) { }
        }
        return result.toString();
    }

    private String readErrorBody(HttpConnection connection) {
        InputStream input = null;
        try {
            input = connection.openInputStream();
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[512];
            int total = 0;
            int count;
            while ((count = input.read(buffer)) != -1) {
                int allowed = count;
                if (total + count > MAX_ERROR_BYTES) {
                    allowed = MAX_ERROR_BYTES - total;
                }
                if (allowed > 0) bytes.write(buffer, 0, allowed);
                total += allowed;
                if (total >= MAX_ERROR_BYTES) break;
            }
            return new String(bytes.toByteArray(), "UTF-8");
        } catch (Throwable ignored) {
            return "";
        } finally {
            if (input != null) {
                try { input.close(); } catch (Throwable ignored) { }
            }
        }
    }

    private String compact(String value) {
        StringBuffer result = new StringBuffer();
        boolean space = false;
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch == '\r' || ch == '\n' || ch == '\t' || ch == ' ') {
                if (!space) result.append(' ');
                space = true;
            } else {
                result.append(ch);
                space = false;
            }
        }
        return result.toString().trim();
    }

    private String shorten(String value, int maximum) {
        if (value == null || value.length() <= maximum) return value;
        return value.substring(0, maximum) + "...";
    }

    private byte[] readLimited(InputStream input, int limit) throws Exception {
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        byte[] buffer = new byte[1024];
        int total = 0;
        int count;
        while ((count = input.read(buffer)) != -1) {
            total += count;
            if (total > limit) {
                throw new Exception("Gemini response exceeded size limit");
            }
            result.write(buffer, 0, count);
        }
        return result.toByteArray();
    }

    private String jsonStringValue(String json, String key, int from) {
        String marker = "\"" + key + "\"";
        int pos = json.indexOf(marker, Math.max(0, from));
        if (pos < 0) return null;
        pos = json.indexOf(':', pos + marker.length());
        if (pos < 0) return null;
        pos++;
        while (pos < json.length() && isJsonWhitespace(json.charAt(pos))) pos++;
        if (pos >= json.length() || json.charAt(pos) != '"') return null;
        pos++;

        StringBuffer value = new StringBuffer();
        boolean escaped = false;
        while (pos < json.length()) {
            char ch = json.charAt(pos++);
            if (escaped) {
                escaped = false;
                if (ch == '"' || ch == '\\' || ch == '/') value.append(ch);
                else if (ch == 'b') value.append('\b');
                else if (ch == 'f') value.append('\f');
                else if (ch == 'n') value.append('\n');
                else if (ch == 'r') value.append('\r');
                else if (ch == 't') value.append('\t');
                else if (ch == 'u' && pos + 4 <= json.length()) {
                    try {
                        int code = Integer.parseInt(json.substring(pos, pos + 4), 16);
                        value.append((char) code);
                        pos += 4;
                    } catch (Exception ignored) {
                        return null;
                    }
                } else {
                    value.append(ch);
                }
            } else if (ch == '\\') {
                escaped = true;
            } else if (ch == '"') {
                return value.toString();
            } else {
                value.append(ch);
            }
        }
        return null;
    }

    private boolean isJsonWhitespace(char value) {
        return value == ' ' || value == '\t' ||
            value == '\r' || value == '\n';
    }

    private String jsonEscape(String value) {
        StringBuffer result = new StringBuffer();
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch == '"' || ch == '\\') {
                result.append('\\').append(ch);
            } else if (ch == '\n') {
                result.append("\\n");
            } else if (ch == '\r') {
                result.append("\\r");
            } else if (ch == '\t') {
                result.append("\\t");
            } else if (ch < 32) {
                result.append(' ');
            } else {
                result.append(ch);
            }
        }
        return result.toString();
    }

    private String encodeBase64(byte[] data) {
        final char[] chars =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/".toCharArray();
        StringBuffer out = new StringBuffer(((data.length + 2) / 3) * 4);
        for (int i = 0; i < data.length; i += 3) {
            int a = data[i] & 255;
            int hasB = i + 1 < data.length ? 1 : 0;
            int hasC = i + 2 < data.length ? 1 : 0;
            int b = hasB == 1 ? data[i + 1] & 255 : 0;
            int c = hasC == 1 ? data[i + 2] & 255 : 0;
            out.append(chars[(a >> 2) & 63]);
            out.append(chars[((a << 4) | (b >> 4)) & 63]);
            out.append(hasB == 1 ? chars[((b << 2) | (c >> 6)) & 63] : '=');
            out.append(hasC == 1 ? chars[c & 63] : '=');
        }
        return out.toString();
    }

    private byte[] decodeBase64(String value) throws Exception {
        final String chars =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
        byte[] decoded = new byte[(value.length() * 3) / 4 + 3];
        int output = 0;
        int accumulator = 0;
        int bits = 0;
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch == '=') break;
            if (ch <= ' ' || ch == '\r' || ch == '\n') continue;
            int digit = chars.indexOf(ch);
            if (digit < 0) throw new Exception("Invalid Base64 audio data");
            accumulator = (accumulator << 6) | digit;
            bits += 6;
            if (bits >= 8) {
                bits -= 8;
                decoded[output++] = (byte) ((accumulator >> bits) & 255);
            }
        }
        byte[] result = new byte[output];
        System.arraycopy(decoded, 0, result, 0, output);
        return result;
    }

    private void playAudio(byte[] data, String mime) throws Exception {
        if (data == null || data.length == 0) {
            throw new Exception("Empty speech response");
        }
        Player player = null;
        String stage = "creating audio player";
        try {
            player = Manager.createPlayer(new ByteArrayInputStream(data), mime);
            if (player == null) throw new Exception("No playback player for " + mime);
            stage = "realizing audio player";
            player.realize();
            stage = "starting audio player";
            player.start();
            status("SPEAKING", "");
            int waited = 0;
            while (player.getState() == Player.STARTED && waited < 30000) {
                Thread.sleep(200);
                waited += 200;
            }
            if (player.getState() == Player.STARTED) {
                throw new Exception("Audio playback timed out");
            }
        } catch (Throwable t) {
            throw new Exception(stage + ": " + errorName(t));
        } finally {
            if (player != null) {
                try { player.close(); } catch (Throwable ignored) { }
            }
        }
    }

    public synchronized void pause() {
        if (recordingNow && !busy) stopAndAsk();
    }

    public synchronized void shutdown() {
        if (recordingNow && recordControl != null) {
            try { recordControl.stopRecord(); } catch (Throwable ignored) { }
            try { recordControl.commit(); } catch (Throwable ignored) { }
            recordingNow = false;
        }
        releaseRecorder();
        recording = null;
        apiKey = null;
    }

    private void releaseRecorder() {
        if (recorder != null) {
            try { recorder.stop(); } catch (Throwable ignored) { }
            try { recorder.close(); } catch (Throwable ignored) { }
        }
        recorder = null;
        recordControl = null;
    }

    private String errorName(Throwable t) {
        String name = t.getClass().getName();
        String message = t.getMessage();
        if (message != null && message.length() > 0) {
            name += ": " + message;
        }
        return name;
    }

    private void status(String state, String detail) {
        if (listener != null) listener.onAppStatus(state, detail);
    }
}
