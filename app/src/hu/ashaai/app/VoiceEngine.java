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
 * Direct Gemini Q&A with on-device key persistence and online speech playback.
 * No Gemini key is embedded in the MIDlet or repository.
 */
public final class VoiceEngine {
    private static final String API_BASE =
        "https://generativelanguage.googleapis.com/v1beta/models/";
    private static final String TEXT_MODEL = "gemini-3.1-flash-lite";
    private static final String FALLBACK_TEXT_MODEL = "gemini-3.5-flash-lite";
    private static final int MAX_HTTP_BYTES = 700 * 1024;
    private static final int MAX_ERROR_BYTES = 8 * 1024;
    private static final int MAX_GEMINI_ATTEMPTS = 1;
    private static final int MAX_RECORDING_BYTES = 180 * 1024;
    private static final int MAX_RECORDING_MS = 5000;
    private static final int MAX_SPEECH_AUDIO_BYTES = 96 * 1024;
    private static final int MAX_SPEECH_CHUNK_CHARS = 85;
    private static final int MAX_CONVERSATION_TURNS = 4;
    private static final int MAX_HISTORY_QUESTION_CHARS = 180;
    private static final int MAX_HISTORY_ANSWER_CHARS = 420;

    private final AppStatusListener listener;
    private volatile String apiKey;
    private volatile boolean busy;
    private volatile boolean recordingNow;
    private volatile boolean recordingStartPending;
    private volatile boolean stopAfterRecordingStarts;
    private Player recorder;
    private RecordControl recordControl;
    private ByteArrayOutputStream recording;
    private int recordingSession;
    private final String[] conversationQuestions = new String[MAX_CONVERSATION_TURNS];
    private final String[] conversationAnswers = new String[MAX_CONVERSATION_TURNS];
    private int conversationCount;

    private static final class GeminiAnswer {
        final String question;
        final String answer;
        GeminiAnswer(String heardQuestion, String spokenAnswer) {
            question = heardQuestion;
            answer = spokenAnswer;
        }
    }

    public VoiceEngine(AppStatusListener statusListener) {
        listener = statusListener;
        String saved = ApiKeyStore.load();
        if (saved != null && saved.trim().length() > 0) {
            apiKey = saved.trim();
            status("READY", "Saved Gemini key restored from this phone");
        } else {
            status("READY", "Set your key in Settings");
        }
    }

    public boolean hasApiKey() {
        return apiKey != null && apiKey.length() > 0;
    }

    public void setApiKey(String value) {
        if (value == null) value = "";
        apiKey = value.trim();
        if (apiKey.length() == 0) {
            ApiKeyStore.clear();
            status("READY", "Saved Gemini API key removed");
            return;
        }
        try {
            ApiKeyStore.save(apiKey);
            status("READY", "Gemini API key saved on this phone");
        } catch (Throwable t) {
            status("ERROR", "Key works for this session but could not be saved: " +
                errorName(t));
        }
    }

    public void forgetApiKey() {
        apiKey = null;
        ApiKeyStore.clear();
        status("READY", "Saved Gemini API key forgotten");
    }

    public void testGeminiConnection() {
        if (busy || recordingNow) return;
        final String key = apiKey;
        if (key == null || key.length() == 0) {
            status("ERROR", "Set Gemini API key in Settings first");
            return;
        }
        busy = true;
        status("CONNECTING", "Checking Google Gemini API");
        new Thread(new Runnable() {
            public void run() {
                HttpConnection connection = null;
                try {
                    String url = API_BASE + TEXT_MODEL;
                    connection = (HttpConnection) Connector.open(
                        url, Connector.READ, true);
                    connection.setRequestMethod(HttpConnection.GET);
                    connection.setRequestProperty("x-goog-api-key", key);
                    connection.setRequestProperty("User-Agent",
                        "AshaAI-JavaME/0.6.0 Nokia-Asha-210");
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

    public String getCaptureDiagnostics() {
        StringBuffer result = new StringBuffer();
        try {
            String[] types = Manager.getSupportedContentTypes("capture");
            result.append("Capture content types: ");
            if (types == null || types.length == 0) {
                result.append("none reported by the handset");
            } else {
                for (int i = 0; i < types.length; i++) {
                    if (i > 0) result.append(", ");
                    result.append(types[i]);
                }
            }
        } catch (Throwable t) {
            result.append("query failed: ").append(errorName(t));
        }
        return result.toString();
    }

    public void askText(final String question) {
        if (busy || recordingNow) return;
        if (question == null || question.trim().length() == 0) {
            status("ERROR", "Please type a question first");
            return;
        }
        final String key = apiKey;
        if (key == null || key.length() == 0) {
            status("ERROR", "Set Gemini API key in Settings first");
            return;
        }
        final String promptQuestion = question.trim();
        busy = true;
        status("THINKING", "Sending typed question to Gemini");
        new Thread(new Runnable() {
            public void run() {
                try {
                    String answer;
                    try {
                        answer = requestTextAnswer(key, promptQuestion, TEXT_MODEL);
                    } catch (Exception primaryError) {
                        if (!isRetryableGeminiError(primaryError)) throw primaryError;
                        status("THINKING", "Primary model busy; trying alternate");
                        try {
                            answer = requestTextAnswer(key, promptQuestion, FALLBACK_TEXT_MODEL);
                        } catch (Exception fallbackError) {
                            throw new Exception("Both Gemini text models failed. Primary: " +
                                shorten(primaryError.getMessage(), 150) + " | Fallback: " +
                                shorten(fallbackError.getMessage(), 150));
                        }
                    }
                    addConversationTurn(promptQuestion, answer);
                    deliverAnswer(answer);
                } catch (Throwable t) {
                    status("ERROR", errorName(t));
                } finally {
                    busy = false;
                }
            }
        }).start();
    }

    public synchronized void startRecording() {
        if (busy || recordingNow || recordingStartPending) return;
        if (apiKey == null || apiKey.length() == 0) {
            status("ERROR", "Set Gemini API key in Settings first");
            return;
        }
        busy = true;
        recordingStartPending = true;
        stopAfterRecordingStarts = false;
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
                    final int session = ++recordingSession;
                    boolean stopImmediately;
                    synchronized (VoiceEngine.this) {
                        recordingNow = true;
                        recordingStartPending = false;
                        busy = false;
                        stopImmediately = stopAfterRecordingStarts;
                        stopAfterRecordingStarts = false;
                        status("RECORDING", "Press centre key again to send");
                    }
                    if (stopImmediately) {
                        stopAndAsk();
                        return;
                    }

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
                    synchronized (VoiceEngine.this) {
                        busy = false;
                        recordingNow = false;
                        recordingStartPending = false;
                        stopAfterRecordingStarts = false;
                    }
                    releaseRecorder();
                    status("ERROR", errorName(t));
                }
            }
        }).start();
    }

    public synchronized void stopAndAsk() {
        if (recordingStartPending) {
            stopAfterRecordingStarts = true;
            status("THINKING", "Will send when the microphone is ready");
            return;
        }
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
                        throw new Exception("Empty recording; press the centre key later next time");
                    }
                    if (audio.length > MAX_RECORDING_BYTES) {
                        throw new Exception("Recording exceeded size limit");
                    }
                    if (mime == null || mime.length() == 0) {
                        throw new Exception("Recorder did not report audio MIME type");
                    }

                    status("THINKING", "Sending " + mime + " audio (" +
                        audio.length + " bytes) to Gemini");
                    GeminiAnswer reply;
                    try {
                        reply = requestAnswer(key, audio, mime, TEXT_MODEL);
                    } catch (Exception primaryError) {
                        if (!isRetryableGeminiError(primaryError)) throw primaryError;

                        status("THINKING",
                            "Gemini 3.1 unavailable; trying alternate Flash-Lite");
                        try {
                            reply = requestAnswer(
                                key, audio, mime, FALLBACK_TEXT_MODEL);
                        } catch (Exception fallbackError) {
                            throw new Exception(
                                "Both Gemini answer models are unavailable. " +
                                "3.1 Flash-Lite: " + shorten(primaryError.getMessage(), 180) +
                                " | 3.5 Flash-Lite: " +
                                shorten(fallbackError.getMessage(), 180));
                        }
                    }
                    addConversationTurn(reply.question, reply.answer);
                    deliverAnswer(reply.answer);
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

    private void deliverAnswer(String answer) {
        try {
            speakAnswer(answer);
            status("READY", "Answer spoken. Press centre key to ask again.");
        } catch (Throwable speechError) {
            status("ERROR", "Could not speak the answer: " +
                shorten(errorName(speechError), 180));
        }
    }

    /**
     * Uses the unofficial Google Translate speech endpoint as a no-key,
     * no-billing experimental fallback. The response is MP3 and is played
     * directly from memory; no speech files are written to the phone.
     */
    private void speakAnswer(String text) throws Exception {
        String remaining = text == null ? "" : text.trim();
        if (remaining.length() == 0) return;

        while (remaining.length() > 0) {
            int take = remaining.length();
            if (take > MAX_SPEECH_CHUNK_CHARS) {
                take = remaining.lastIndexOf(' ', MAX_SPEECH_CHUNK_CHARS);
                if (take < 35) take = MAX_SPEECH_CHUNK_CHARS;
                int sentenceEnd = -1;
                for (int i = 0; i < take; i++) {
                    char ch = remaining.charAt(i);
                    if (ch == '.' || ch == '!' || ch == '?') sentenceEnd = i + 1;
                }
                if (sentenceEnd > 35) take = sentenceEnd;
            }

            String part = remaining.substring(0, take).trim();
            remaining = remaining.substring(take).trim();
            if (part.length() == 0) continue;

            status("SPEAKING", "Preparing Hungarian speech");
            byte[] audio = downloadSpeech(part);
            playSpeech(audio);
        }
    }

    private byte[] downloadSpeech(String text) throws Exception {
        HttpConnection connection = null;
        InputStream input = null;
        try {
            String url = "https://translate.google.com/translate_tts" +
                "?ie=UTF-8&client=tw-ob&tl=hu&q=" + urlEncode(text);
            connection = (HttpConnection) Connector.open(url, Connector.READ, true);
            connection.setRequestMethod(HttpConnection.GET);
            connection.setRequestProperty("User-Agent",
                "Mozilla/5.0 (Series40; AshaAI/0.6.4)");
            connection.setRequestProperty("Accept", "audio/mpeg, audio/*, */*");
            int code = connection.getResponseCode();
            if (code != HttpConnection.HTTP_OK) {
                throw new Exception("Speech service HTTP " + code);
            }
            input = connection.openInputStream();
            byte[] audio = readLimited(input, MAX_SPEECH_AUDIO_BYTES);
            if (!isMp3(audio)) {
                throw new Exception("Speech service did not return valid MP3 audio");
            }
            return audio;
        } finally {
            if (input != null) {
                try { input.close(); } catch (Throwable ignored) { }
            }
            if (connection != null) {
                try { connection.close(); } catch (Throwable ignored) { }
            }
        }
    }

    private void playSpeech(byte[] audio) throws Exception {
        ByteArrayInputStream stream = null;
        Player player = null;
        try {
            stream = new ByteArrayInputStream(audio);
            player = Manager.createPlayer(stream, "audio/mpeg");
            if (player == null) throw new Exception("This phone cannot play MP3 speech");
            player.realize();
            status("SPEAKING", "AshaAI is speaking");
            player.start();
            int waited = 0;
            while (player.getState() == Player.STARTED && waited < 30000) {
                Thread.sleep(150);
                waited += 150;
            }
            if (player.getState() == Player.STARTED) {
                throw new Exception("Speech playback timed out");
            }
        } finally {
            if (player != null) {
                try {
                    if (player.getState() == Player.STARTED) player.stop();
                } catch (Throwable ignored) { }
                try { player.close(); } catch (Throwable ignored) { }
            }
            if (stream != null) {
                try { stream.close(); } catch (Throwable ignored) { }
            }
        }
    }

    private boolean isMp3(byte[] data) {
        if (data == null || data.length < 4) return false;
        if (data[0] == 'I' && data[1] == 'D' && data[2] == '3') return true;
        int limit = Math.min(data.length - 1, 16);
        for (int i = 0; i < limit; i++) {
            if ((data[i] & 255) == 255 && ((data[i + 1] & 224) == 224)) return true;
        }
        return false;
    }

    private String urlEncode(String value) throws Exception {
        byte[] bytes = value.getBytes("UTF-8");
        final char[] hex = "0123456789ABCDEF".toCharArray();
        StringBuffer encoded = new StringBuffer(bytes.length * 3);
        for (int i = 0; i < bytes.length; i++) {
            int ch = bytes[i] & 255;
            if ((ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z') ||
                    (ch >= '0' && ch <= '9') || ch == '-' || ch == '_' ||
                    ch == '.' || ch == '~') {
                encoded.append((char) ch);
            } else if (ch == ' ') {
                encoded.append('+');
            } else {
                encoded.append('%').append(hex[(ch >> 4) & 15]).append(hex[ch & 15]);
            }
        }
        return encoded.toString();
    }

    private String requestTextAnswer(String key, String question, String model)
            throws Exception {
        String prompt = "You are AshaAI, a friendly Hungarian voice assistant for a child aged about 6-7. " +
            "This is an ongoing conversation. Use the earlier user and assistant turns " +
            "included in this request. Understand short follow-ups such as 'tell me more', " +
            "'why?', 'what about it?' and 'and then?' using the previous context. Do not " +
            "ask what the child means when the context makes it clear. Answer in Hungarian " +
            "with simple, age-appropriate words and clear short sentences. Usually give " +
            "4-6 short sentences, roughly 40-70 words: explain the answer, say why or how " +
            "when useful, and add one simple example or interesting detail. Answer the " +
            "question directly instead of giving only a one-line fact. Do not routinely " +
            "tell the child to ask a parent. Recommend a trusted adult when the topic " +
            "involves danger, health symptoms, personal information, adult-only decisions, " +
            "or an activity that needs adult help. Never give dangerous instructions. " +
            "If you are unsure, say so honestly. Keep each sentence easy to understand. " +
            "\n\nCurrent question: " + question;
        StringBuffer body = new StringBuffer();
        body.append("{\"contents\":[");
        boolean hasHistory = appendConversationHistory(body);
        if (hasHistory) body.append(",");
        body.append("{\"role\":\"user\",\"parts\":[");
        body.append("{\"text\":\"").append(jsonEscape(prompt)).append("\"}");
        body.append("]}],\"generationConfig\":{\"maxOutputTokens\":240,");
        body.append("\"temperature\":0.4}}");
        String response = postGemini(key, model, body.toString());
        int content = response.indexOf("\"content\"");
        int parts = content < 0 ? 0 : response.indexOf("\"parts\"", content);
        String answer = jsonStringValue(response, "text", parts < 0 ? 0 : parts);
        if (answer == null || answer.length() == 0) {
            throw new Exception("Gemini returned no answer text");
        }
        return answer.trim();
    }

    private GeminiAnswer requestAnswer(String key, byte[] audio, String mime,
            String model) throws Exception {
        String prompt = "You are AshaAI, a friendly Hungarian voice assistant for a child aged about 6-7. " +
            "This is an ongoing conversation. Use the earlier user and assistant turns " +
            "included in this request. Understand short follow-ups using that context. " +
            "Listen carefully to the attached Hungarian audio question. First identify " +
            "what the child said, then answer in Hungarian with simple, age-appropriate " +
            "words and clear short sentences. Usually give 4-6 short sentences, roughly " +
            "40-70 words: explain the answer, say why or how when useful, and add one " +
            "simple example or interesting detail. Answer the child's question directly. " +
            "Do not routinely tell the child to ask a parent. Recommend a trusted adult " +
            "when the topic involves danger, health symptoms, personal information, " +
            "adult-only decisions, or an activity that needs adult help. Never give " +
            "dangerous instructions. If you are unsure, say so honestly. Return exactly " +
            "two lines and nothing else: QUESTION: [a short accurate transcription of " +
            "the child's question in Hungarian] and ANSWER: [your Hungarian answer]. " +
            "Do not include the labels in the spoken answer.";
        StringBuffer body = new StringBuffer();
        body.append("{\"contents\":[");
        boolean hasHistory = appendConversationHistory(body);
        if (hasHistory) body.append(",");
        body.append("{\"role\":\"user\",\"parts\":[");
        body.append("{\"text\":\"").append(jsonEscape(prompt)).append("\"},");
        body.append("{\"inlineData\":{\"mimeType\":\"");
        body.append(jsonEscape(mime)).append("\",\"data\":\"");
        body.append(encodeBase64(audio)).append("\"}}]}],");
        body.append("\"generationConfig\":{\"maxOutputTokens\":260,");
        body.append("\"temperature\":0.4}}");

        String response = postGemini(key, model, body.toString());
        int content = response.indexOf("\"content\"");
        int parts = content < 0 ? 0 : response.indexOf("\"parts\"", content);
        String modelText = jsonStringValue(response, "text", parts < 0 ? 0 : parts);
        if (modelText == null || modelText.trim().length() == 0) {
            throw new Exception("Gemini returned no answer text");
        }

        String heardQuestion = null;
        String spokenAnswer = modelText.trim();
        int questionMarker = spokenAnswer.indexOf("QUESTION:");
        int answerMarker = spokenAnswer.indexOf("ANSWER:");
        if (answerMarker >= 0) {
            if (questionMarker >= 0 && questionMarker < answerMarker) {
                heardQuestion = spokenAnswer.substring(questionMarker + 9, answerMarker).trim();
            }
            spokenAnswer = spokenAnswer.substring(answerMarker + 7).trim();
        }
        if (heardQuestion == null || heardQuestion.length() == 0) {
            heardQuestion = "A previous spoken question (exact transcription unavailable)";
        }
        if (spokenAnswer.length() == 0) {
            throw new Exception("Gemini returned an empty spoken answer");
        }
        return new GeminiAnswer(heardQuestion, spokenAnswer);
    }

    private synchronized boolean appendConversationHistory(StringBuffer body) {
        for (int i = 0; i < conversationCount; i++) {
            if (i > 0) body.append(",");
            body.append("{\"role\":\"user\",\"parts\":[{\"text\":\"");
            body.append(jsonEscape(conversationQuestions[i])).append("\"}]}");
            body.append(",{\"role\":\"model\",\"parts\":[{\"text\":\"");
            body.append(jsonEscape(conversationAnswers[i])).append("\"}]}");
        }
        return conversationCount > 0;
    }

    private synchronized void addConversationTurn(String question, String answer) {
        if (question == null || question.trim().length() == 0) {
            question = "A spoken Hungarian question (transcription unavailable)";
        }
        if (answer == null || answer.trim().length() == 0) return;
        question = shorten(question.trim(), MAX_HISTORY_QUESTION_CHARS);
        answer = shorten(answer.trim(), MAX_HISTORY_ANSWER_CHARS);
        if (conversationCount < MAX_CONVERSATION_TURNS) {
            conversationQuestions[conversationCount] = question;
            conversationAnswers[conversationCount] = answer;
            conversationCount++;
        } else {
            for (int i = 1; i < MAX_CONVERSATION_TURNS; i++) {
                conversationQuestions[i - 1] = conversationQuestions[i];
                conversationAnswers[i - 1] = conversationAnswers[i];
            }
            conversationQuestions[MAX_CONVERSATION_TURNS - 1] = question;
            conversationAnswers[MAX_CONVERSATION_TURNS - 1] = answer;
        }
    }

    public synchronized void clearConversation() {
        for (int i = 0; i < MAX_CONVERSATION_TURNS; i++) {
            conversationQuestions[i] = null;
            conversationAnswers[i] = null;
        }
        conversationCount = 0;
        status("READY", "Conversation context cleared");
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
                "AshaAI-JavaME/0.6.4 Nokia-Asha-210");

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
                throw new Exception("Response exceeded size limit");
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
        recordingStartPending = false;
        stopAfterRecordingStarts = false;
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
