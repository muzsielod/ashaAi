# AshaAI architecture

## User experience

Voice-only Hungarian question-and-answer assistant:
- press and hold the chosen physical key to record;
- release to submit;
- short non-verbal cue while processing;
- play the spoken Hungarian answer;
- return to idle automatically.

No text, transcript, chat bubbles, provider selector, or settings screens in normal operation.

## Phone-side state machine

IDLE -> RECORDING -> UPLOADING -> WAITING_FOR_ANSWER -> PLAYING -> IDLE

Error states return to IDLE with a short error tone. A long press can cancel playback/processing where technically possible.

The selected key must be configurable during development because Nokia key codes and event delivery need testing on the real device. Avoid relying on a key reserved by the firmware.

## Request flow

1. The MIDlet captures a short audio clip.
2. It sends an HTTPS request to the gateway.
3. The gateway authenticates the device and applies size/time limits.
4. The gateway sends audio to the selected LLM provider.
5. The model returns a concise Hungarian answer as text.
6. The gateway passes the answer to the Hungarian TTS service.
7. The gateway returns audio in a codec/container confirmed by handset testing.
8. The MIDlet plays the audio and discards temporary audio buffers.

## Provider choice

Google Gemini is the initial candidate because audio understanding can avoid a separate speech-to-text service. Before implementation, confirm the currently available model, audio input format, regional availability, and free-tier quota. Provider names and free quotas must be configuration, not hard-coded assumptions.

The gateway must not expose provider API keys to the MIDlet. Use a revocable per-device token, request limits, audio-size limits, timeouts, and abuse protection.

## Speech synthesis

Use a self-hosted open-source TTS engine if a suitable Hungarian voice is available and its license permits the intended distribution/use. Piper is a candidate, but availability, quality, and license of a Hungarian voice model must be checked separately. A Cloudflare Worker should call a separate TTS service; it should not attempt to run a native TTS executable inside the Worker.

## Response policy

- Always answer in Hungarian.
- Use simple, friendly, child-appropriate wording.
- Aim for 1–3 short sentences and about 20–30 seconds maximum.
- If unsure, say so plainly instead of inventing facts.
- Avoid dangerous instructions; encourage asking a trusted adult for serious or risky topics.
- Do not retain audio or transcripts by default.

## Gateway API sketch

### POST /v1/ask

Request:
- Authorization: Bearer device-token
- Content-Type: audio content type confirmed by device test
- Body: raw audio bytes

Response on success:
- Content-Type: audio format confirmed by device test
- Body: generated spoken answer

Errors use small HTTP status codes and machine-readable identifiers. The MIDlet maps errors to non-verbal audio cues; it does not display text.

## Constraints and risks

- JSR-135 microphone capture is optional/firmware-dependent.
- Nokia firmware TLS stacks may not support current server requirements.
- Audio codecs supported by the handset must be measured, not guessed.
- A free-tier AI API is not guaranteed to remain free or unlimited.
- Gateway and TTS hosting need a sustainable free or low-cost operating arrangement.
