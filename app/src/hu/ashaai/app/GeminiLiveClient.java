package hu.ashaai.app;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Random;
import javax.microedition.io.Connector;
import javax.microedition.io.SecureConnection;
import javax.microedition.media.Manager;
import javax.microedition.media.Player;
import javax.microedition.media.control.RecordControl;

/**
 * First-stage Gemini Live proof of concept for Series 40.
 * Uses a direct TLS WebSocket; no audio file or gateway is involved.
 */
public final class GeminiLiveClient {
    private static final String HOST = "generativelanguage.googleapis.com";
    private static final String PATH =
        "/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent";
    private static final String MODEL = "models/gemini-live-1";
    private static final int MAX_FRAME_BYTES = 1024 * 1024;
    private static final int MAX_AUDIO_BYTES = 1024 * 1024;

    private SecureConnection connection;
    private InputStream input;
    private OutputStream output;
    private final Random random = new Random(System.currentTimeMillis());
    private volatile boolean finished;
    private volatile boolean timedOut;

    private GeminiLiveClient() {
    }

    public static void speakGreeting(String apiKey, AppStatusListener listener)
            throws Exception {
        GeminiLiveClient client = new GeminiLiveClient();
        byte[] wav = client.requestGreeting(apiKey, listener);
        if (listener != null) {
            listener.onAppStatus("SPEAKING", "Playing Gemini Live audio");
        }
        client.playWav(wav);
        if (listener != null) {
            listener.onAppStatus("READY", "Gemini Live WebSocket and audio OK");
        }
    }

    private byte[] requestGreeting(String apiKey, AppStatusListener listener)
            throws Exception {
        if (apiKey == null || apiKey.trim().length() == 0) {
            throw new Exception("Set Gemini API key in Options first");
        }

        try {
            if (listener != null) {
                listener.onAppStatus("CONNECTING", "Opening Gemini Live WSS");
            }
            connection = (SecureConnection) Connector.open(
                "ssl://" + HOST + ":443", Connector.READ_WRITE, true);
            input = connection.openInputStream();
            output = connection.openOutputStream();
            startWatchdog(connection);
            openWebSocket(apiKey);

            if (listener != null) {
                listener.onAppStatus("THINKING", "Starting Gemini Live session");
            }
            sendText("{\"setup\":{" +
                "\"model\":\"" + MODEL + "\"," +
                "\"systemInstruction\":{\"parts\":[{\"text\":\"Te AshaAI vagy, " +
                "egy kedves, barátságos magyar hangasszisztens. Mindig magyarul " +
                "válaszolj, egyszerű szavakkal, röviden és gyermekek számára " +
                "érthetően. Legfeljebb két rövid mondatot mondj. Veszélyes " +
                "helyzetben kérj meg egy felnőttet, hogy segítsen.\"}]}," +
                "\"generationConfig\":{\"responseModalities\":[\"AUDIO\"]," +
                "\"speechConfig\":{\"voiceConfig\":{\"prebuiltVoiceConfig\":{" +
                "\"voiceName\":\"Leda\"}}}}}}");

            boolean setupComplete = false;
            int setupMessages = 0;
            while (!setupComplete && setupMessages++ < 20) {
                String message = readMessage();
                if (message.indexOf("\"setupComplete\"") >= 0) {
                    setupComplete = true;
                } else if (message.indexOf("\"error\"") >= 0) {
                    throw new Exception("Gemini Live setup error: " +
                        shorten(message, 220));
                }
            }
            if (!setupComplete) {
                throw new Exception("Gemini Live did not confirm WebSocket setup");
            }

            if (listener != null) {
                listener.onAppStatus("THINKING", "Gemini Live is generating speech");
            }
            sendText("{\"realtimeInput\":{\"text\":\"Szia! Kérlek, " +
                "köszönj nekem egy rövid, kedves mondattal magyarul.\"}}");

            ByteArrayOutputStream pcm = new ByteArrayOutputStream();
            boolean turnComplete = false;
            int messages = 0;
            while (!turnComplete && messages++ < 160) {
                String message = readMessage();
                appendAudioParts(message, pcm);
                turnComplete = containsJsonTrue(message, "turnComplete");
                if (pcm.size() > MAX_AUDIO_BYTES) {
                    throw new Exception("Gemini Live audio exceeded the 1 MB test limit");
                }
            }

            if (!turnComplete) {
                throw new Exception("Gemini Live did not finish its audio response");
            }
            if (pcm.size() == 0) {
                throw new Exception("Gemini Live completed without audio data");
            }
            return makeWav(pcm.toByteArray());
        } catch (Exception error) {
            if (timedOut) {
                throw new Exception("Gemini Live timed out after 35 seconds");
            }
            throw error;
        } finally {
            finished = true;
            closeConnection();
        }
    }

    private void startWatchdog(final SecureConnection guarded) {
        new Thread(new Runnable() {
            public void run() {
                int seconds = 0;
                while (seconds < 35 && !finished) {
                    try {
                        Thread.sleep(1000);
                    } catch (InterruptedException ignored) {
                        return;
                    }
                    seconds++;
                }
                if (!finished) {
                    timedOut = true;
                    try {
                        guarded.close();
                    } catch (Throwable ignored) {
                    }
                }
            }
        }).start();
    }

    private void openWebSocket(String apiKey) throws Exception {
        byte[] nonce = new byte[16];
        fillRandom(nonce);
        String websocketKey = encodeBase64(nonce);

        StringBuffer request = new StringBuffer();
        request.append("GET ").append(PATH).append(" HTTP/1.1\r\n");
        request.append("Host: ").append(HOST).append("\r\n");
        request.append("Upgrade: websocket\r\n");
        request.append("Connection: Upgrade\r\n");
        request.append("Sec-WebSocket-Key: ").append(websocketKey).append("\r\n");
        request.append("Sec-WebSocket-Version: 13\r\n");
        request.append("x-goog-api-key: ").append(apiKey.trim()).append("\r\n");
        request.append("User-Agent: AshaAI-JavaME/0.2.0 Nokia-Asha-210\r\n");
        request.append("\r\n");

        output.write(request.toString().getBytes("UTF-8"));
        output.flush();

        ByteArrayOutputStream headers = new ByteArrayOutputStream();
        int matched = 0;
        while (headers.size() < 8192) {
            int value = input.read();
            if (value < 0) throw new Exception("Gemini Live closed during WebSocket handshake");
            headers.write(value);
            if ((matched == 0 && value == '\r') ||
                (matched == 1 && value == '\n') ||
                (matched == 2 && value == '\r') ||
                (matched == 3 && value == '\n')) {
                matched++;
                if (matched == 4) break;
            } else {
                matched = value == '\r' ? 1 : 0;
            }
        }

        String response = new String(headers.toByteArray(), "UTF-8");
        if (response.indexOf(" 101 ") < 0) {
            int lineEnd = response.indexOf("\r\n");
            String firstLine = lineEnd < 0 ? response : response.substring(0, lineEnd);
            throw new Exception("Gemini Live WebSocket rejected: " + firstLine);
        }
        String lower = response.toLowerCase();
        if (lower.indexOf("upgrade: websocket") < 0) {
            throw new Exception("Gemini Live did not return a WebSocket upgrade");
        }
    }

    private void sendText(String message) throws Exception {
        sendMaskedFrame(1, message.getBytes("UTF-8"));
    }

    private void sendMaskedFrame(int opcode, byte[] payload) throws Exception {
        int length = payload.length;
        byte[] mask = new byte[4];
        fillRandom(mask);

        output.write(0x80 | (opcode & 15));
        if (length < 126) {
            output.write(0x80 | length);
        } else if (length <= 65535) {
            output.write(0x80 | 126);
            output.write((length >> 8) & 255);
            output.write(length & 255);
        } else {
            throw new Exception("WebSocket request is too large");
        }

        output.write(mask);
        for (int i = 0; i < length; i++) {
            output.write(payload[i] ^ mask[i & 3]);
        }
        output.flush();
    }

    private String readMessage() throws Exception {
        ByteArrayOutputStream message = new ByteArrayOutputStream();
        int messageOpcode = -1;
        boolean complete = false;

        while (!complete) {
            WebSocketFrame frame = readFrame();
            if (frame.opcode == 9) {
                sendMaskedFrame(10, frame.payload);
                continue;
            }
            if (frame.opcode == 8) {
                throw new Exception("Gemini Live closed the WebSocket");
            }
            if (frame.opcode == 0) {
                if (messageOpcode < 0) {
                    throw new Exception("Unexpected WebSocket continuation frame");
                }
            } else if (messageOpcode < 0) {
                messageOpcode = frame.opcode;
            } else {
                throw new Exception("Unexpected WebSocket data frame");
            }

            message.write(frame.payload);
            if (message.size() > MAX_FRAME_BYTES) {
                throw new Exception("Gemini Live message exceeded the 1 MB limit");
            }
            complete = frame.finalFrame;
        }

        if (messageOpcode != 1) {
            throw new Exception("Gemini Live returned a non-text WebSocket message");
        }
        return new String(message.toByteArray(), "UTF-8");
    }

    private WebSocketFrame readFrame() throws Exception {
        int first = readByte();
        int second = readByte();
        boolean finalFrame = (first & 128) != 0;
        int opcode = first & 15;
        boolean masked = (second & 128) != 0;
        long length = second & 127;

        if (length == 126) {
            length = (readByte() << 8) | readByte();
        } else if (length == 127) {
            length = 0;
            int i;
            for (i = 0; i < 8; i++) {
                int next = readByte();
                if (i == 0 && (next & 128) != 0) {
                    throw new Exception("Invalid WebSocket frame length");
                }
                length = (length << 8) | next;
            }
        }
        if (length > MAX_FRAME_BYTES) {
            throw new Exception("Gemini Live frame is too large: " + length);
        }

        byte[] mask = null;
        if (masked) {
            mask = new byte[4];
            readFully(input, mask);
        }
        byte[] payload = new byte[(int) length];
        readFully(input, payload);
        if (masked) {
            int i;
            for (i = 0; i < payload.length; i++) {
                payload[i] = (byte) (payload[i] ^ mask[i & 3]);
            }
        }
        return new WebSocketFrame(finalFrame, opcode, payload);
    }

    private int readByte() throws Exception {
        int value = input.read();
        if (value < 0) throw new Exception("Gemini Live WebSocket ended unexpectedly");
        return value;
    }

    private void readFully(InputStream stream, byte[] data) throws Exception {
        int offset = 0;
        while (offset < data.length) {
            int count = stream.read(data, offset, data.length - offset);
            if (count < 0) throw new Exception("Incomplete Gemini Live WebSocket frame");
            if (count == 0) continue;
            offset += count;
        }
    }

    private void appendAudioParts(String json, ByteArrayOutputStream pcm)
            throws Exception {
        int position = 0;
        while (true) {
            int inline = json.indexOf("\"inlineData\"", position);
            if (inline < 0) return;
            int dataPosition = json.indexOf("\"data\"", inline);
            if (dataPosition < 0) return;
            String encoded = jsonStringValue(json, "data", dataPosition);
            if (encoded == null || encoded.length() == 0) return;
            byte[] decoded = decodeBase64(encoded);
            pcm.write(decoded);
            position = dataPosition + 6;
        }
    }

    private boolean containsJsonTrue(String json, String key) {
        int position = json.indexOf("\"" + key + "\"");
        if (position < 0) return false;
        position = json.indexOf(':', position);
        if (position < 0) return false;
        position++;
        while (position < json.length() &&
                (json.charAt(position) == ' ' || json.charAt(position) == '\t' ||
                 json.charAt(position) == '\r' || json.charAt(position) == '\n')) {
            position++;
        }
        return json.startsWith("true", position);
    }

    private String jsonStringValue(String json, String key, int from) {
        String marker = "\"" + key + "\"";
        int position = json.indexOf(marker, Math.max(0, from));
        if (position < 0) return null;
        position = json.indexOf(':', position + marker.length());
        if (position < 0) return null;
        position++;
        while (position < json.length() &&
                (json.charAt(position) == ' ' || json.charAt(position) == '\t' ||
                 json.charAt(position) == '\r' || json.charAt(position) == '\n')) {
            position++;
        }
        if (position >= json.length() || json.charAt(position) != '"') return null;
        position++;

        StringBuffer value = new StringBuffer();
        boolean escaped = false;
        while (position < json.length()) {
            char ch = json.charAt(position++);
            if (escaped) {
                escaped = false;
                if (ch == '"' || ch == '\\' || ch == '/') value.append(ch);
                else if (ch == 'n') value.append('\n');
                else if (ch == 'r') value.append('\r');
                else if (ch == 't') value.append('\t');
                else value.append(ch);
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

    private byte[] decodeBase64(String value) throws Exception {
        final String chars =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
        byte[] decoded = new byte[(value.length() * 3) / 4 + 3];
        int outputPosition = 0;
        int accumulator = 0;
        int bits = 0;
        int i;
        for (i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch == '=') break;
            if (ch <= ' ' || ch == '\r' || ch == '\n') continue;
            int digit = chars.indexOf(ch);
            if (digit < 0) throw new Exception("Invalid Base64 audio from Gemini Live");
            accumulator = (accumulator << 6) | digit;
            bits += 6;
            if (bits >= 8) {
                bits -= 8;
                decoded[outputPosition++] = (byte) ((accumulator >> bits) & 255);
            }
        }
        byte[] result = new byte[outputPosition];
        System.arraycopy(decoded, 0, result, 0, outputPosition);
        return result;
    }

    private String encodeBase64(byte[] data) {
        final char[] chars =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/".toCharArray();
        StringBuffer result = new StringBuffer(((data.length + 2) / 3) * 4);
        int i;
        for (i = 0; i < data.length; i += 3) {
            int a = data[i] & 255;
            int hasB = i + 1 < data.length ? 1 : 0;
            int hasC = i + 2 < data.length ? 1 : 0;
            int b = hasB == 1 ? data[i + 1] & 255 : 0;
            int c = hasC == 1 ? data[i + 2] & 255 : 0;
            result.append(chars[(a >> 2) & 63]);
            result.append(chars[((a << 4) | (b >> 4)) & 63]);
            result.append(hasB == 1 ? chars[((b << 2) | (c >> 6)) & 63] : '=');
            result.append(hasC == 1 ? chars[c & 63] : '=');
        }
        return result.toString();
    }

    private byte[] makeWav(byte[] pcm) throws Exception {
        ByteArrayOutputStream wav = new ByteArrayOutputStream(pcm.length + 44);
        writeAscii(wav, "RIFF");
        writeInt32LE(wav, pcm.length + 36);
        writeAscii(wav, "WAVE");
        writeAscii(wav, "fmt ");
        writeInt32LE(wav, 16);
        writeInt16LE(wav, 1);
        writeInt16LE(wav, 1);
        writeInt32LE(wav, 24000);
        writeInt32LE(wav, 48000);
        writeInt16LE(wav, 2);
        writeInt16LE(wav, 16);
        writeAscii(wav, "data");
        writeInt32LE(wav, pcm.length);
        wav.write(pcm);
        return wav.toByteArray();
    }

    private void playWav(byte[] wav) throws Exception {
        Player player = null;
        try {
            player = Manager.createPlayer(new ByteArrayInputStream(wav), "audio/wav");
            if (player == null) throw new Exception("No audio/wav playback player");
            player.realize();
            player.start();
            int waited = 0;
            while (player.getState() == Player.STARTED && waited < 30000) {
                Thread.sleep(200);
                waited += 200;
            }
            if (player.getState() == Player.STARTED) {
                throw new Exception("Gemini Live audio playback timed out");
            }
        } finally {
            if (player != null) {
                try { player.close(); } catch (Throwable ignored) { }
            }
        }
    }

    /**
     * Determines whether the handset writes captured bytes while recording,
     * or only when RecordControl.commit() is called. Audio bytes are discarded.
     */
    public static String inspectMicrophoneStream() throws Exception {
        Player recorder = null;
        RecordControl control = null;
        CountingOutputStream stream = new CountingOutputStream();
        String mime = "unknown";
        try {
            recorder = Manager.createPlayer("capture://audio");
            if (recorder == null) throw new Exception("No audio capture player");
            recorder.realize();
            control = (RecordControl) recorder.getControl(
                "javax.microedition.media.control.RecordControl");
            if (control == null) throw new Exception("RecordControl unavailable");
            mime = control.getContentType();
            control.setRecordStream(stream);
            control.startRecord();
            recorder.start();
            Thread.sleep(1200);
            int bytesWhileRecording = stream.count;
            Thread.sleep(800);
            control.stopRecord();
            recorder.stop();
            control.commit();

            return "Format: " + mime + "\n" +
                "Bytes during capture: " + bytesWhileRecording + "\n" +
                "Bytes after commit: " + stream.count + "\n" +
                "Live stream: " + (bytesWhileRecording > 0 ? "YES" : "NO");
        } finally {
            if (control != null) {
                try { control.stopRecord(); } catch (Throwable ignored) { }
            }
            if (recorder != null) {
                try { recorder.stop(); } catch (Throwable ignored) { }
                try { recorder.close(); } catch (Throwable ignored) { }
            }
        }
    }

    private void closeConnection() {
        try {
            if (input != null) input.close();
        } catch (Throwable ignored) {
        }
        try {
            if (output != null) output.close();
        } catch (Throwable ignored) {
        }
        try {
            if (connection != null) connection.close();
        } catch (Throwable ignored) {
        }
        input = null;
        output = null;
        connection = null;
    }

    private void fillRandom(byte[] bytes) {
        int i;
        for (i = 0; i < bytes.length; i++) {
            bytes[i] = (byte) random.nextInt(256);
        }
    }

    private String shorten(String value, int maximum) {
        if (value == null || value.length() <= maximum) return value;
        return value.substring(0, maximum) + "...";
    }

    private static void writeAscii(OutputStream output, String value)
            throws Exception {
        output.write(value.getBytes("US-ASCII"));
    }

    private static void writeInt16LE(OutputStream output, int value)
            throws Exception {
        output.write(value & 255);
        output.write((value >> 8) & 255);
    }

    private static void writeInt32LE(OutputStream output, int value)
            throws Exception {
        output.write(value & 255);
        output.write((value >> 8) & 255);
        output.write((value >> 16) & 255);
        output.write((value >> 24) & 255);
    }

    private static final class WebSocketFrame {
        final boolean finalFrame;
        final int opcode;
        final byte[] payload;

        WebSocketFrame(boolean isFinal, int frameOpcode, byte[] framePayload) {
            finalFrame = isFinal;
            opcode = frameOpcode;
            payload = framePayload;
        }
    }

    private static final class CountingOutputStream extends OutputStream {
        volatile int count;

        public void write(int value) {
            count++;
        }

        public void write(byte[] data) {
            if (data != null) count += data.length;
        }

        public void write(byte[] data, int offset, int length) {
            count += length;
        }
    }
}