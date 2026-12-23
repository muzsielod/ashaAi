# AshaAI 0.6.0 — Gemini Q&A with experimental Hungarian speech

This build keeps Gemini as the question-answer model and adds two usability changes: the API key is remembered locally on the handset, and generated answers are automatically spoken aloud.

## Online questions

- Hold SPACE while speaking Hungarian, then release to send the recording to Gemini.
- Or choose Options → Online: ask by text for an open-ended typed question.
- Gemini generates the answer; it is not selected from the offline FAQ.
- The answer is shown on screen and then spoken through the phone speaker.

## Speech output

The app requests Hungarian MP3 speech from Google's unofficial Translate text-to-speech endpoint and plays the MP3 directly from memory. It does not write speech recordings or generated audio files to the phone.

This is an experimental, unofficial endpoint, not a supported Google TTS API. It may change, reject requests, or impose limits without notice. If speech generation or playback fails, the Gemini text answer is still displayed. This voice is not Gemini TTS and may sound different from the Gemini assistant voice.

Google's official Gemini TTS currently has no free usage allowance. Google Cloud Standard and WaveNet TTS have a published monthly free character allowance, but require Cloud Billing to be enabled and can charge after the allowance is exceeded. AshaAI does not call those paid/billable TTS APIs.

## API key storage

When a key is entered, AshaAI saves it in a MIDP RecordStore belonging to the app on this phone. It is restored automatically the next time the app starts. The key is not embedded in the JAR, written to the source repository, or sent to the speech endpoint.

**Important:** Series 40 MIDP RecordStore storage is local app storage, not an encrypted credential vault. Anyone with sufficient access to the handset/app data may be able to extract it. Use Options → Forget saved Gemini key to delete the saved key from the app. Exiting the MIDlet clears the in-memory copy but preserves the local saved copy.

## Microphone and compatibility

- Options → Check microphone formats queries the Nokia's Java ME capture MIME types.
- The audio route reports the actual captured MIME type before upload.
- Recording is limited to 5 seconds and 180 KiB. Audio stays in memory and is not saved as a local file.
- If the Nokia only captures AMR, direct Gemini audio compatibility is still unresolved; this build does not falsely relabel or automatically convert AMR.
- Google Cloud Speech-to-Text is not enabled because its free allowance requires linked Cloud Billing.

## Offline mode

Options → Offline: ask by text, greeting, joke, and riddle continue to use the bundled Piper Anna phrase clips. Those phrases work offline; arbitrary Gemini-generated answers require the online speech endpoint.

## Controls

- Hold SPACE to record; release to send.
- The center Select key is not intercepted.
- Native left Options and right Exit softkeys are preserved.
- Target: CLDC 1.1 / MIDP 2.0 with the handset's JSR-135 implementation.

## Physical handset validation still required

The CI build verifies compilation, CLDC class version, JAR structure, and bundled assets. It cannot verify the Nokia's TLS connection to the Translate endpoint, HTTP behavior, MP3 playback of downloaded audio, or RecordStore persistence. Those require testing on the actual Asha 210.
