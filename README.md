# دخل (Dakhl)

A native Android personal finance tracker for Persian speakers, built with Kotlin, Jetpack Compose, and Room. **Dakhl** tracks expenses and income automatically from Iranian bank SMS alerts, organizes your cashflow by Jalali (Solar Hijri) months, and keeps all data strictly on your device.

**Landing Page:** https://erfuun.github.io/dakhl/

<p align="center">
  <img src="docs/assets/app-home.png" alt="Dakhl Home Screen" width="280" />
  &nbsp;&nbsp;&nbsp;
  <img src="docs/assets/app-splash.png" alt="Dakhl Splash Screen" width="280" />
</p>

## Features

- **Automatic Iranian Bank SMS Tracking**
  - Listens for incoming bank SMS alerts (`BankSmsReceiver`) and optionally scans the last 30 days of your inbox (`SmsInboxScanner`).
  - Parses Rial and Toman amounts across major Iranian banks (Mellat, Melli, BluBank, Saman, Pasargad, Tejarat, Saderat, Sepah, Ayandeh, Keshavarzi, Shahr, Refah, and more).
  - Ignores OTP/verification codes and remaining balance (`مانده` / `موجودی`) lines.
  - Deduplicates imported messages with a unique SHA-256 `smsHash` index in Room.
- **Persian (RTL) & Jalali Calendar**
  - Groups monthly totals, expense breakdowns, and transactions by Solar Hijri months (`فروردین` through `اسفند`).
  - One-tap toggle between **تومان** (Toman) and **ریال** (Rial), stored internally in Rial with zero rounding loss.
  - Accepts Persian, Arabic, and Latin digits on input.
- **Smart & Custom Categories**
  - Ships with everyday Persian expense and income categories including **اینترنت و موبایل** and **هوش مصنوعی و اشتراک‌ها**.
  - Add custom categories with icon and color choices, with deletion protection for categories linked to transactions.
- **Apple-Inspired UI & Estedad Typography**
  - Clean light and dark palettes inspired by Apple's Human Interface Guidelines (`#F2F2F7` / `#000000` grouped surfaces, hairline dividers, iOS segmented controls, and modal sheets).
  - Bundled with the open-source **Estedad** Persian font family.
- **100% Local & Private**
  - All database storage and SMS parsing happen on-device using Room/SQLite. No backend, no accounts, and no telemetry.

## Tech Stack

- **Language:** Kotlin 2.3
- **UI:** Jetpack Compose, Material 3, Navigation 3, AndroidX SplashScreen
- **Persistence:** Room + KSP
- **Tests:** JUnit 4 + Kotlin Coroutines Test

## Build & Test

```bash
# Run unit tests (Jalali calendar, Persian formatting, SMS parser, ViewModel)
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug
```

## License

[MIT](LICENSE)
