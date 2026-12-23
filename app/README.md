# AshaAI Mini — offline Hungarian voice answers (v0.3.0)

AshaAI Mini is a fully offline Java ME application for the Nokia Asha 210. It does not connect to Gemini, Cloudflare, an external server, or any other online service.

## What this version does

- Accepts a short Hungarian question typed on the phone's QWERTY keyboard.
- Uses a compact local keyword/intent matcher to select a prepared answer.
- Speaks the answer using Hungarian MP3 clips bundled inside the MIDlet JAR.
- Works without Wi-Fi, mobile data, API keys, subscriptions, recording permission, or network permissions.
- Stores no questions, recordings, or personal data.

## Controls

- **Center Select key:** opens the question field.
- **QWERTY spacebar:** also opens the question field.
- **Left softkey: Options.** Native MIDP SCREEN command, kept on the left.
- **Right softkey: Exit.** Native MIDP EXIT command, kept on the right.

The Options menu has Ask a question, Test voice, Tell me a joke, Ask a riddle, and About AshaAI Mini.

## Topics understood in this first version

| Example question | Spoken answer |
| --- | --- |
| Mi a Nap? | The Sun is a star and gives Earth light and warmth. |
| Mi a Hold? | The Moon orbits Earth. |
| Hány lába van a póknak? | A spider has eight legs. |
| Mit tudsz a kutyákról? | A short fact about dogs. |
| Miért kék az ég? | A simple explanation of why the sky looks blue. |
| Mi az a delfin? | A short fact about dolphins. |
| Mi a Föld? | A short fact about Earth. |
| Mondj egy viccet! | A child-friendly joke. |
| Mondj egy találós kérdést! | A classic riddle. |
| Mennyi három meg kettő? | A spoken arithmetic answer. |

Unknown questions receive a spoken fallback that suggests supported topics. The keyword matcher is deliberately small and predictable; this is not a general-purpose LLM.

## Voice

The answers are generated during the build with the open-source eSpeak Hungarian voice, then encoded as 16 kHz mono MP3 clips. The clips are bundled into the JAR and played with the phone's JSR-135 media player. This first voice is synthetic and may sound robotic; it does not depend on network TTS.

## Important limitation

This release speaks answers, but does **not** yet understand arbitrary spoken questions. Questions are typed. The Asha 210 records AMR-NB audio, and general-purpose offline speech recognition would require a separate compact recognizer and reliable access to decoded microphone samples. That is a later experiment, not a feature claimed by this build.

## Build

Requirements: JDK 17, curl, unzip, eSpeak with Hungarian voice support, and FFmpeg with MP3 encoding.

Run bash ./app/build.sh.

The script generates the audio assets locally, compiles for CLDC 1.1 / MIDP 2.0, pre-verifies the classes, packages the audio clips, and writes the JAR, JAD, and SHA-256 checksums to app/dist/.

The GitHub Actions workflow installs eSpeak and FFmpeg automatically before building.
