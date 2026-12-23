# AshaAI 0.5.1 — Gemini voice input + offline fallback

This build restores the direct Java ME → Gemini HTTPS path while retaining the offline Hungarian answer pack.

## Online voice question

1. Open Options → Set Gemini API key and paste the key from Google AI Studio.
2. Return to the main screen.
3. Hold the SPACE key while asking a short question in Hungarian.
4. Release SPACE to stop recording and send the audio to Gemini.
5. The generated Hungarian answer is displayed in a scrollable answer field.

If the phone's capture API exposes WAV/PCM, the diagnostics menu will show it so we can test a Gemini-compatible capture format. Use Options → Check microphone formats to inspect the handset's supported capture MIME types. The app also includes Options → Online: ask by text as an open-ended fallback if microphone audio cannot be submitted. This still generates new Gemini answers; it is not restricted to the offline FAQ.\n\nThe app records for at most 5 seconds and limits the recording buffer to 180 KiB. Audio is held in memory and sent directly to Google's Gemini API over HTTPS; the app does not save the recording as a local file. The API key is held in memory only and is cleared when the MIDlet exits.

The request uses gemini-3.1-flash-lite, with gemini-3.5-flash-lite as a fallback for retryable server or capacity errors. The model generates the answer; it is not selected from the prepared FAQ list. The free Gemini API tier is subject to Google's quotas, availability, supported regions, and data-use terms.

## Important speech-output limitation

This build receives Gemini's generated answer as text. It does not send that answer to Gemini TTS: Google's current Gemini TTS pricing lists no free usage allowance. We are not enabling a potentially billable TTS request by default. Offline prepared answers can still be spoken using the bundled Piper Anna clips.

## Offline mode

Use Options → Offline: ask by text, or choose the greeting, joke, or riddle. These answers work without a network connection and use the bundled Hungarian neural voice clips.

## Controls and compatibility

- Hold SPACE to record; release to send.
- The center Select key is not intercepted. Native left Options and right Exit softkeys are preserved.
- Java ME target: CLDC 1.1 / MIDP 2.0.
- JSR-135 classes are compile-time API stubs only; the handset supplies its own Mobile Media API implementation.
- No Gemini API key is embedded in the JAR or source repository.

## Known test requirements

The actual handset's RecordControl.getContentType() value is included in the on-screen status before upload. Gemini accepts only its documented audio MIME formats; if the Nokia records an unsupported format, the next step is to identify whether the handset can be asked to capture a supported encoding or whether a lightweight conversion is possible. The new build has not yet been verified on the physical phone.

## 0.5.1 fallback diagnostics

- Options → Check microphone formats queries the Nokia's Java ME capture MIME types.
- Options → Online: ask by text sends a typed Hungarian question to Gemini and receives a newly generated answer. This is a network fallback, not offline FAQ matching.
- The audio route reports the handset's captured MIME type before upload.
- Google Cloud Speech-to-Text is not enabled: its 60-minute monthly free allowance requires a linked Cloud Billing account, so it is not enabled without explicit approval.
