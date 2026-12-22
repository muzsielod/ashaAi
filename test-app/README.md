# AshaAI Hardware Test MIDlet

This is a temporary diagnostic application for the Nokia Asha 210. It is separate from the final voice-only assistant.

## Current tests

- **Physical keys:** the custom full-screen canvas displays key-down, key-up and repeat events with Java ME key codes. Press the Facebook key while this app is in the foreground and note whether any event appears.
- **Audio API probe:** queries the Java ME capture protocols and content types exposed by the firmware.
- **Record 5 sec:** despite the menu label, recording continues until you select **Stop recording**. Speak for about 3–5 seconds.
- **Play recording:** attempts to play the captured bytes using the MIME type reported by the phone.
- **HTTPS test:** performs a small GET request to https://example.com/. A successful HTTP response proves that the phone could establish TLS and make an HTTPS request to that host. It does not prove that our eventual API host will work.
- **No audio upload yet:** no recording is uploaded anywhere. An upload test needs a dedicated endpoint controlled by this project; do not send microphone data to a generic public test service.

The diagnostic screen intentionally displays technical text. This is not the final product UI.

## Build

Target APIs: MIDP 2.1, CLDC 1.1 and optional JSR-135 (Mobile Media API).

Build with a Java ME SDK that includes MIDP 2.1 / CLDC 1.1 and the Mobile Media API. Import this directory as a Java ME project in the SDK/IDE and build a MIDlet suite. The application class is:

`hu.ashaai.test.HardwareTestMidlet`

Set the suite name to `AshaAI Hardware Test`, vendor to `AshaAI`, and MIDlet version to `0.1.0`.

The source is deliberately kept compatible with older Java syntax. JSR-135 is an optional API on Java ME devices; if the build SDK lacks its JAR, add the SDK's Mobile Media API library to the project. If the device lacks recording support, the app must still install and run so the key and HTTPS tests remain useful.

## Important limitations

- The HTTPS test checks a public read-only endpoint only.
- It does not test audio upload/download yet.
- It does not alter the Facebook shortcut assignment.
- A MIDlet normally receives key events only while it is foregrounded. No event from the Facebook key while foregrounded does not prove that the key cannot launch the app from the home screen.
- The recording is held in memory only and is discarded when the app exits.
