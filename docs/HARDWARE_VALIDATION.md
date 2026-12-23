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
