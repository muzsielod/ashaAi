# AshaAI Hardware Test MIDlet

A temporary diagnostic application for the Nokia Asha 210 / Series 40. It is separate from the final voice-only assistant.

## Download the build

Every successful build publishes an **AshaAI Hardware Test** GitHub Actions artifact containing:

- `AshaAI-Hardware-Test.jar` — the installable MIDlet suite;
- `AshaAI-Hardware-Test.jad` — its Java Application Descriptor;
- `SHA256SUMS` — checksums for both files.

Open the repository's **Actions** tab, choose **Build AshaAI Hardware Test**, open the latest successful run, then download the artifact named `AshaAI-Hardware-Test`.

## Tests included

- **Physical keys:** the full-screen canvas displays key-down, key-up and repeat events with Java ME key codes. Press the Facebook key while the test app is in the foreground and note whether an event appears.
- **Audio capabilities:** reports media API properties, supported protocols and capture MIME types.
- **Start recording / Stop recording:** requests `capture://audio` through JSR-135 and records to memory. Recording automatically stops after 10 seconds as a safety limit; for the test, speak for 3–5 seconds and stop it manually.
- **Play recording:** attempts playback using the recorded MIME type reported by `RecordControl.getContentType()`, and displays the failing stage, MIME type and byte count when playback fails.
- **HTTP test:** makes a read-only GET to `http://example.com/` to test basic network connectivity without sending user data.
- **HTTPS test (5 hosts):** makes read-only GET requests to `https://example.com/`, `https://www.google.com/`, `https://generativelanguage.googleapis.com/v1beta/models` (no API key), `https://www.cloudflare.com/`, and the AshaAI Worker probe `https://ashaai-tls-check.muzsielod.workers.dev/health`. Any HTTP response (including 401/403/1010) confirms TLS and HTTP completed for that host. The request uses a descriptive AshaAI User-Agent because Cloudflare documents that some default library User-Agent values can be blocked by its `workers.dev` Browser Integrity Check before a Worker runs. It records phone clock, Java ME platform properties, HTTP status, negotiated TLS protocol/cipher when exposed, and the exact failure stage/exception.
- **Readable diagnostics:** wraps text to the actual font pixel width, including long exception names without spaces. Use the up/down navigation keys, or the **Scroll log up/down** menu commands, to read the entire output.
- **No audio upload:** recordings remain in memory. Nothing is sent to any server.

The diagnostic screen intentionally displays technical text. This is not the final product UI.

## Build locally

Requires a JDK, `curl`, and `unzip`. On Linux/macOS:

```sh
./test-app/build.sh
```

The script downloads pinned compiler, CLDC/MIDP API stubs and ProGuard; compiles the minimal JSR-135 declarations from `build-support/jsr135` as a compile-time-only library; compiles for Java class-file version 45.3; pre-verifies the classes for CLDC; creates the JAR/JAD; and validates the package. The JSR-135 declarations are not included in the application JAR, because the handset must provide its own real media API implementation.

Output is written to `test-app/dist/`.

## Version history

- **0.1.6:** adds the deployed AshaAI `workers.dev` health endpoint and a descriptive User-Agent to the HTTPS probes.
- **0.1.5:** adds the exact Gemini API hostname to the HTTPS/TLS probe, without sending an API key.
- **0.1.4:** multi-host HTTPS/TLS probe, phone clock and Java ME platform diagnostics, negotiated protocol/cipher reporting.
- **0.1.3:** pixel-accurate wrapping, long-word splitting and explicit scroll commands; improved D-pad game-action handling.
- **0.1.2:** recording MIME type fix; separate HTTP and HTTPS probes; initial multi-line status display.

## Compatibility and limitations

- The application targets CLDC 1.1 and MIDP 2.0 for compatibility with MIDP 2.1 handsets.
- JSR-135 is optional. Its test code is isolated so the keyboard and network tests can still run on firmware without Mobile Media API support.
- The HTTP/HTTPS tests use public read-only endpoints only. The HTTPS probe contacts five endpoints and sends no personal data.
- It does not test audio upload/download yet. A successful HTTPS probe confirms compatibility only with the host(s) that passed; the eventual AshaAI gateway must also be tested.
- It does not change the Facebook shortcut assignment.
- A MIDlet normally receives key events only while it is foregrounded. No Facebook-key event while foregrounded does not prove that the key cannot launch the app from the home screen.
- The recording is held in memory only and is discarded when the app exits.
