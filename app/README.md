# AshaAI — first real-device MVP

This is the actual voice application, separate from the temporary hardware diagnostic MIDlet.

## What works in this first slice

- Test connection: direct HTTPS GET from the handset to the deployed AshaAI Cloudflare Worker.
- Say hello: requests a short Hungarian greeting synthesized by Gemini TTS and plays the returned WAV through the handset.
- Record question: records up to seven seconds with JSR-135.
- Stop and send: sends the captured bytes and the handset-reported MIME type to the Worker. Gemini audio understanding creates a short Hungarian child-appropriate answer; Gemini TTS speaks it back.
- No transcript is displayed.
- The microphone recording and generated response are held in memory only. They are not written to persistent storage or logged by the application.

The menu commands are temporary controls for the first hardware test. After network, recording and playback are proven together, the interaction can be simplified and mapped to a suitable key delivered to MIDlets. The handset's Facebook key has not yet been shown to generate a Java ME key event.

## Build

Run on Linux/macOS with JDK 17, curl and unzip:

    bash ./app/build.sh

The build produces app/dist/AshaAI.jar and AshaAI.jad. It targets CLDC 1.1 / MIDP 2.0 and pre-verifies the classes. The compile-only JSR-135 declarations come from the hardware test project and are not packaged.

## Cloudflare Worker setup

The Worker source is in cloudflare/worker.js. It is deployed to:

    https://ashaai-tls-check.muzsielod.workers.dev

Required Worker secrets:
- ASHA_DEVICE_TOKEN: a revocable per-device bearer token; created for the delivered test JAR.
- GEMINI_API_KEY: your Gemini Developer API key. Add it in Cloudflare Dashboard → Workers & Pages → ashaai-tls-check → Settings → Variables and Secrets → Add secret.

Never put the Gemini API key in the JAR, Java source or public repository. Do not send it in chat.

## Gemini models and cost

- Speech understanding: gemini-3.8-flash.
- Speech synthesis: gemini-3.8-flash-tts.
- The TTS model currently has no free usage allowance. A short greeting is a small paid request, but the account needs the relevant Gemini API access and billing enabled. Check the current Google price sheet before repeated testing.

## First hardware test

1. Install AshaAI.jar.
2. Run Test connection. It should show the READY state; this tests direct HTTPS to the actual Worker host.
3. After adding GEMINI_API_KEY as a Cloudflare secret, choose Say hello. The phone should speak a short Hungarian greeting.
4. Only after that succeeds, test Record question, speak for 2–4 seconds, then choose Stop and send.
5. If the recording request fails with HTTP 415, send the exact recorded MIME reported in the diagnostic app; the current Gemini audio endpoint accepts common AAC, FLAC, MP3, M4A, MP4, OGG, PCM, WAV and WebM formats, but not every proprietary handset codec.

The app never falls back to plaintext HTTP.
