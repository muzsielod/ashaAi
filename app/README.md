# AshaAI Mini — offline Hungarian child-friendly voice companion (v0.4.0)

AshaAI Mini is a fully offline Java ME application for the Nokia Asha 210. It does not connect to Gemini, Cloudflare, an external server, or any other online service.

## What this version does

- Accepts short Hungarian questions typed on the phone's QWERTY keyboard.
- Uses a local Hungarian keyword matcher to select from a growing collection of child-friendly answers.
- Speaks answers using a bundled neural Hungarian voice (Piper Anna, medium quality).
- Works without Wi-Fi, mobile data, API keys, subscriptions, recording permission, or network permissions.
- Stores no questions, recordings, or personal data.

## Controls

- Center Select key opens the question field.
- QWERTY spacebar also opens the question field.
- Left softkey: Options. Native MIDP SCREEN command, kept on the left.
- Right softkey: Exit. Native MIDP EXIT command, kept on the right.

## Topics

The expanded knowledge set covers greetings, numbers, simple arithmetic, the Sun, Moon, Earth, space, weather, rainbows, plants, volcanoes, dinosaurs, pets, wild animals, insects, birds, fish, the human body, sleep, food, school, feelings, hygiene, road safety, fire safety, and what to do if approached by an unknown adult.

Answers are intentionally short and suitable for roughly ages 6–7. The matcher is still a small offline FAQ/intent system, not a general-purpose language model. Unknown or ambiguous questions receive a spoken fallback rather than a fabricated answer.

## Voice

The voice clips are generated at build time with Piper's local neural Hungarian Anna voice (medium quality, 22.05 kHz), then encoded as mono MP3 and bundled in the JAR. The Nokia only plays the finished audio; it does not run the neural TTS model. The Piper model is approximately 63 MB but is not included in the phone installation package.

Piper engine: GPL-3.0. The Anna voice model card identifies the voice as Hungarian medium quality, with a CC0 dataset; the voice repository identifies the model as MIT licensed. Review upstream voice licensing before redistribution.

## Important limitation

This release speaks answers, but does not yet understand arbitrary spoken questions. Questions are typed. A later stage can investigate compact offline speech recognition, subject to the Asha 210's memory and microphone codec limitations.

## Build

Requirements: JDK 17, curl, unzip, Python 3, pip, and FFmpeg with MP3 encoding.

Run bash ./app/build.sh.

The script downloads Piper and the Hungarian voice model for build-time use, generates the spoken clips, compiles for CLDC 1.1 / MIDP 2.0, pre-verifies the classes, packages the audio clips, and writes the JAR, JAD, and SHA-256 checksums to app/dist/.

The neural model and Piper engine are not shipped in the MIDlet. Only compressed audio answers are installed on the phone.
