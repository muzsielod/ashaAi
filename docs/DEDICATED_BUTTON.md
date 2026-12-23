# Dedicated Facebook / social shortcut key investigation

## Goal

Use the Asha 210's dedicated Facebook/social hardware key as the primary AshaAI push-to-talk control, ideally launching AshaAI directly and allowing press-and-hold recording.

## Known device variants

The Asha 210 was sold in regional variants with either a Facebook shortcut key or a WhatsApp shortcut key. The user's handset has been physically confirmed to have the **Facebook-labeled key**. Treat this as the Facebook-key variant for testing; do not assume the WhatsApp-key behavior or firmware mapping applies.

## Important platform boundary

The key is handled initially by Series 40 firmware. A normal MIDlet cannot assume it can globally intercept hardware keys while another application or the home screen is active. Java ME key events are generally delivered only while the MIDlet has focus, and the platform may reserve the dedicated social key for its preconfigured application.

## Investigation steps

1. Inspect the handset's settings for shortcut / dedicated key customization. If the phone allows changing the target application, test whether AshaAI appears as an assignable application.
2. Install a minimal MIDlet that logs key codes only while it is in the foreground. Test short press, long press, and key release behavior for the social key.
3. Test whether a short press or long press launches the currently assigned social application, and whether that assignment can be changed through supported phone settings.
4. Check whether the installed MIDlet can be selected as the key's target through Series 40 application shortcuts or operator/firmware configuration.
5. Only investigate firmware modification if supported configuration cannot achieve the goal and a reliable recovery path exists.

## Fallback behavior

If the firmware cannot remap the dedicated key, AshaAI must still be easy to launch from the Applications menu and use a convenient in-app physical key for push-to-talk. Do not promise global key interception without proof.

## Acceptance criteria

Preferred:
- From the home screen, pressing the social key launches AshaAI.
- A long press begins recording, or the app starts in a ready-to-record state.
- A second press / release behavior is reliable and does not accidentally open Facebook.

Minimum:
- The key launches AshaAI through a supported system shortcut assignment, even if press-and-hold recording is not possible until the app has focus.


## Confirmed handset test (2026-12-23)

The user tested the Facebook key and the camera shortcut key while the diagnostic MIDlet was in the foreground. **Neither key generated a Java ME key event/code in the app.**

This confirms that these two shortcut keys are not exposed as ordinary MIDlet key events on the tested firmware. It does not by itself establish what the keys do from the home screen, or whether the system allows their target applications to be reassigned.

Next investigation:
1. From the phone's home screen, press the Facebook key and note which app opens.
2. Inspect Settings for a dedicated-key or shortcut reassignment option.
3. Check whether installed Java applications are offered as a target. If AshaAI is not an allowed target, use the Applications menu / a normal in-app key as the supported fallback.
4. Do not spend further effort trying to receive those reserved keys inside the foreground MIDlet unless new firmware-specific evidence appears.
