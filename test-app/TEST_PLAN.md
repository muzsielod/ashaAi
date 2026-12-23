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
5. Also test the camera shortcut key.
6. If either does nothing, return to the home screen and test its normal system action.

The Nokia handset tested so far did not deliver Facebook or camera shortcut key events to the foreground MIDlet. Treat them as firmware-reserved until a supported shortcut reconfiguration option is found.

## 3. Microphone and playback

1. Select **Audio capabilities** and note the MMAPI version, capture support flag and capture MIME types. Use the up/down navigation keys or Menu → Scroll log up/down for long output.
2. Select **Start recording**.
3. Speak for 3–5 seconds, then select **Stop recording**. Recording automatically stops after 10 seconds.
4. Note the byte count and **Recorded MIME** shown after stopping.
5. Select **Play recording**.
6. If it fails, note the complete **Playback failed at ...** message, MIME type, byte count and exception.

Pass requires non-empty bytes and audible playback. An API listing alone is not a pass.

## 4. Network / Wi-Fi

1. Connect the phone to a Wi-Fi network that permits internet access.
2. Run **HTTP test** and record the status or full exception.
3. Run **HTTPS test (3 hosts)** and let all three probes finish. Use the scroll controls to read the full output. Record the phone clock, platform/configuration/profile lines, each host result, HTTP status, TLS protocol/cipher if available, and the exact failure stage/exception.

Interpretation:
- HTTP succeeds but all three HTTPS hosts fail: check the phone clock first, then investigate the Java ME access point, certificate trust store, TLS version/cipher compatibility and port-443 routing. The MIDlet error text may remain generic.
- Both fail: investigate Wi-Fi routing, DNS, Java ME networking permissions and the handset's HTTP stack before concluding TLS is the problem.
- Some HTTPS hosts succeed and others fail: Java ME HTTPS works at least for the successful hosts; investigate host-specific certificate chains, TLS configuration, SNI or network filtering. The eventual service host still needs its own test.
- All three HTTPS hosts succeed: the handset can establish HTTPS to these hosts, but the eventual service host still needs a separate compatibility test.

The tests send no personal data and have no request body. They only request public pages. Opera Mini opening a page is not a direct Java ME HTTPS test because Opera Mini can fetch/process pages through its own proxy infrastructure.

## 5. Report results

Send the project maintainer:
- exact phone model (single SIM / dual SIM if known);
- software/firmware version shown in phone information;
- whether install and launch succeeded;
- Facebook and camera shortcut behavior in foreground and from home screen;
- capture support flag and capture MIME types;
- recording byte count and **Recorded MIME**;
- whether playback was audible;
- HTTP result;
- complete HTTPS result.

Do not send recordings, Wi-Fi passwords, SIM details, IMEI, serial number, or account credentials.
