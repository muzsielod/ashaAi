# AshaAI — direct Gemini proof-of-life build

This is a personal real-device test build for the Nokia Asha 210. It calls Gemini directly over HTTPS so the handset can be tested without the earlier Cloudflare gateway.

## Main screen and controls

- The main screen has a large central ASK button.
- The **left softkey** is the native MIDP **Options** command.
- The **center/select key** is intended as push-to-talk: hold to record; release to send.
- The **right softkey** is the native MIDP **Exit** command.
- The app includes **Test key codes** under Options. It displays the key-down and key-up values received by the MIDlet. Compare the center navigation key with the QWERTY spacebar; diagnostic mode does not start recording.
- The space character is explicitly excluded from the push-to-talk trigger so typing a space cannot accidentally start recording.
- The center/select handler currently recognizes Series 40 key code -5, MIDP FIRE, and numeric 5. The diagnostic screen is included to confirm which event the handset actually sends.
- Recording automatically stops after five seconds, even if the center key remains held.
- The Options menu contains Set Gemini API key, Test Gemini, Say hello, and Test key codes.
- Errors open a persistent alert. HTTP failures include Google's JSON error message when the handset's Java ME HTTP implementation makes the response body available.

## Gemini availability and retry

Gemini HTTP 408, 429, 500, 502, 503 and 504 responses are treated as transient. Each request is attempted up to three times, with 1-second and 2-second delays between attempts. Other errors, such as 400 or 401, are not retried. The retry behavior is bounded.

## What it does

- Set Gemini API key opens a masked password field. The key is held only in RAM for the current MIDlet session and is cleared on exit. It is not written to RMS, a file, or the JAR.
- Paste key clears the key field and switches it temporarily to normal text mode so the handset's own text editor can offer its Paste action, if supported by the phone firmware. The pasted key is visible in this mode. Hide key restores password masking.
- Test Gemini performs an authenticated GET to the TTS model resource. This tests the same Google HTTPS host and checks the key/model access.
- Say hello requests a short Hungarian greeting from gemini-3.8-flash-tts, downloads the WAV data, and plays it through JSR-135.
- Push-to-talk recording captures up to five seconds and sends the bytes to gemini-3.8-flash as inline audio, then speaks the short Hungarian response using the TTS model.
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
3. Press the left softkey (Options) and choose Set Gemini API key. Enter the key in the password field.
4. To paste instead, choose Paste key, then use the handset's own Paste command in the text editor. Choose Use key when finished. Hide key switches masking back on.
5. Choose Test Gemini from Options. A successful result should show Gemini HTTPS and API key OK.
6. For keypad diagnosis, open Options > Test key codes. Press and release the center navigation key, then the spacebar. Compare the DOWN and UP code values. Use Options again and select End key test to leave diagnostic mode.
7. For voice questions, return to normal mode, hold the working center/select key while speaking, then release it to submit your question.

Do not paste the key into chat, GitHub source, or any public issue.

## Models and audio

- Speech understanding: gemini-3.8-flash (input audio).
- Speech output: gemini-3.8-flash-tts (complete WAV by default, 16-bit PCM, 24 kHz, mono).
- The actual microphone codec still needs to be checked against the handset's recorded MIME type. If the codec is not one of Gemini's supported input formats, the question path may require on-device or gateway-side conversion.

## Build

Run `bash ./app/build.sh` with JDK 17, curl and unzip. Output is written to `app/dist/`.
