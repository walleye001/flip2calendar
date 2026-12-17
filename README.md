# flip2calendar-revised

This is a maintained fork of [jevdemon/flip2calendar](https://github.com/jevdemon/flip2calendar), hosted at [IanKaczynski/flip2calendar](https://github.com/IanKaczynski/flip2calendar).
The remote iCalendar changes described below are independent modifications and are not part of the upstream project's official release.

## Fork-specific functionality

- Subscribe to read-only remote iCalendar feeds without Google credentials or Google services.
- Supports `http://`, `https://`, `webcal://`, and `webcals://` feed URLs.
- Add, remove, and manually refresh feeds.
- Cached feed events remain available if a later refresh fails.
- Remote events are displayed in the existing calendar and marked read-only.
- Basic timed/all-day parsing, IANA/fixed-offset/UTC time zones, and daily/weekly/monthly/yearly recurrence expansion are supported.
- Google Calendar remains available as an optional integration.

Current fork releases: [IanKaczynski/flip2calendar releases](https://github.com/IanKaczynski/flip2calendar/releases)

## Remote iCalendar feeds

1. Open **Feeds** from the main screen or source/setup screen.
2. Enter an optional calendar name and feed URL.
3. Add or refresh the feed.

`webcal://` and `webcals://` URLs are normalized to HTTPS. Invalid URLs, unsupported schemes, network/HTTP failures, invalid iCalendar responses, and parser failures are reported in the feed status area.

The app's original Google/Android behavior remains available; see the [upstream README](https://github.com/jevdemon/flip2calendar#readme) for general usage and device guidance.

## Google Calendar setup

Google OAuth is optional for this fork. Remote iCalendar feeds do not require a Google account or Google services.

For Google Calendar credentials and OAuth setup, use the original project's setup guide:

- [Google OAuth setup in jevdemon/flip2calendar](https://github.com/jevdemon/flip2calendar/blob/main/README.md#google-oauth-setup-required)
- [How OAuth works on AOSP](https://github.com/jevdemon/flip2calendar#how-oauth-works-on-aosp)

Google setup instructions in this fork are intentionally kept brief to avoid duplicating upstream documentation.

## Installation

Download a test APK from the [fork releases](https://github.com/IanKaczynski/flip2calendar/releases), then install with ADB:

```text
adb install -r flip2calendar-revised-v1.3-debug.apk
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
git clone https://github.com/IanKaczynski/flip2calendar.git
cd flip2calendar
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Google credentials are only needed for the optional Google Calendar integration.

## Project background

The original project was built for a jailbroken TCL Flip 2 running AOSP 11 and targets fully D-pad-navigable devices without Google Play Services or a WebView dependency. This fork retains that Android 10+ device direction unless noted otherwise.

For device compatibility, jailbreak guidance, screenshots, troubleshooting, and upstream architecture details, refer to the [original repository](https://github.com/jevdemon/flip2calendar).

## Contributing

Issues and pull requests for fork-specific changes should be directed to [IanKaczynski/flip2calendar](https://github.com/IanKaczynski/flip2calendar). Upstream bug reports and fixes may also be useful to the original repository.

## License

MIT — see [LICENSE](LICENSE). This fork preserves the original project's copyright and license notice; third-party dependency licenses apply separately.
