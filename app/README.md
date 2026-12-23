# AshaAI 0.6.4 — Nokia key handling and fuller answers

## Main controls

- **Centre navigation Select key:** press once to start recording; press it again to stop and send the question to Gemini.
- **Left softkey — Settings:** opens the AshaAI settings and tools list.
- **Right softkey — Exit:** closes AshaAI.
- **SPACE is not a voice trigger.** AshaAI no longer uses the generic MIDP FIRE mapping.
- The main screen uses a full-screen canvas, reads the Nokia Series 40 raw key codes for Select / left softkey / right softkey, and draws the Settings and Exit labels at the corresponding screen edges.
- Key-repeat events are ignored, so holding the centre key does not accidentally toggle recording twice.
- Recording still has a five-second safety limit; it automatically sends when that limit is reached.

The target handset is Nokia Series 40. The app uses the Nokia UI key-code values documented for Select (-5), left softkey (-6), and right softkey (-7), rather than the generic FIRE mapping that can overlap with SPACE on QWERTY phones. The exact event delivery still needs physical verification on the handset.

## Conversation continuity

AshaAI includes the last four question-and-answer exchanges in each new Gemini request. Short follow-ups such as "tell me more", "why?" or "what about that?" can refer to the current topic instead of being treated as unrelated questions.

For spoken turns, Gemini is asked to return a short Hungarian transcription of the question along with its answer. The transcription is used internally as conversation context; it is not shown to the child. The app speaks only the answer.

Conversation history is kept in RAM only. It is not written to RecordStore, files, or logs. It is cleared when AshaAI exits. Choose Settings → Start new conversation to clear it manually. Only the most recent four exchanges are retained to keep memory and request size small.

## Online questions

Settings → Online: ask by text remains available for typed questions. Gemini generates new answers; responses are spoken aloud and not displayed as text.

## Longer child-friendly answers

Gemini is prompted to give around four to six short Hungarian sentences (roughly 40–70 words), usually including a simple explanation and an example or interesting detail. It should answer ordinary curiosity questions directly rather than automatically telling the child to ask a parent. It still recommends a trusted adult for danger, health symptoms, personal information, adult-only decisions, or activities that need adult help. Spoken and typed questions use the same style.

## Speech output

Hungarian MP3 speech is requested from Google's unofficial Translate text-to-speech endpoint and played directly from memory. It is not Gemini TTS. The endpoint may change, rate-limit, or stop working. If speech generation or playback fails, AshaAI reports the playback error instead of displaying the generated answer.

AshaAI does not enable Google's official billable Gemini TTS or Cloud TTS.

## Microphone permission

The MIDlet cannot change or bypass the phone's security decision. To stop the phone asking on every recording, open the Java app list, highlight AshaAI, and choose Options → App. access → Data access → Multimedia rec. Select "Ask first time only" if the firmware offers it. AshaAI includes Settings → Microphone permission help.

## API key

The Gemini API key is saved in the MIDP RecordStore on this phone and restored automatically. It is not embedded in the JAR or sent to the speech endpoint. This local storage is not encrypted. Use Settings → Forget saved Gemini key to delete it.

## Audio capture and privacy

Recording is limited to five seconds and 180 KiB. Audio is held in memory and is not written as a local file.

## Offline mode

Settings → Offline: ask by text, greeting, joke, and riddle continue to use bundled Piper Anna phrase clips. Arbitrary Gemini answers require the network speech endpoint.

## Physical handset validation

CI verifies source compilation, CLDC class version, JAR structure, and bundled assets. Actual Nokia testing is still required for centre-key event delivery, microphone permission behavior, HTTPS connectivity, and MP3 playback.
