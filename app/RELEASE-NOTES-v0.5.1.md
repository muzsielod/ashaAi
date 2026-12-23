# AshaAI 0.5.1

- Adds an online typed-question fallback that sends arbitrary Hungarian questions to Gemini and receives generated answers.
- Adds a handset microphone capture-format diagnostic using the Java ME capture API.
- Retains push-to-talk audio input and the offline Hungarian answer pack.
- Does not enable Google Cloud Speech-to-Text: although its V1 API has a 60-minute monthly free allowance and supports AMR, Google requires a linked Cloud Billing account. This is intentionally not enabled without explicit approval.
- Does not enable online TTS or any service that can generate charges.

Physical Nokia Asha 210 testing is still required to determine which capture MIME types the handset actually reports and whether Gemini accepts its recording.
