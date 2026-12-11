# Hisab: Income & Expense Tracker for Android

A private, offline-first money tracker built with **Kotlin and Jetpack Compose**. Hisab keeps every transaction on the phone and only goes online when Google Drive sync is turned on. It is built around how people in Bangladesh handle money: Cash, Bank, bKash and Nagad, amounts in Taka, and work paid by the unit (tons, hours, trips).

![Kotlin](https://img.shields.io/badge/Kotlin-2.1-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack_Compose-Material_3-4285F4?logo=jetpackcompose&logoColor=white)
![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Tests](https://img.shields.io/badge/unit_tests-62_passing-2E7D32)

<p align="center">
  <img src="docs/screenshots/home.png" width="19%" alt="Home screen with net balance and payment methods" />
  <img src="docs/screenshots/transactions.png" width="19%" alt="All transactions grouped by day" />
  <img src="docs/screenshots/calendar.png" width="19%" alt="Monthly calendar with daily totals" />
  <img src="docs/screenshots/reports.png" width="19%" alt="Reports with expense breakdown chart" />
  <img src="docs/screenshots/new-transaction.png" width="19%" alt="New transaction with quantity × rate and calculator" />
</p>

**[Download the APK](../../releases/latest)** · Android 8.0 or newer

## Features

- **Income, expense and transfer entries**, with optional **quantity × rate** (2.5 tons × ৳8,400) and a built-in calculator
- **One date filter everywhere:** daily, weekly, monthly, yearly, all time or a custom range
- **Payment methods** (Cash, Bank, bKash, Nagad, …) with statements, opening balance and running balance
- **Reports:** category breakdown chart, trends, monthly budgets, and a calendar with daily totals
- **Exports:** PDF, Excel (.xlsx) and CSV statements, or share straight to WhatsApp, Gmail or Drive
- **Google Drive sync** between phones, plus automatic daily backups that are kept for 30 days
- **Recently deleted:** swipe to delete, restore within 30 days
- Light and dark themes with accent colors, Taka by default, 16 currencies

## Tech stack

| Layer | Tools |
|---|---|
| UI | Jetpack Compose, Material 3, Navigation Compose |
| Data | Room (SQLite) with versioned migrations, DataStore for settings |
| Background work | WorkManager (periodic Drive sync) |
| Sync & backup | Google Drive REST API v3, Google Play services sign-in, kotlinx.serialization |
| Exports | Android `PdfDocument` for PDF, a hand-written .xlsx writer (no third-party library), CSV |
| Testing | JUnit (62 unit tests), instrumented tests on a real database |

About 8,900 lines of Kotlin. Release builds are minified and resource-shrunk with R8.

## Engineering highlights

- **Money is stored as whole paisa** (`Long`; ৳12.50 is stored as `1250`), so totals never pick up floating-point rounding errors.
- **One source of truth for dates.** `DateFilter.filterTransactionsByRange()` drives Home, Transactions, Reports and every export, so the numbers always agree from screen to screen.
- **Conflict-free sync between phones** (`data/sync/SyncMerge.kt`). Every record has a stable ID shared across devices and a last-changed time. New items on either phone are kept, the newer edit wins, and *tombstones* stop a permanently deleted item from coming back from another phone.
- **Least-privilege Drive access.** The app requests only the `drive.file` scope, so it can see the files it creates and nothing else in the user's Drive.
- **Excel without a library.** An .xlsx file is a zip of XML documents; `backup/XlsxWriter.kt` writes fonts, fills, borders, merged cells and number formats directly.
- **Safe schema changes.** The Room database is at version 4, and each change ships with a migration, so existing users keep their data.

## Project structure

```
app/src/main/java/com/hisab/app/
├── data/          Room database (entities, DAOs), repository, settings, default data
│   └── sync/      Merge logic for syncing between phones
├── domain/        Pure Kotlin: money, dates, ledger, reports, calculator (unit-tested)
├── backup/        JSON backup, CSV / Excel / PDF exporters
│   └── drive/     Google Drive sign-in, upload, sync worker
└── ui/
    ├── theme/       Colors, typography, light/dark theme
    ├── components/  Cards, pickers, charts, calculator pad
    └── screens/     Home, Calendar, Reports, Transactions, Budgets, Search, Settings…
```

## Build and run

**Requirements:** JDK 17 and the Android SDK (API 35). Android Studio provides both.

```bash
git clone https://github.com/yeanur-ys/hisab-expense-tracker.git
cd hisab-expense-tracker
./gradlew assembleDebug       # app/build/outputs/apk/debug/app-debug.apk
./gradlew test                # 62 unit tests
```

Or open the folder in Android Studio and press **Run**. Debug builds install as `com.hisab.app.debug`, next to the release app, so testing never touches real data.

On macOS, `./setup.sh` installs Java 17 and the Android SDK with Homebrew, creates a signing key, runs the tests and builds a release APK.

### Release signing

Release builds read the signing key from a `keystore.properties` file:

```properties
storeFile=hisab-release.jks
storePassword=…
keyAlias=hisab
keyPassword=…
```

Both `keystore.properties` and `*.jks` are git-ignored. Without them, the release build falls back to the debug key.

## How the numbers work

- **Total = Quantity × Rate.** Quantity defaults to 1, so a flat amount is just the rate. Quantity allows 3 decimals (12.375 tons); the total is rounded to the paisa.
- **Weekly ranges** start on the day chosen in Settings (any of the 7 days).
- **A payment method's balance** is the balance at the end of the selected range. Its statement shows opening balance, money in, money out and closing balance.
- **Net balance** is income minus expense. Transfers move money between your own accounts, so they count as neither.

### Export format

Every export (PDF, Excel or CSV) is the same statement: a header with the date range and the payment method or category, then a table of **Date · Account · Category · Notes · Received · Paid · Balance**. It starts with a *Previous Balance* row and ends with totals. Notes show the working, for example "120 × 850 = 1,02,000". The layout is in `backup/PdfExporter.kt`, and the numbers come from `domain/Ledger.kt`.

## Google Drive sync setup

Drive sync needs a one-time OAuth setup in Google Cloud. The app itself contains no client ID or secret; Google recognises it by its package name and signing-key fingerprint.

1. In the [Google Cloud Console](https://console.cloud.google.com/), create a project and enable the **Google Drive API**.
2. Under **OAuth consent screen**, choose *External*, then add your Gmail address as a test user.
3. Under **Credentials**, create an **OAuth client ID** of type *Android* with package name `com.hisab.app` and your key's SHA-1:
   ```bash
   keytool -list -v -keystore hisab-release.jks -alias hisab | grep SHA1
   ```
4. In the app, open **Settings → Google Drive sync & backup → Connect Google account**.

Debug builds (`com.hisab.app.debug`) need a second Android client created with the debug key's SHA-1.

## Tests

```bash
./gradlew test                          # unit tests
./gradlew connectedDebugAndroidTest     # needs an emulator or a connected phone
```

The unit tests cover the export statement and running balances, Excel and CSV layouts, Drive request and response handling, money formatting and parsing, quantity × rate, the calculator, every date-range mode (including all 7 week starts), reports, budgets, backup round-trips (including backups from older versions) and sync merging between phones. The instrumented `SyncDbCheck` test runs two real databases as two phones, and `PdfLayoutCheck` renders a real PDF and Excel export.

## Author

**MD. Yeanur Islam** · [GitHub](https://github.com/yeanur-ys) · [LinkedIn](https://linkedin.com/in/yeanur-ys)
