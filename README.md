# AshaAI

A voice-only Hungarian question-and-answer assistant for the Nokia Asha 210.

## Product goal

The phone behaves like a simple talking question-answer toy:

1. Press and hold the dedicated answer key to record a question.
2. Release the key to submit it over Wi-Fi.
3. A remote AI service understands the Hungarian speech and creates a short answer.
4. A Hungarian child-friendly voice speaks the answer through the phone loudspeaker.

The normal user interface displays **no text**. It uses simple audio cues and, where useful, a minimal non-text visual state indicator.

## Target device

- Nokia Asha 210
- Java ME / MIDP 2.1, CLDC 1.1 target
- Wi-Fi 802.11 b/g
- Physical QWERTY keyboard
- Small QVGA display

Exact Java ME APIs, audio codecs, TLS support, and firmware permissions must be verified on the actual handset before committing to the full implementation.

## Architecture

- **Phone MIDlet:** push-to-talk interaction, audio capture/playback, Wi-Fi HTTPS client.
- **AI gateway:** authenticates the device, calls one free-tier-capable LLM provider, enforces Hungarian and child-appropriate concise answers.
- **Speech service:** converts the answer to Hungarian audio using a self-hosted open-source TTS engine if a suitable Hungarian voice is available.
- **No provider credentials in the JAR.** Secrets stay on the gateway.

The initial provider candidate is Google Gemini, subject to confirming that a currently available model supports the required audio-input workflow and free-tier terms. Free availability and quotas can change; the project must fail gracefully when limits are reached.

## Development strategy

Hardware-first. Start by proving microphone capture, audio playback, HTTPS, and Wi-Fi on the phone. Do not assume JSR-135 recording or modern TLS works merely because the platform advertises Java ME.

See:
- [Hardware validation plan](docs/HARDWARE_VALIDATION.md)
- [Architecture and API contract](docs/ARCHITECTURE.md)

## Privacy and safety

- Do not persist recordings by default.
- Do not log question audio or API credentials.
- Keep answers short, simple, Hungarian, and age-appropriate.
- Do not claim that the service is suitable for unsupervised use by young children.
- Use HTTPS and a per-device revocable token.

## License

GPL-2.0-or-later. See [LICENSE](LICENSE) for the full text.

## Disclaimer

See [DISCLAIMER.md](DISCLAIMER.md) for important information about AI-generated answers, child supervision, and third-party services.
