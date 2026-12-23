# AshaAI — direct Gemini proof-of-life build

This is a temporary real-device build intended to prove that the Nokia Asha 210 can call Gemini over HTTPS and play Gemini-generated speech.

## Why this build calls Google directly

The earlier app used one Cloudflare Workers hostname for both Test connection and Say hello. Both failed with Nokia Java ME `IOException: 60` before an HTTP response. The handset did receive HTTP 403 from `generativelanguage.googleapis.com` in the earlier unauthenticated HTTPS test, which proves that this Google API hostname completed TLS and returned HTTP.

This build bypasses the Cloudflare gateway for the initial Gemini test. It sends requests directly to `https://generativelanguage.googleapis.com/v1beta/`. The Cloudflare Worker remains in the repository as a future gateway candidate, but it is not used by this test MIDlet.

## What it does

- **Set Gemini API key:** opens a password field. The key is held only in memory for the current MIDlet session and is cleared on exit. It is not written to RMS, a file, or the JAR.
- **Test Gemini:** performs an authenticated GET to the TTS model resource. This tests the same Google HTTPS host and checks the key/model access.
- **Say hello:** requests a very short Hungarian greeting from `gemini-3.8-flash-tts`, downloads the returned WAV data, and plays it through JSR-135.
- **Record question / Stop and send:** captures up to five seconds and sends the bytes to `gemini-3.8-flash` as inline audio, then speaks the short Hungarian response using the TTS model.
- No transcript is displayed and no audio is written to persistent storage.

## Security limitation

This direct-to-Gemini route is for a personal proof-of-life test only. Although the key is not stored in the JAR or persistent phone storage, it must be present in device memory and is sent to Google in an HTTPS request header. Anyone with sufficient access to the running device could potentially recover it. Do not distribute this build to children or other users. For the final app, the API key must return to a server-side gateway whose HTTPS hostname has been tested on this handset.

## API setup

1. Create a Gemini API key in Google AI Studio: https://aistudio.google.com/app/apikey
2. Install and launch AshaAI.
3. Choose **Set Gemini API key** and enter the key in the password field.
4. Choose **Test Gemini**. A successful result should show `Gemini HTTPS and API key OK`.
5. Choose **Say hello**. The requested WAV is a short Hungarian phrase.

Do not paste the key into chat, GitHub source, or any public issue.

## Models and audio

- Speech understanding: `gemini-3.8-flash` (input audio).
- Speech output: `gemini-3.8-flash-tts` (complete WAV by default, 16-bit PCM, 24 kHz, mono).

The actual microphone codec still needs to be checked against the handset's recorded MIME type. If the codec is not one of Gemini's supported input formats, the question path will report an HTTP/API error and we will decide whether to transcode on-device or use a server-side audio conversion service.

## Build

Run `bash ./app/build.sh` with JDK 17, curl and unzip. Output is written to `app/dist/`.
