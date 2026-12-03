# Zawa — WhatsApp Presence Monitor

Zawa is an Android prototype for recording **visible WhatsApp Web presence signals** for a contact who has explicitly agreed to be monitored.

## Current implementation

- WhatsApp Web is displayed inside the app; the user must authenticate and open the permitted contact's chat.
- Monitoring requires an explicit in-app consent confirmation.
- While the monitor screen remains in the foreground, the app polls the open chat header and records visible status text such as `online` and `last seen`.
- Online observations open a session record; a visible last-seen observation closes it.
- Observations and sessions are stored locally in SQLite.
- CSV export includes session and presence rows.

## Important limitations

This is **not yet a feature-complete port** of the original WhatsApp Beacon project.

- One open chat is monitored at a time; the user must navigate to the chat manually.
- Monitoring stops when the app leaves the foreground. There is no hidden/background surveillance service.
- The monitor only sees status text WhatsApp exposes in the authenticated Web interface. It cannot reveal presence hidden by WhatsApp privacy settings.
- WhatsApp may block embedded WebViews or change its DOM. The header selectors and status parsing are best-effort and have not yet been validated against the current WhatsApp Web build on a physical Android device.
- No APK/device acceptance test has been completed yet. A successful CI build proves compilation only, not successful WhatsApp login or reliable status capture.
- The original project's analytics dashboard, multi-contact scheduler, richer localized parser, Excel export and JSON export are not yet ported.

## Build

Push to `main` or run **Actions → Build Zawa APK → Run workflow**. The workflow uploads `zawa-debug-apk` as a downloadable artifact.

## Use

1. Install the debug APK.
2. Open Zawa and authenticate to WhatsApp Web if the embedded browser is accepted.
3. Open the chat of the person who explicitly consented.
4. Enter the exact displayed contact name and tick the consent confirmation.
5. Start monitoring while keeping Zawa open.
6. Stop monitoring when finished, or export the local history as CSV.

The app does not read message bodies or send messages.
