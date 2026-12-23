# AshaAI hardware test procedure

Run these tests in order. Use only a quiet room and a harmless 3–5 second spoken sample.

## 1. Install and launch

1. Download the latest successful **AshaAI-Hardware-Test** artifact from the repository's GitHub Actions page.
2. Extract the ZIP on your computer. It contains a JAR and JAD file.
3. Transfer `AshaAI-Hardware-Test.jar` to the phone using Bluetooth, USB or microSD, depending on the handset's available transfer options. The JAD is useful for OTA installation; for local file installation, open the JAR.
4. Accept installation and launch **AshaAI Hardware Test** from the Applications/Collection area.
5. Confirm the test screen appears and the Menu opens.

Record: install success / failure and any exact phone error.

## 2. Physical key probe

1. Leave the test app in the foreground.
2. Press and release several keyboard keys; confirm DOWN and UP events appear.
3. Press and hold a normal key; check for repeat events.
4. Press and release the dedicated Facebook key.
5. If it does nothing, return to the home screen and press the Facebook key once. Record what the firmware launches.

Interpretation:
- If ordinary keys produce DOWN/UP but Facebook produces no event, the firmware likely reserves or filters the Facebook key while the MIDlet is foregrounded.
- If Facebook produces events, record both numeric key codes and whether release is delivered.
- If it launches Facebook or another system screen, note whether a long press behaves differently.

## 3. Microphone and playback

1. Select **Audio capabilities** and note the MMAPI version, capture support flag and capture MIME types. Use the up/down navigation keys to scroll through long output.
2. Select **Start recording**.
3. Speak for 3–5 seconds, then select **Stop recording**. Recording automatically stops after 10 seconds.
4. Note the byte count and **Recorded MIME** shown after stopping. This is read from the RecordControl, not the capture Player.
5. Select **Play recording**.
6. If it fails, note the complete **Playback failed at ...** message, MIME type, byte count and exception. Use up/down to scroll.

Pass requires non-empty bytes and audible playback. An API listing alone is not a pass.

If the app reports that the audio API is unavailable, the handset firmware may not expose JSR-135 to Java applications. Continue with the key and network tests.

## 4. Network / Wi-Fi

1. Connect the phone to a Wi-Fi network that permits internet access.
2. Run **HTTP test** and record the status or full exception.
3. Run **HTTPS test** and record the status or full exception. Scroll to read all lines.

Interpretation:
- HTTP succeeds but HTTPS fails: the network works, so investigate TLS version, certificate trust, hostname verification or the phone's HTTPS implementation.
- Both fail: investigate Wi-Fi routing, DNS, Java ME networking permissions and the handset's HTTP stack before concluding TLS is the problem.
- HTTPS succeeds: the handset can establish HTTPS to this test host, but the eventual service host still needs a separate compatibility test.

The test sends no personal data and has no request body. It only requests a public page.

## 5. Report results

Send the project maintainer:
- exact phone model (single SIM / dual SIM if known);
- software/firmware version shown in phone information;
- whether install and launch succeeded;
- Facebook key behavior in foreground and from home screen;
- capture support flag and capture MIME types;
- recording byte count and **Recorded MIME**;
- complete playback error (if any);
- HTTP result;
- HTTPS result.

Do not send recordings, Wi-Fi passwords, SIM details, IMEI, serial number, or account credentials.
