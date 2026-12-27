# Drink Tracker

Offline-first Android drink and overnight recovery tracker with Health Connect sync, built with Kotlin, Jetpack Compose, and Material 3.

## Features
- Fast drink logging with custom templates, reminders, history breakdown, and a home-screen counter widget.
- Writes alcohol consumption records to **Health Connect** (Android 17+) and reads overnight recovery metrics (HRV, resting HR, sleep) with single-source prioritization.
- Daily auto-backup and JSON import/export via Android's Storage Access Framework.
- Built-in **Feedback & Support** in Settings with sanitized local crash logs (stack traces only—never exception messages or personal data).

## Privacy
- **100% offline** — no accounts, no analytics, no ad SDKs, and no `INTERNET` permission.
- Privacy Policy: https://wcg90.github.io/privacy/drink-tracker.html

## Downloads & Releases
Signed APK and AAB builds are published via GitHub Actions on the [Releases](https://github.com/wcg90/drink-tracker/releases) page.

## Feedback & Support
- Bug reports & feature requests: [GitHub Issues](https://github.com/wcg90/drink-tracker/issues/new/choose)
- Email: `gentry.will+apps@gmail.com`

## Building & Testing
```bash
./gradlew testDebugUnitTest
```

## License
Licensed under the [GNU General Public License v3.0](LICENSE).
