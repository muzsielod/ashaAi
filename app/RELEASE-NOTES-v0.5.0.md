# AshaAI 0.5.0 release notes

- Restores push-to-talk recording and direct HTTPS Gemini audio input.
- Uses Gemini 3.1 Flash-Lite first and Gemini 3.5 Flash-Lite as a fallback.
- Shows Gemini's newly generated Hungarian answer in a scrollable field.
- Keeps the bundled offline Hungarian knowledge and Piper Anna clips available.
- API key remains in memory only; recorded audio is not saved locally.
- Online Gemini TTS is deliberately disabled because current pricing lists no free usage allowance for Gemini 3.8 Flash TTS.
- Hold SPACE to record; release SPACE to send. The center Select key and native softkeys are not intercepted.

The GitHub Actions build is the required compile/package verification. The MIDlet still requires testing on a physical Nokia Asha 210 for its actual recording MIME type and Gemini response.
