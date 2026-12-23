# AshaAI 0.6.1 — voice-only answers and remembered microphone consent

## Online questions

- Hold SPACE while speaking Hungarian, then release to send the recording to Gemini.
- Or choose Options → Online: ask by text for an open-ended typed question.
- Gemini generates the answer; it is not selected from the offline FAQ.
- The response is spoken aloud. The generated answer text is not opened or displayed after playback.

## Speech output

Hungarian MP3 speech is requested from Google's unofficial Translate text-to-speech endpoint and played directly from memory. It is not Gemini TTS. The endpoint may change, rate-limit, or stop working. If speech generation or playback fails, AshaAI reports the playback error instead of displaying the generated answer.

AshaAI does not enable Google's official billable Gemini TTS or Cloud TTS.

## Remember the microphone permission

The MIDlet cannot change or bypass the phone's security decision. To stop the phone asking on every recording, change the app's own permission setting:

1. Open the phone's Java app list and highlight **AshaAI**.
2. Choose **Options → App. access → Data access → Multimedia rec.**
3. Select **Ask first time only** (or the equivalent wording on the installed firmware), then save.

The phone's permission policy determines which modes are available. MIDP distinguishes a blanket permission, which remains valid until the app is uninstalled or the permission is changed, from a one-shot permission that prompts on every protected call. If the phone does not offer "Ask first time only", the app cannot force it; the current firmware/security domain may only allow repeated prompts. See the [MIDP permission model](https://docs.oracle.com/javame/config/cldc/ref-impl/midp2.0/jsr118/javax/microedition/midlet/doc-files/Authorization.html) and the [Nokia Series 40 app-access guidance](https://estatico.euskaltel.com/2017-10/35189701_cast_0.pdf).

AshaAI includes Options → Microphone permission help with these steps.

## API key

The Gemini API key is saved in the MIDP RecordStore on this phone and restored automatically. It is not embedded in the JAR or sent to the speech endpoint. This local storage is not encrypted. Use Options → Forget saved Gemini key to delete it.

## Audio capture and privacy

- Hold SPACE to record; release to send.
- Recording is limited to 5 seconds and 180 KiB.
- Audio is kept in memory and is not written as a local file.
- The center Select key is not intercepted. Native left Options and right Exit softkeys are preserved.

## Offline mode

Options → Offline: ask by text, greeting, joke, and riddle continue to use bundled Piper Anna phrase clips. Arbitrary Gemini answers require the network speech endpoint.

## Physical handset validation

CI verifies source compilation, CLDC class version, JAR structure, and bundled assets. Actual Nokia testing is still required for microphone permission behavior, HTTPS connectivity, and MP3 playback.
