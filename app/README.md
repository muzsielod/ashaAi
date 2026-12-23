# AshaAI — Gemini Live WebSocket proof-of-concept

This is a personal real-device test build for the Nokia Asha 210. It calls Gemini directly over HTTPS so the handset can be tested without the earlier Cloudflare gateway.

## Main screen and controls

- The main screen has a large central ASK indicator.
- **Left softkey: Options.** It remains the native MIDP SCREEN command, shown by the phone on the left side.
- **Right softkey: Exit.** It remains the native MIDP EXIT command, shown by the phone on the right side.
- **Center Select key: push-to-talk.** Hold the center navigation/select button while speaking; release it to send. The app explicitly accepts Series 40 key code -5 and MIDP FIRE.
- **QWERTY spacebar: fallback push-to-talk.** The spacebar remains enabled because it was confirmed to work on the handset during earlier tests.
- The Facebook and camera shortcut buttons are not used.
- Recording automatically stops after five seconds, even if a trigger remains held.
- The Options menu contains Set Gemini API key, Test Gemini, Say hello, Test Gemini Live, and Check mic stream.
- Errors open a persistent alert. HTTP failures include Google's JSON error message when the handset's Java ME HTTP implementation makes the response body available.

## Gemini availability and retry

Gemini HTTP 408, 429, 500, 502, 503 and 504 responses are treated as transient. Each model is attempted up to three times, with 1-second and 2-second delays between attempts.

For question answering, AshaAI first uses `gemini-3.8-flash`. If that model still returns HTTP 503 after all three attempts, the app automatically falls back to `gemini-3.5-flash-lite`, which accepts audio input and returns text. The existing `gemini-3.8-flash-tts` model is still used to speak the answer. If both answering models return 503, the app displays the errors for both models.

This fallback is not a guarantee of availability: Google may also overload the fallback model. It avoids repeatedly sending the same question only to the 3.8 model when its serving capacity is unavailable.

## Gemini Live WebSocket proof-of-concept (v0.2.0)

- Test Gemini Live opens a direct TLS WebSocket to Google's Live API using the current recommended model, `gemini-live-1`.
- It sends a short Hungarian text prompt and receives the spoken reply as PCM audio over that same WebSocket. The response is wrapped as WAV only for the handset's JSR-135 playback player.
- This verifies WebSocket/TLS access, Live API authentication, model setup, server audio frames, and playback. It is a transport/audio-output test; the handset microphone is not yet being streamed to Gemini in this build.
- Check mic stream records a short sample only into a counting stream in RAM. It reports the capture MIME type and whether the handset writes bytes while recording or only after `commit()`. The test discards the captured bytes and saves no recording.
- The microphone path can be connected to Live only after the actual MIME type is known. Gemini Live audio input currently requires 16 kHz PCM, so an AMR or other compressed handset capture format would need conversion.

## What it does

- Set Gemini API key opens a masked password field. The key is held only in RAM for the current MIDlet session and is cleared on exit. It is not written to RMS, a file, or the JAR.
- Paste key clears the key field and switches it temporarily to normal text mode so the handset's own text editor can offer its Paste action, if supported by the phone firmware. The pasted key is visible in this mode. Hide key restores password masking.
- Test Gemini performs an authenticated GET to the TTS model resource. This tests the same Google HTTPS host and checks the key/model access.
- Say hello requests a short Hungarian greeting from gemini-3.8-flash-tts, downloads the WAV data, and plays it through JSR-135.
- Push-to-talk recording captures up to five seconds and sends the bytes to the answer model as inline audio, then speaks the short Hungarian response using the TTS model.
- No transcript is displayed and no audio is written to persistent storage.

## Error details

For non-200 Gemini responses, the app displays the HTTP status and reason. It also tries to read Google's JSON error response and show the error status and message. Some Series 40 HTTP implementations do not expose an error response stream; in that case the alert still displays the status and indicates that the body could not be read.

## Clipboard limitation

MIDP itself has no standard clipboard-read API. The Nokia UI clipboard extension exposes copying text to the system clipboard but does not expose a Java method for reading clipboard contents. Therefore Paste key enables normal text-edit mode and relies on the phone's own editor to perform the paste. It does not read the clipboard directly.

## Security limitation

This direct-to-Gemini route is for personal proof-of-life testing only. Although the key is not stored in the JAR or persistent phone storage, it must be present in device memory and is sent to Google in an HTTPS request header. Anyone with sufficient access to the running device could potentially recover it. Do not distribute this build to children or other users. For the final app, the API key must return to a server-side gateway whose HTTPS hostname has been tested on this handset.

## API setup

1. Create a Gemini API key in Google AI Studio.
2. Install and launch AshaAI.
3. Press the **left softkey (Options)** and choose Set Gemini API key. Enter the key in the password field.
4. To paste instead, choose Paste key, then use the handset's own Paste command in the text editor. Choose Use key when finished. Hide key switches masking back on.
5. Choose Test Gemini from Options. A successful result should show Gemini HTTPS and API key OK.
6. On the main screen, hold the center Select key while speaking, then release it. The physical QWERTY spacebar remains available as an alternative trigger.

Do not paste the key into chat, GitHub source, or any public issue.

## Models and audio

- Primary speech understanding: gemini-3.8-flash (audio input).
- Fallback speech understanding after repeated HTTP 503: gemini-3.5-flash-lite (audio input, text output).
- Speech output: gemini-3.8-flash-tts (complete WAV by default, 16-bit PCM, 24 kHz, mono).
- The actual microphone codec still needs to be checked against the handset's recorded MIME type. If the codec is not one of Gemini's supported input formats, the question path may require on-device or gateway-side conversion.

## Test sequence

1. Install the v0.2.0 JAR/JAD and enter the Gemini API key again. Keys are not persisted between MIDlet sessions or installs.
2. Open Options and run Test Gemini Live. A successful test should speak a short Hungarian greeting without using the REST generateContent or TTS requests.
3. Run Check mic stream and report the full diagnostic text. The important fields are the capture MIME type, bytes written during capture, and whether Live stream is YES or NO.
4. The original push-to-talk path remains available and unchanged.

## Build

Run `bash ./app/build.sh` with JDK 17, curl and unzip. Output is written to `app/dist/`.
