# Contributing to Dakhl

Contributions are welcome. Keep pull requests focused on one feature or bug fix, and open or comment on an issue before starting large changes so we can agree on scope and UI placement.

## Branches and commits

- Branch from `main` using `<type>/<short-slug>` (for example, `feat/quick-note-notification`, `fix/otp-parser`, `docs/contributing-guide`).
- Use Conventional Commits for commit messages and PR titles: `<type>: <short imperative summary>` (`feat`, `fix`, `refactor`, `docs`, `test`, `chore`).
- Link the related issue in your PR description using `Refs #<id>` or `Closes #<id>`.

## Local setup and required checks

Dakhl targets Android (`minSdk = 26`, `compileSdk = 37`) and builds on JDK 21 in CI.

Run the full CI check locally before opening a PR:

```bash
./gradlew testDebugUnitTest assembleDebug assembleRelease --no-daemon
```

`assembleRelease` runs R8 minification and resource shrinking, so running it locally catches ProGuard or reflection issues before CI does.

## Architecture and coding guidelines

### Privacy and permissions

- Keep all financial data strictly on-device. Do not add cloud sync, accounts, or telemetry.
- Keep `android:allowBackup="false"` in `AndroidManifest.xml`.
- Keep network usage isolated. Today only `AppUpdater` uses `INTERNET` and `REQUEST_INSTALL_PACKAGES`. Features that introduce new permissions (such as `POST_NOTIFICATIONS`) must be opt-in and degrade cleanly when denied.

### UI, RTL, and settings placement

- Reuse the shared surfaces and controls in `app/src/main/kotlin/com/hesab/app/ui/components/AppleComponents.kt` along with the theme tokens in `app/src/main/kotlin/com/hesab/app/ui/theme/`.
- Write all user-facing strings in natural Persian (RTL) and verify both light and dark themes.
- Auto-tracking and app-level toggles live in `app/src/main/kotlin/com/hesab/app/ui/home/AutoTrackSheet.kt`. Place new tracking or notification switches there unless a dedicated settings screen is agreed on in an issue.

### Room database migrations

- `app/src/main/kotlin/com/hesab/app/data/local/HesabDatabase.kt` uses explicit `Migration(from, to)` objects and never uses destructive fallback.
- Any schema change must increment the database version, provide a tested `Migration`, and preserve existing user records.

### Bank and wallet SMS/notification parsing

- Add bank, wallet, or BNPL patterns in `app/src/main/kotlin/com/hesab/app/sms/BankSmsParser.kt` (and sender rules in `SmsSenderFilter.kt` when needed).
- Store all monetary values internally in Rial.
- Add unit tests in `app/src/test/kotlin/com/hesab/app/sms/BankSmsParserTest.kt` covering:
  - Sample expense and income messages (with anonymized amounts/card numbers)
  - Persian, Arabic, and Latin digits
  - Ignoring remaining balance (`مانده` / `موجودی`) lines
  - Rejecting OTP and verification codes

### Testing

- Add unit tests under `app/src/test/kotlin/com/hesab/app/` for new parsing logic, data/repository changes, analytics, and ViewModel behavior.
- Match the existing Kotlin formatting and style in neighboring files.
