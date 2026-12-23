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

1. Select **Audio capabilities** and note the reported capture protocols/MIME types.
2. Select **Start recording**.
3. Speak for 3–5 seconds, then select **Stop recording**. Recording automatically stops after 10 seconds.
4. Note the byte count and MIME type.
5. Select **Play recording** and listen through the phone speaker.

Pass requires non-empty bytes and audible playback. An API listing alone is not a pass.

If the app reports that the audio API is unavailable, the handset firmware may not expose JSR-135 to Java applications. Continue with the key and HTTPS tests.

## 4. HTTPS / Wi-Fi

1. Connect the phone to a Wi-Fi network that permits internet access.
2. Select **HTTPS test**.
3. Record the HTTP status or exact exception class/message.

A 2xx or 3xx HTTP status means the HTTPS connection reached the endpoint. A DNS, connection, certificate, or protocol exception is a failure requiring separate diagnosis.

## 5. Report results

Send the project maintainer:
- exact phone model (single SIM / dual SIM if known);
- software/firmware version shown in phone information;
- whether install and launch succeeded;
- Facebook key behavior in foreground and from home screen;
- capture protocols/types;
- recording byte count and MIME type;
- whether playback was audible;
- HTTPS result or exact error.

Do not send recordings, Wi-Fi passwords, SIM details, IMEI, serial number, or account credentials.
