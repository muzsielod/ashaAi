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
- **Audio API probe:** queries the Java ME capture protocols and content types exposed by the firmware.
- **Start recording / Stop recording:** requests `capture://audio` through JSR-135 and records to memory. Recording automatically stops after 10 seconds as a safety limit; for the test, speak for 3–5 seconds and stop it manually.
- **Play recording:** attempts to play the captured bytes using the MIME type reported by the phone.
- **HTTPS test:** performs a small GET request to `https://example.com/`. A successful HTTP response proves that the phone could establish TLS and make an HTTPS request to that host. It does not prove that our eventual API host will work.
- **No audio upload:** recordings remain in memory. Nothing is sent to any server.

The diagnostic screen intentionally displays technical text. This is not the final product UI.

## Build locally

Requires a JDK, `curl`, and `unzip`. On Linux/macOS:

```sh
./test-app/build.sh
```

The script downloads pinned compiler, CLDC/MIDP API stubs, JSR-135 API classes and ProGuard; then compiles for Java class-file version 45.3, pre-verifies the classes for CLDC, creates the JAR/JAD and checks their metadata.

Output is written to `test-app/dist/`.

## Compatibility and limitations

- The application targets CLDC 1.1 and MIDP 2.0 for compatibility with MIDP 2.1 handsets.
- JSR-135 is optional. Its test code is isolated so the keyboard and HTTPS tests can still run on a phone without Mobile Media API support. The phone must provide its own MMAPI implementation; the build does not bundle an emulator's media implementation.
- The HTTPS test checks a public read-only endpoint only.
- It does not test audio upload/download yet.
- It does not change the Facebook shortcut assignment.
- A MIDlet normally receives key events only while it is foregrounded. No Facebook-key event while foregrounded does not prove that the key cannot launch the app from the home screen.
- The recording is held in memory only and is discarded when the app exits.
