# flip2calendar-revised

This is a maintained fork of [jevdemon/flip2calendar](https://github.com/jevdemon/flip2calendar), hosted at [walleye001/flip2calendar](https://github.com/walleye001/flip2calendar).
The remote iCalendar changes described below are independent modifications and are not part of the upstream project's official release.

## Fork-specific functionality

- Subscribe to read-only remote iCalendar feeds without Google credentials or Google services.
- Supports `http://`, `https://`, `webcal://`, and `webcals://` feed URLs.
- Add, edit, remove, enable, disable, and manually refresh feeds; configure background checks from 15 minutes to 24 hours, or turn them off.
- Cached feed events remain available if a later refresh fails.
- Remote events are displayed in the existing calendar and marked read-only.
- Day view opens on today; use left and right on the D-pad to change days. Week and month views show dates with events. Open the agenda or set it as the startup view under **Settings > View > Agenda view**, with 0–30 days of history.
- Under **Settings > View**, hide or show Google and iCal feed events independently; this does not disable synchronization or notifications.
- Press **\*** for today, **#** for the top navigation, and the left soft key for a new event. The right soft key cycles Day → Week → Month → Today. In Month view, select a date to open its day.
- Choose from dark and light themes, including Ice, Stormtrooper, SicEm, Ember, and Synthwave, under **Settings > View**. Changes apply immediately. Local and iCal markers use theme-matched colors; Google Calendar colors are preserved when supplied, otherwise the theme palette is used. Palette colors may repeat after all slots have been assigned.
- Share event text or export an event as an iCalendar file. Use emoji tags and customizable reminders on local and Google events.
- Create events without Google using the built-in Device calendar, or add more local calendars.
- Toolbar actions and controls have a visible D-pad focus outline.
- Basic timed/all-day parsing, IANA/fixed-offset/UTC time zones, and daily/weekly/monthly/yearly recurrence expansion are supported.
- Google Calendar remains available as an optional integration.

Current fork releases: [walleye001/flip2calendar releases](https://github.com/walleye001/flip2calendar/releases)

## Remote iCalendar feeds

1. Open **Settings > Calendars > Manage feeds**.
2. Choose **Add** and enter an optional calendar name and feed URL.
3. Use **Edit** to change or remove a feed, select a feed to enable or disable it, or use **Sync** to refresh enabled feeds.

`webcal://` and `webcals://` URLs are normalized to HTTPS. Invalid URLs, unsupported schemes, network/HTTP failures, invalid iCalendar responses, and parser failures are reported in the feed status area.

Background checks are scheduled by Android and may be delayed by battery or network restrictions. Failed checks leave cached events intact and are logged; the next scheduled check retries them. The schedule persists across reboots. Open the updated app once after installation to enable checks for existing feeds.

### Alerts

Feed alerts are enabled by default and can be changed individually under **Settings > Calendars > Notifications > Feed alerts**. A feed event's supported `VALARM` triggers take precedence; otherwise, timed events alert 10 minutes before, and all-day events alert at 6 PM the previous day. Relative start/end triggers, absolute date-time triggers, and repeated alarms are supported. Unsupported triggers are logged and do not receive a default alert.

Feed alarms are scheduled from cached events up to 60 days ahead and restored after reboot. Refresh the feed or open the app to schedule later events, especially if automatic sync is off. Google popup reminders use the event's overrides or calendar defaults and are refreshed when the app loads or an event is saved. Google reminder updates require network access; on Android 15 and later, open the app after reboot to restore them. Android notification permission, exact-alarm permission, battery restrictions, and device settings can affect delivery; when exact alarms are unavailable, reminders may arrive late.

After an iCalendar feed refresh, newly added event IDs generate a notification when the app is not visible and feed alerts are enabled. The first successful refresh establishes a baseline without notifying. Edits to existing events do not generate new-event notifications. This currently applies to iCalendar feeds, not Google Calendar.

After upgrading from an earlier version, reboot and reopen the app to clear any Google reminders scheduled by the old version.

## Device calendars

The Device calendar works offline and needs no Google account. In **Settings > Calendars > Manage feeds > Device calendars**, add or rename local calendars, or delete an added calendar and its events. Select a device calendar when creating an event. Local events support reminders, emoji tags, and weekly, monthly, or yearly recurrence; a single recurring occurrence can be edited or deleted without changing the others.

Export a local calendar from its menu, or choose **Share > Export .ics** in event details. Emoji tags appear before exported event titles. For a recurring local event, choose one occurrence or the entire series. After saving a file, the app offers to delete the exported local events only with confirmation. Sharing cannot confirm delivery, and a canceled or unconfirmed share keeps the events. Verify the file on the other device before deleting. Timed device events use floating local time.

Choose **Share file with more apps** to try messaging apps that accept generic file attachments; availability and delivery depend on the app and carrier. **Share calendar text** and **Text message** send the iCalendar contents as text, not an importable file attachment, and long calendars may require many messages. To send a file instead, save the `.ics` file and attach it in a compatible app. Android Bluetooth file transfer can remain available in the share sheet, but iPhone AirDrop is for Apple devices and is not ordinary Android Bluetooth file transfer.

### LocalSend

The app can send exported events and device calendars to a LocalSend receiver without installing another app on the Flip 2. Install and open LocalSend on the receiving device, such as an iPhone, and connect both devices to the same Wi-Fi. Choose **Export .ics > LocalSend**. To find nearby devices, start searching on the Flip 2, then open the receiver's **Send** tab and tap refresh. Alternatively, enter the receiver's IPv4 address (and port if not the default 53317), shown in LocalSend's receive information. Accept the transfer on the receiving device and import the received `.ics` file in a compatible calendar app.

Only encrypted LocalSend receivers are supported. Discovery is unauthenticated: check the receiver's name and IP before sending private information, especially on shared networks. The receiver certificate is pinned for the transfer, but initial discovery does not prove the device's identity. Local networks may block discovery or connections; manual IP entry can help when multicast is blocked. Canceled, rejected, or failed transfers keep local events. After a successful transfer the app offers, but never automatically performs, deletion; confirm the file is usable on the receiver first.

### Importing calendars

Choose **Settings > Import / Export** to select an `.ics` file or receive one over LocalSend while the receive screen is open. Pick a device calendar and approve the import. Imports create new local copies; importing the same file twice creates duplicates. The same page includes an **iCal workaround** guide for moving local events to a shared source calendar.

The device calendar cannot represent every iCalendar feature. Import rejects unsupported recurrence rules, multi-day events, and other unsupported timing details rather than converting those features. LocalSend requires both devices on the same local network; accept transfers only from devices you trust.

Device calendars are stored in the app on this phone and are not automatically synchronized. Uninstalling the app or clearing its data can remove them. Sharing a live iCalendar link would require a server and is not included.

## App updates

Press **Settings > Updates > Check for updates** for stable releases, or hold that control to check for beta releases. View the installed version's notes with **Installed changelog**; when an update is available, use **Update changelog** or the left soft key for its notes. Viewing release notes requires an internet connection. Beta checks only offer newer, versioned prereleases; Android still requires confirmation and permission to install APKs. Replacing an APK under an unchanged tag is not detected. Older v1.5-beta installations must first install a newer APK manually because their built-in updater is disabled.

The app's original Google/Android behavior remains available; see the [upstream README](https://github.com/jevdemon/flip2calendar#readme) for general usage and device guidance.

## Google Calendar setup

Google OAuth is optional for this fork. Remote iCalendar feeds do not require a Google account or Google services.

For Google Calendar credentials and OAuth setup, use the original project's setup guide:

- [Google OAuth setup in jevdemon/flip2calendar](https://github.com/jevdemon/flip2calendar/blob/main/README.md#google-oauth-setup-required)
- [How OAuth works on AOSP](https://github.com/jevdemon/flip2calendar#how-oauth-works-on-aosp)

Google setup instructions in this fork are intentionally kept brief to avoid duplicating upstream documentation.

## Installation

Download the APK from the [fork releases](https://github.com/walleye001/flip2calendar/releases), then install with ADB:

```text
adb install -r app-debug.apk
```

Enable **Install from unknown sources** if required by the device.

## Build from source

Requirements:

- Android Studio or a compatible Android SDK toolchain
- Android SDK Platform 36
- JDK 17
- Android API 29 or newer on the target device

Clone this fork and build:

```text
git clone https://github.com/walleye001/flip2calendar.git
cd flip2calendar
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Google credentials are only needed for the optional Google Calendar integration.

## Project background

The original project was built for a jailbroken TCL Flip 2 running AOSP 11 and targets fully D-pad-navigable devices without Google Play Services or a WebView dependency. This fork retains that Android 10+ device direction unless noted otherwise.

For device compatibility, jailbreak guidance, screenshots, troubleshooting, and upstream architecture details, refer to the [original repository](https://github.com/jevdemon/flip2calendar).

## Contributing

Issues and pull requests for fork-specific changes should be directed to [walleye001/flip2calendar](https://github.com/walleye001/flip2calendar). Upstream bug reports and fixes may also be useful to the original repository.

## License

MIT — see [LICENSE](LICENSE). This fork preserves the original project's copyright and license notice; third-party dependency licenses apply separately.
