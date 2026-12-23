# Hardware validation plan

The first milestone is a small diagnostic MIDlet. It is not the final voice assistant UI; it is a controlled compatibility test. The final product remains voice-only and displays no text.

## Before testing
1. Charge the Nokia Asha 210.
2. Confirm Wi-Fi works on a WPA2 network.
3. Confirm Java applications can be installed from microSD or USB.
4. Record the exact model variant and firmware/software version.
5. Use a disposable test recording; do not capture private conversations.

## Test matrix

| Test | What to verify | Pass condition |
|---|---|---|
| MIDlet install | JAR/JAD install and launch | App launches |
| Key input | Detect physical key events | A key reliably starts/stops a test action |
| Audio capture API | JSR-135 capture locator and RecordControl | A short microphone recording succeeds |
| Audio format | Recorded MIME type/codec | Format identified and bytes available |
| Local playback | Play captured sample | Recording audible through speaker |
| Wi-Fi HTTPS | Connect to controlled HTTPS endpoint | TLS handshake and request succeed |
| Upload | POST a short audio sample | Server receives intact bytes |
| Download/playback | Download a compatible audio sample | Handset plays it reliably |
| Stability | Repeat short tests | No crash or lockup |

## Audio capability probing

The MIDlet should check whether javax.microedition.media.Manager is present and query supported capture protocols/content types where supported. It should attempt the standard JSR-135 capture locator, capture://audio, only after checking API availability.

A successful Player creation is not enough: verify that a RecordControl exists, recording produces non-empty bytes, and the result can be played back.

Some Series 40 firmware builds may omit or restrict recording functionality even when parts of JSR-135 are present. If microphone capture is unavailable to Java ME, stop and investigate firmware-specific options rather than building the cloud pipeline around an unsupported assumption.

## TLS and network probing

Test HTTPS against a modern TLS endpoint and record only diagnostic outcomes: connection success/failure, HTTP status, exception class/message, and response byte count.

Never record Wi-Fi passwords, tokens, audio contents, or other secrets in logs. If modern TLS fails, investigate a compatible secure transport or a local-network bridge. Do not silently downgrade to plaintext HTTP over public networks.

## Go/no-go criteria

Proceed to the complete app only after microphone capture is confirmed, a recording is playable, Wi-Fi HTTPS works (or a secure alternative is proven), and a compatible audio response format can be played. If any test fails, revise the architecture first.


## First physical handset results (2026-12-23)

The user tested the diagnostic MIDlet on the actual Nokia Asha 210 and reported:

| Test | Result | Interpretation |
|---|---|---|
| Microphone capture | Passed | Java ME capture works on this handset. |
| Local playback | Passed on the retest | The captured recording can be played through the phone. |
| HTTP GET | Passed, HTTP 200 | Wi-Fi, DNS, basic Java ME HTTP connectivity and the test endpoint work. |
| HTTPS GET | Failed | Needs a separate TLS/certificate/HTTPS-stack diagnosis; do not infer the specific cause from the result alone. |
| Facebook shortcut key in foreground | No key event | Not exposed as an ordinary MIDlet key event in this test. |
| Camera shortcut key in foreground | No key event | Not exposed as an ordinary MIDlet key event in this test. |

The initial playback failure was resolved on the subsequent test, but the exact change/result should not be attributed to a particular codec without recording MIME details. Exact phone firmware version, model variant, recorded MIME type and full HTTPS exception remain to be collected.

### Current implementation priorities

1. Preserve the working capture and playback path; collect exact recorded MIME and byte count in the next diagnostic result.
2. Diagnose HTTPS without downgrading audio requests to plaintext HTTP on public networks. Test an additional TLS endpoint and capture the complete exception/stage.
3. Treat Facebook and camera shortcut keys as firmware-reserved for now. Investigate supported system shortcut settings instead of attempting global interception from a MIDlet.
4. Keep the diagnostics readable on the Asha's small screen using measured text wrapping and scroll controls.


## Follow-up physical handset results (2026-12-23)

The user reports the following results from the updated diagnostic MIDlet:

| Test | Result | Interpretation |
|---|---|---|
| Microphone capture | Passed | Capture locator/recording works on this handset. |
| Local playback | Passed | Captured audio plays through the handset. |
| HTTP GET | HTTP 200 | Basic internet connectivity and Java ME HTTP operation work. |
| HTTPS GET | Fails at `HttpConnection.getResponseCode()` with the complete error `java.io.IOException: 60 - Error in HTTP operation` | No HTTP response status was received. This is a generic Java ME / Nokia Series 40 networking IOException, not an HTTP status code. It does not by itself identify TLS, certificate validation, cipher negotiation or port-443 routing as the cause. |
| Facebook shortcut key in foreground | No key event | Not exposed as an ordinary MIDlet key event in this test. |
| Camera shortcut key in foreground | No key event | Not exposed as an ordinary MIDlet key event in this test. |

A historical report documents the same `java.io.IOException: 60 - Error in HTTP Operation` on a Nokia Series 40 handset, with the accepted diagnosis pointing to a separate Java application access-point configuration / carrier path. This reinforces that error 60 is not a precise TLS diagnosis. In this handset's case, successful HTTP to the same test host makes HTTPS setup (TLS handshake, certificate trust, SNI/cipher compatibility, or port-443 path) a leading suspect, but not a proven single cause.

The MIDP `HttpsConnection` specification explains that secure-link establishment and certificate-related failures can be raised while moving the connection into the connected state, including calls that trigger response processing. Consequently, an exception at `getResponseCode()` can occur before any HTTP response headers or status code arrive.

### Follow-up: Opera Mini and direct Java ME HTTPS

The user confirmed that the phone opens `https://example.com/` in Opera Mini and displays the reserved documentation/example page. This establishes that Opera Mini can display the page, but it does not establish that a MIDlet can negotiate HTTPS directly: Opera Mini can route page retrieval and processing through Opera proxy infrastructure. The browser result therefore does not overturn the Java ME `IOException: 60` result.

The 0.1.4 diagnostic now probes `example.com`, `www.google.com` and `www.cloudflare.com` independently, logs the handset clock and Java ME platform properties, and reports the HTTP response code plus negotiated TLS protocol/cipher when the handset exposes them. It sends no recording or other user data. Do not send microphone audio over plain HTTP as a workaround.

### Current implementation priorities

1. Preserve the working capture and playback path; collect exact recorded MIME and byte count in the next diagnostic result.
2. Diagnose HTTPS without downgrading audio requests to plaintext HTTP on public networks. Test an additional TLS endpoint and capture full exception/stage before selecting a secure deployment approach.
3. Treat Facebook and camera shortcut keys as firmware-reserved for now. Investigate supported system shortcut settings instead of attempting global interception from a MIDlet.
4. Keep diagnostics readable on the Asha's small screen using measured text wrapping and scroll controls.


## Follow-up multi-host HTTPS result (2026-12-23)

The user reports **1 successful HTTPS connection out of 3**. The confirmed successful result is:

| Host | Result |
|---|---|
| `https://www.google.com/` | `TLS/HTTP OK`, HTTP status **200** |
| Other two original hosts | Failed; exact per-host output has not yet been provided. One reported failure is `java.io.IOException: 60 - Error in HTTP operation`. |

This proves that the handset's Java ME HTTPS stack can complete a TLS/HTTP exchange with at least one public host. HTTPS is therefore not universally unavailable on the device. Error 60 remains a generic networking exception; the two failed hosts and their precise stages must be read from the complete log before assigning a cause.

The next diagnostic build adds the actual Gemini API hostname, `generativelanguage.googleapis.com`, using the unauthenticated `/v1beta/models` path. It deliberately sends no API key. An API-level HTTP response such as 401 or 403 counts as a successful TLS test; it is not an API functionality test. A successful request to `www.google.com` alone does not establish compatibility with the Gemini API host.

Do not upload recordings or send credentials until the production endpoint has passed a direct HTTPS test. Plain HTTP remains unacceptable for audio or authentication traffic.


## Follow-up host-specific HTTPS result (2026-12-23)

The user reports the following from the 0.1.5 four-host diagnostic:

| Host | Result | Interpretation |
|---|---|---|
| `https://generativelanguage.googleapis.com/v1beta/models` | HTTP **403** | A real HTTP response was received, so TLS and HTTP completed successfully for the Gemini API hostname. The status alone does not establish the precise authorization/configuration reason. No API key was sent. |
| `https://www.cloudflare.com/` | `java.io.IOException: 60 - Error in HTTP operation` during TLS/HTTP handshake | The MIDlet did not receive an HTTP response from this hostname. This is a hostname-specific failure; it does not prove that a separate Cloudflare Worker hostname fails the same way. |

### AshaAI Worker TLS probe

A minimal public Cloudflare Worker named `ashaai-tls-check` has been deployed to:

`https://ashaai-tls-check.muzsielod.workers.dev/health`

The probe accepts only GET and HEAD and returns a fixed JSON health response. It has no secrets, does not call external services, does not receive audio, and Worker observability is disabled. The endpoint exists specifically to test whether the Asha 210's Java ME HTTPS stack can connect to an actual `workers.dev` hostname.

Cloudflare documents that requests to `workers.dev` are subject to Browser Integrity Check, and that some default library User-Agent values can be blocked before the Worker executes. Therefore the next diagnostic build sends a descriptive User-Agent identifying the MIDlet. This does not bypass TLS or security validation; it makes the request identifiable to the HTTP-layer check.

The 0.1.6 diagnostic adds the exact Worker health URL as a fifth HTTPS host. A 200 response confirms successful TLS/HTTP to the Worker hostname. An HTTP-layer denial such as 403 or 1010 also proves that TLS completed, but would require a separate request-policy fix. Error 60 before an HTTP status would mean this hostname also fails at the transport/handshake stage.

Do not send real audio or credentials until the exact production gateway URL has passed an HTTPS test. Plain HTTP remains unacceptable for audio or authentication traffic.
