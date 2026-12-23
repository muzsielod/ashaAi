# AshaAI Cloudflare gateway

Worker URL: https://ashaai-tls-check.muzsielod.workers.dev

Routes:
- GET /health: fixed health response, no authentication, no personal data.
- POST /v1/hello: authenticated; Gemini TTS returns a short WAV greeting.
- POST /v1/ask: authenticated; accepts a short audio payload, asks Gemini 3.8 Flash, then uses Gemini 3.8 Flash TTS to return speech.

Worker secrets:
- ASHA_DEVICE_TOKEN: set by the project maintainer; scoped to this one MIDlet and revocable.
- GEMINI_API_KEY: must be added by the account owner. Use Cloudflare Dashboard → Workers & Pages → ashaai-tls-check → Settings → Variables and Secrets → Add secret. Never commit or paste this key into Java source or chat.

Privacy:
- Audio is processed in memory only.
- The Worker does not store audio or transcripts, and does not log request content.
- Response headers disable caching.
- The Worker has no storage bindings.
- The client enforces a 7-second recording limit and 256 KiB upload limit; the Worker repeats the upload size check.
- Only HTTPS is used by the MIDlet.

The first live speech test is a single fixed greeting. Gemini 3.8 Flash TTS currently has no free usage allowance; consult the active Google pricing page before repeated use.
