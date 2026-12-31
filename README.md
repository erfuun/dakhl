# Dakhl (دخل)

A native Android personal finance tracker for Persian speakers, built with Kotlin, Jetpack Compose, and Room. **Dakhl** tracks expenses and income automatically from Iranian bank SMS and banking app notifications, provides monthly analytics and next-month cashflow predictions, organizes everything by Jalali (Solar Hijri) months, and keeps all data strictly on your device.

**Landing Page:** https://erfuun.github.io/dakhl/  
**Latest Release (APK):** https://github.com/erfuun/dakhl/releases/latest

<p align="center">
  <img src="docs/assets/app-home.png" alt="Dakhl Home Screen" width="280" />
  &nbsp;&nbsp;&nbsp;
  <img src="docs/assets/app-splash.png" alt="Dakhl Splash Screen" width="280" />
</p>

## Features

- **Automatic Iranian Bank Tracking (SMS + Notifications + Paste)**
  - Supports incoming bank SMS (`BankSmsReceiver`), 30-day inbox scanning (`SmsInboxScanner`), banking app & SMS push notifications (`BankNotificationListenerService`), and zero-permission quick paste parsing.
  - 4-tier Iranian bank detector covering 30+ banks and neobanks (Mellat, Melli, BluBank, Saman, Pasargad, Tejarat, Saderat, Sepah, Ayandeh, Keshavarzi, Shahr, Refah, Mehr Iran, Resalat, Wepod, and more) via explicit names, numeric short codes, Shaparak 6/8-digit card BIN prefixes, and word-bounded Persian keywords.
  - Preserves exact transaction timestamps (`HH:mm`), stores the detected bank name in a dedicated field, ignores OTP/verification codes and balance (`مانده` / `موجودی`) lines, and deduplicates via a unique SHA-256 `smsHash` index in Room.
- **Monthly Dashboard, Analysis & Next-Month Forecast**
  - Dedicated `AnalyticsScreen` with two focused tabs: **تحلیل ماه** (Current Month Analysis) and **پیش‌بینی ماه بعد** (Next-Month Forecast).
  - Current-month KPIs: balance, savings rate, daily average expense, projected month-end spend, largest expense, month-over-month deltas, custom Compose `Canvas` category donut chart, daily spending bar chart, and Persian insights.
  - Next-month prediction powered by `MonthlyAnalyticsEngine`: linearly weighted moving average over up to 6 active months with damped trend adjustment, run-rate scaling for in-progress months, confidence badges (`LOW` / `MEDIUM` / `HIGH`), 6-month trend + forecast chart, and per-category budget trends.
- **Dynamic Categories (Add, Edit & Delete)**
  - Starter Persian expense and income categories (including **اینترنت و موبایل** and **هوش مصنوعی و اشتراک‌ها**) are seeded once on first launch.
  - Every category can be added, edited (name, icon, color), or deleted with confirmation and guards against deleting categories with linked transactions or the last remaining category of a type.
- **Persian (RTL), Jalali Calendar & Transaction Details**
  - Groups monthly totals, breakdowns, and transactions by Solar Hijri months (`فروردین` through `اسفند`).
  - Displays and edits transaction date, time (`ساعت تراکنش`), and bank name (`بانک`) in both the list and detail sheet.
  - One-tap toggle between **تومان** (Toman) and **ریال** (Rial), stored internally in Rial with zero rounding loss, accepting Persian, Arabic, and Latin digits.
- **In-App Updates & Signed Release Builds**
  - Checks GitHub Releases (`AppUpdater`) for new versions with in-app download and install support.
  - Builds R8-minified, resource-shrunk, persistently signed release APKs via GitHub Actions.
- **Minimal Identity, Apple-Inspired UI & Local Privacy**
  - Clean English launcher name (`Dakhl`) with a minimal obsidian-and-mint geometric `D` adaptive/monochrome icon and matching splash logo.
  - Light and dark Apple HIG-inspired surfaces bundled with the open-source **Estedad** Persian font family.
  - 100% on-device Room/SQLite storage (`allowBackup="false"`, HTTPS-only `network_security_config`). No backend, no accounts, and no telemetry.

## Tech Stack

- **Language:** Kotlin 2.3
- **UI:** Jetpack Compose, Material 3, Navigation 3, AndroidX SplashScreen
- **Persistence:** Room + KSP (with non-destructive migrations)
- **Tests:** JUnit 4 + Kotlin Coroutines Test

## Build & Test

```bash
# Run unit tests (Jalali calendar, Persian formatting, SMS parser, analytics engine, repository, ViewModel)
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug

# Build R8-minified release APK
./gradlew assembleRelease
```

## License

[MIT](LICENSE)

Third-party bundled components (TinyASR under Apache-2.0 and Silero VAD under MIT) are documented in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
