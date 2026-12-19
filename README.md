# flipcal2

A D-pad-friendly calendar for Android flip phones. Use Google Calendar, subscribe to read-only iCalendar feeds, or keep events on the phone without an account.

This is a maintained fork of [jevdemon/flip2calendar](https://github.com/jevdemon/flip2calendar), originally built for a jailbroken **TCL FLIP 2** running AOSP 11. The fork's iCalendar and local-calendar features are independent of upstream. Android 10 or later is required; KaiOS is not supported.

[Download an APK](https://github.com/walleye001/flipcal2/releases) · [Prerequisites](#prerequisites) · [Themes](#themes) · [Getting started](#getting-started) · [Phone controls](#phone-controls) · [Calendar sources](#calendar-sources) · [Import and export](#import-and-export)

## At a glance

![Feature previews showing day and week views, calendar sources, event editing, import and export, and themes](docs/images/feature-preview.png)

Rendered app views use sample events; appearance may vary by device and theme.

## Prerequisites

- An Android 10 (API 29) or newer device; the TCL FLIP 2 requires AOSP and was originally used jailbroken. KaiOS is not supported.
- An internet connection for iCal feeds, Google Calendar, and app updates. Device calendars work offline.
- **Optional Google Calendar:** a Google account, a web OAuth client, and a browser on the phone for Google sign-in and consent. The browser is not needed for routine sync after authorization and can be disabled if the phone allows it; enable it again if reauthorization is needed. The app does not install or disable a browser.
- To receive a Google credentials JSON file or calendar files via LocalSend, connect the phone and sending device to the same Wi-Fi.

## Themes

Make flipcal2 your own with 13 themes. Choose one under **Settings > View > Theme**. These previews are rendered app views with sample events; actual appearance may vary by device.
<details>
   <summary>See all themes in day view</summary>

![Day view previews of all 13 flipcal2 themes](docs/images/theme-previews-day.png)
</details>
<details>
<summary>See all themes in week view</summary>

![Week view previews of all 13 flipcal2 themes](docs/images/theme-previews-week.png)

</details>

## Getting started

1. Download an APK from [this fork's releases](https://github.com/walleye001/flipcal2/releases). Stable and prerelease builds are labeled on the release page.
2. Install it on a compatible Android phone. For example, with USB debugging and ADB:
   ```text
   adb install -r flipcal2-v2.0.0.apk
   ```
   Use the downloaded APK's actual filename. If installing on the phone, allow installation from the chosen source when Android asks.
3. Open flipcal2. Use **+New** to create a device event, or open **Settings > Calendars** to configure [iCal](#icalendar-feeds) or [Google Calendar](#google-calendar).
4. Choose your preferred view and theme under **Settings > View**.

An APK signed with a different key cannot update an existing installation. Back up local events before uninstalling: uninstalling or clearing app data can remove them.

## Phone controls

![Simplified TCL FLIP 2 control diagram: soft keys, D-pad and OK, star and hash](docs/images/tcl-flip-2-controls.svg)

The diagram is an original, simplified guide, not a scale drawing. For the actual handset, see the [TCL FLIP 2 product image from Tracfone](https://www.tracfone.com/content/dam/tracfone/en/images/e-commerce/phones/tcl/flip2/604x368_TCL_Flip_2_OPN_FRONT_BACK.png).

| Button | What it does |
| --- | --- |
| **D-pad** | Move the highlight through buttons, dates, events, and menus. |
| **OK / center** | Select the highlighted item. |
| **Left soft key** | Follow the bottom-left screen label. On the calendar, **+New** creates an event. |
| **Right soft key** | Follow the bottom-right screen label. On the calendar, cycle Day → Week → Month → Today/day. In Settings, it is **Back**. |
| **\*** | Return to today in the current calendar view. |
| **#** | Focus the top navigation from the calendar. |

Soft keys are contextual: for example, the event editor uses left **Back** and right **Save**. Always check the labels on the screen.

### Views and navigation

- **Day:** Select an event for its details. With the day panel or event list focused, press **left/right** to move between days.
- **Week:** Select a date and browse its events; left/right from the day panel or event list moves between days.
- **Month:** Move through the grid and press **OK** on a date to open its day.
- **Agenda view:** Open **Settings > View > Agenda view** to open the agenda or make it the default view. Configure 0–30 days of history and 1–60 days ahead.
- Use the top navigation buttons to switch views or open **Settings**. Press **\*** to return to today, or **#** to reach the top navigation.

### Themes and view settings

Choose **Settings > View > Theme** for dark and light palettes including Ice, Stormtrooper, SicEm, Ember, and Miami. Changes apply immediately. Local and iCal event markers use theme-matched colors; Google-provided calendar colors are preserved when available. Palette colors can repeat.

The View menu also groups agenda options and independent Google and iCal visibility settings. Hiding a source in the view does **not** disable its sync or notifications.

## Calendar sources

| Source | Create and edit on the phone? | Sync |
| --- | --- | --- |
| [iCalendar feed](#icalendar-feeds) | No; feeds are read-only | Periodic or manual refresh |
| [Google Calendar](#google-calendar) | Yes, for writable calendars | Manual and periodic Google Calendar API refresh |
| [Device calendar](#device-calendars) | Yes | Stored locally; export to transfer |

### iCalendar feeds

Use an iCal subscription URL from your calendar provider; no Google account or Google services are needed.

1. Open **Settings > Calendars > Manage feeds**.
2. Choose **Add > iCal feed**, enter the feed URL and, optionally, a name.
3. Select the iCal row for on/off and edit/delete actions, or **Sync** to refresh enabled feeds.
4. Set the background refresh interval between 15 minutes and 24 hours, or turn automatic checks off.

![iCal setup: open Manage feeds, choose Add and iCal feed, then enter the URL and save](docs/images/guide-ical.png)

To make a long URL easier to enter, text it to your phone and copy it if your phone supports copying, or use a smartphone-to-text-field app supported by your phone. You can also type the link as you only have to do it once.

`http://`, `https://`, `webcal://`, and `webcals://` URLs are supported; `webcal` and `webcals` are normalized to HTTPS. Feed status reports invalid URLs, network/HTTP errors, invalid responses, and parsing failures. Cached events remain available after a failed refresh, and the next scheduled check retries it.

Android schedules background checks, so battery and network restrictions can delay them. The schedule persists across reboots; open the updated app once after installation to enable checks for existing feeds.

Feeds are **read-only**: changes made on the phone do not write back to the provider. To add events to a shared iCloud/iCal calendar, use the [iCal workaround](#ical-workaround-for-shared-calendars). The parser supports timed and all-day events, IANA/fixed-offset/UTC time zones, and daily, weekly, monthly, and yearly recurrence expansion.

### Google Calendar

Google is optional; the app communicates with the Calendar REST API without Google Play Services. To connect an account, open **Settings > Calendars > Google > Google setup** and follow the setup flow.

![Google setup: open Google settings, choose setup, and save credentials before browser sign-in](docs/images/guide-google.png)

For credentials and authorization details, see:

- [Google OAuth setup](https://github.com/jevdemon/flip2calendar/blob/main/README.md#google-oauth-setup-required)
- [How OAuth works on AOSP](https://github.com/jevdemon/flip2calendar#how-oauth-works-on-aosp)

In Google setup, choose **Receive JSON via LocalSend** to receive the downloaded web OAuth credentials file from a device on the same Wi-Fi. Accept the sender on the phone; the client ID and secret populate the fields. Review them and choose **Save and Continue** when ready. Receiving the file does not itself save credentials or start sign-in. The authorized redirect URI must exactly match the app's `http://localhost` (without a trailing slash).

Saving credentials opens a browser for Google sign-in. If no browser is available, install or enable one, then return to **Google setup** and save the credentials again. Once connected, routine synchronization and token refresh do not require a browser; if your phone permits it, you can disable the browser afterward and re-enable it if Google asks you to sign in again. Do not clear app data or uninstall to retry; that can remove local events.

Google's [limited-input device flow](https://developers.google.com/identity/protocols/oauth2/limited-input-device#allowedscopes) does not include Calendar scopes, so a browser-free device-code sign-in is not available for this integration. The app does not install or disable a browser for you. The existing Google setup uses a web OAuth client and localhost redirect; it has not been verified on every device or account and may require different credentials or future changes to meet Google's current Android guidance.

Create and edit events in calendars where your account has write access. Google event reminders use event overrides or calendar defaults; Google calendar colors are retained when provided. Manage display visibility under **Settings > View > Google Calendar**.

Under **Settings > Calendars > Manage feeds**, select **Google account** to expand its rows. Select **Account settings** to turn Google sync on or off, open setup, or forget locally stored credentials; select an individual Google calendar row to enable or disable it. Select **Google account** again to collapse the group. Forgetting credentials does not revoke access in your Google account. The **Sync** button refreshes enabled Google calendars and iCal feeds; **Settings > Calendars > Auto-sync** schedules both. Android may delay background checks. Google caches a window from 30 days ago to 60 days ahead; other dates are fetched when viewed.

### Device calendars

The built-in Device calendar works offline, without an account. Open **Settings > Calendars > Manage feeds** and choose **Add > Device calendar** to create one; select a device calendar row to rename or export it, or delete an added calendar and its events.

Use **+New**, choose a device calendar, enter event details, and press **Save**. Local events support reminders, emoji tags, and weekly, monthly, or yearly recurrence. A single recurring occurrence can be edited or deleted without changing the others. Timed device events use floating local time.

![Create a device event: press New, enter details, and press Save](docs/images/guide-local-events.png)

Device calendars live in the app on this phone: they do not automatically sync. **Uninstalling or clearing app data can remove them.** Export important events before doing either. A live subscription link for a device calendar is not included.

## Notifications and reminders

Open **Settings > Calendars > Notifications > Feed alerts** to control alerts for individual iCal feeds. Feed alerts are on by default:

- Supported event `VALARM` triggers take precedence. Without one, timed events alert 10 minutes before, and all-day events at 6 PM the previous day.
- Relative start/end triggers, absolute date-time triggers, and repeated alarms are supported. Unsupported triggers are logged and do not receive a default alert.
- Feed alarms are scheduled from cached events up to 60 days ahead and restored after reboot. Refresh the feed or open the app to schedule later events, especially if automatic sync is off.
- After a refresh, newly added feed event IDs can generate a notification when the app is not visible and feed alerts are enabled. The first successful refresh establishes a baseline without notifying; edits to existing events do not count as new events. This notification applies to iCal feeds, not Google Calendar.

Google popup reminders are refreshed when the app loads or an event is saved and need network access. On Android 15 and later, open the app after reboot to restore them. After upgrading from an earlier version, reboot and reopen the app to clear Google reminders scheduled by the old version.

Android notification and exact-alarm permissions, battery restrictions, and device settings can affect delivery. Reminders may arrive late when exact alarms are unavailable.

## Import and export

**Settings > Import / Export** contains file and LocalSend import options, export guidance, and the iCal workaround. You can also export an individual event from its details or a whole device calendar from its calendar menu.

### Send an event or calendar

To copy events into a writable Google calendar, select an event and choose **Share > Export to Google**. When editing a device event, **Share saved event** shares the last saved version, not unsaved edits. For several device events, open **Settings > Calendars > Manage feeds**, select a device calendar, choose **Export to Google**, and select events. Choose a destination and confirm. After all copies are accepted, you can keep or delete the device originals; check Google before deleting them. Originals are always kept after an incomplete transfer, so check Google before retrying to avoid duplicates. Local recurring events can be copied and removed as a series or an occurrence; remote recurring events are copied as individual occurrences and their originals are kept. Some remote reminders may not be available for copying.

1. Select an event and choose **Share > Export .ics**, or open **Settings > Calendars > Manage feeds** and choose a device calendar's export option.
2. For a recurring local event, choose a single occurrence or the whole series. Emoji tags appear before exported event titles.
3. Choose LocalSend, save a file, or try a compatible sharing app.
4. Verify the file arrives and can be imported before removing local events. Saving or a successful transfer can offer a deletion prompt; the app never deletes the events automatically. Canceling or an unconfirmed share keeps them.

**Share file with more apps** may offer messaging or Bluetooth apps that accept attachments; availability and delivery depend on the app and carrier. **Share calendar text** and **Text message** send calendar contents as text, not an `.ics` attachment; long calendars may require many messages. To send a file instead, save it and attach it in a compatible app. Android Bluetooth file transfer may work with Android devices, but iPhone AirDrop is not ordinary Android Bluetooth file transfer.

### LocalSend

Sending and receiving are built into flipcal2; **no additional APK is needed on the flip phone**. Install and open [LocalSend](https://localsend.org/) on the other device, such as an iPhone, and connect both devices to the same Wi-Fi.

1. On the flip phone, export an event or device calendar and choose **LocalSend**.
2. Start searching on the phone. On the receiver, open LocalSend's **Send** tab and tap refresh to help discovery. Alternatively, enter the receiver's IPv4 address and port (default `53317`) shown in its LocalSend receive information.
3. Check the recipient, accept the transfer on the receiving device, and import the received `.ics` file in a compatible calendar app. Confirm that the event appears in the intended calendar.
4. Only then decide whether to confirm the optional removal of the local events.

Only encrypted LocalSend receivers are supported. Discovery is unauthenticated: check the receiver's name and IP before sending private information, especially on shared networks. The receiver certificate is pinned for the transfer, but initial discovery does not prove device identity. Networks can block discovery or connections; manual IP entry can help when multicast is blocked. Canceled, rejected, or failed transfers keep local events.

### iCal workaround for shared calendars

iCal subscriptions are **read-only**: flipcal2 cannot write an event back through an iCal feed. For example, suppose you subscribe to a shared iPhone/iCloud calendar and take your flip phone out as a companion while your iPhone stays behind. You can save an event on the flip phone, then transfer it to your iPhone when the phones are together again.

![iCal workaround steps 1 to 3: save a local event, reconnect the phones to the same Wi-Fi, and export the event as an iCalendar file](docs/images/guide-ical-workaround-1.png)

1. **While away:** On the flip phone, press **+New**, choose a **device calendar**, and save the event. It is stored locally, even offline; it has not yet been added to the shared calendar.
2. **When together again:** Connect both phones to the same Wi-Fi. Install and open [LocalSend](https://localsend.org/) on the iPhone; flipcal2 already includes LocalSend on the flip phone.
3. **Export:** On the flip phone, select the saved event and choose **Share > Export .ics**. For a recurring event, choose an occurrence or the whole series.

![iCal workaround steps 4 to 6: send to the iPhone, import into a shared calendar, then verify before removing the local event](docs/images/guide-ical-workaround-2.png)

4. **Transfer:** Choose **LocalSend**, find the iPhone or enter its IP, verify the receiver, and accept the file on the iPhone. If discovery fails, open LocalSend's **Send** tab on the iPhone and tap refresh during the search.
5. **Import:** Open the received `.ics` on the iPhone and use a compatible calendar app to import it into the intended **writable shared calendar**. Import and calendar selection depend on the receiving app and provider; receiving a file alone does not add the event.
6. **Verify, then remove:** After the file is sent, flipcal2 offers **Keep** or **Delete** for the exported local event. Leave that prompt open while you confirm the event was imported into the shared calendar and synced. Only then choose **Delete** to remove the local event and avoid a duplicate. If you cannot verify it yet, choose **Keep**; you can delete the local event later from its **Edit** screen.

The deletion removes the event stored in flipcal2, not the `.ics` file on the iPhone. After the provider publishes the updated calendar, refresh the subscribed feed on the flip phone; the event appears there only if that feed includes it. This workaround is for read-only iCal feeds, not writable Google calendars.

### Import an `.ics` file

1. Open **Settings > Import / Export**.
2. Choose **Import from file** and select an `.ics` file with the device's file manager, or choose **Receive via LocalSend** and keep the receive screen open for the transfer.
3. Pick a device calendar and confirm the import.

![Receive via LocalSend: open Import / Export, select Receive via LocalSend and a device calendar, then accept the sender and confirm the import](docs/images/guide-localsend.png)

Imports create local copies; importing the same file twice creates duplicates. Unsupported recurrence rules, multi-day events, and other unsupported timing details are rejected rather than silently converted. LocalSend devices must be on the same local network; accept transfers only from devices you trust.

## App updates

Open **Settings > Updates > Check for updates** for stable releases, or hold the control to check for beta releases. View the current version's notes with **Installed changelog**. When an update is available, choose **Update changelog** or use the left soft key for its notes.

Release notes require internet access. Beta checks only offer newer, versioned prereleases. Android still requires confirmation and permission to install APKs; replacing an APK under an unchanged tag is not detected. Older v1.5-beta installations must first install a newer APK manually because their built-in updater is disabled.

## Build from source

Requirements: JDK 17, Android Studio or a compatible Android SDK toolchain, Android SDK Platform 36, and an Android API 29+ target device. Google credentials are only needed for the optional Google integration.

```text
git clone https://github.com/walleye001/flipcal2.git
cd flipcal2
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

On Windows, use `gradlew.bat assembleDebug` instead. For device compatibility, jailbreak guidance, troubleshooting, and upstream architecture, see the [original project](https://github.com/jevdemon/flip2calendar).

## Contributing and license

Please direct fork-specific issues and pull requests to [walleye001/flipcal2](https://github.com/walleye001/flipcal2). Upstream bug reports and fixes may also be useful to the original project.

MIT — see [LICENSE](LICENSE). This fork preserves the original project's copyright and license notice; third-party dependency licenses apply separately.
