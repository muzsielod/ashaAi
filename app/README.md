# AshaAI 0.6.2 — conversational context

## Conversation continuity

AshaAI includes the last four question-and-answer exchanges in each new Gemini request. Short follow-ups such as "tell me more", "why?" or "what about that?" can refer to the current topic instead of being treated as unrelated questions.

For spoken turns, Gemini is asked to return a short Hungarian transcription of the question along with its answer. The transcription is used internally as conversation context; it is not shown to the child. The app speaks only the answer.

Conversation history is kept in RAM only. It is not written to RecordStore, files, or logs. It is cleared when AshaAI exits. Choose Options → Start new conversation to clear it manually. Only the most recent four exchanges are retained to keep memory and request size small.

## Online questions

- Hold SPACE while speaking Hungarian, then release to send the recording to Gemini.
- Or choose Options → Online: ask by text for an open-ended typed question.
- Gemini generates the answer; it is not selected from the offline FAQ.
- The response is spoken aloud. The generated answer text and voice transcription are not shown.

## Speech output

Hungarian MP3 speech is requested from Google's unofficial Translate text-to-speech endpoint and played directly from memory. It is not Gemini TTS. The endpoint may change, rate-limit, or stop working. If speech generation or playback fails, AshaAI reports the playback error instead of displaying the generated answer.

AshaAI does not enable Google's official billable Gemini TTS or Cloud TTS.

## Microphone permission

The MIDlet cannot change or bypass the phone's security decision. To stop the phone asking on every recording, open the Java app list, highlight AshaAI, and choose Options → App. access → Data access → Multimedia rec. Select "Ask first time only" if the firmware offers it. AshaAI includes Options → Microphone permission help.

## API key

The Gemini API key is saved in the MIDP RecordStore on this phone and restored automatically. It is not embedded in the JAR or sent to the speech endpoint. This local storage is not encrypted. Use Options → Forget saved Gemini key to delete it.

## Audio capture and privacy

- Hold SPACE to record; release to send.
- Recording is limited to 5 seconds and 180 KiB.
- Audio is held in memory and is not written as a local file.
- The center Select key is not intercepted. Native left Options and right Exit softkeys are preserved.

## Offline mode

Options → Offline: ask by text, greeting, joke, and riddle continue to use bundled Piper Anna phrase clips. Arbitrary Gemini answers require the network speech endpoint.

## Physical handset validation

CI verifies source compilation, CLDC class version, JAR structure, and bundled assets. Actual Nokia testing is still required for conversation continuity, microphone permission behavior, HTTPS connectivity, and MP3 playback.
