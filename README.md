# LedgerInk — 100% Offline Automated UPI & Bank Expense Tracker for Android

![Platform](https://img.shields.io/badge/Platform-Android%20(API%2024%2B)-3A2E2B?style=flat-square)
![Language](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-8A6D5A?style=flat-square)
![Privacy](https://img.shields.io/badge/Network%20Access-ZERO%20(100%25%20Offline)-5E7A65?style=flat-square)
![Database](https://img.shields.io/badge/Storage-Room%20SQLite-BDA890?style=flat-square)

**LedgerInk** is a privacy-first, 100% offline personal expense tracker for Android that automatically captures real-time spending from Indian UPI and banking notifications, merges duplicate UPI + bank/SMS alerts within a 90-second window, learns merchant categories with 1-tap memory, and visualizes cashflow through an interactive Horizontal Flow Tree Diagram, Vico line charts, and a 7×4 spending rhythm matrix.

---

## ✨ Key Highlights

### 1. Verifiable Zero-Network Privacy
- **Zero Internet Permission**: `android.permission.INTERNET` and `android.permission.ACCESS_NETWORK_STATE` are explicitly stripped from `AndroidManifest.xml` using `tools:node="remove"`.
- **100% Local SQLite Storage**: Powered by Android Jetpack **Room** and **DataStore**. No cloud servers, no account sign-up, no analytics SDKs, and no telemetry.
- **No `READ_SMS` Permission Required**: Captures bank and credit card alerts exclusively through notification banners when optional *Bank SMS Banner Mode* is enabled.

### 2. Strict In-Memory Package Allowlist & OTP Safety Gate
- **O(1) Pre-Filter**: Non-allowlisted packages (WhatsApp, Telegram, Gmail, Instagram, etc.) are dropped on line 1 of `onNotificationPosted` **before** reading notification extras.
- **Allowlisted UPI Apps**: Google Pay, PhonePe, Paytm, CRED, BHIM, Amazon Pay, Super.money, Navi, Tata Neu.
- **Allowlisted Banking Apps**: HDFC Bank, ICICI iMobile, Axis Mobile, SBI YONO / SBI Pay.
- **Alphanumeric Bank SMS Gate**: Only DLT alphanumeric bank headers (e.g., `AD-HDFCBK`, `VM-ICICIB`, `JX-SBIUPI`) are parsed; 10-digit mobile numbers and personal contacts are rejected.
- **OTP & Redaction Blocker**: Immediately discards Android 15/16 redacted notifications (`"sensitive notification content hidden"`) and any alert containing `OTP`, `verification code`, `CVV`, `PIN`, `pre-approved`, `offer`, `collect request`, or `failed`.

### 3. 90-Second Smart Deduplication Engine
When you pay via UPI, both your UPI app (e.g., Google Pay) and your bank/SMS (e.g., HDFC Bank) often fire notifications seconds apart for the exact same amount.
- LedgerInk detects matching debit amounts within a **90-second window** and merges them into **one** transaction.
- **Smart Field Enrichment**: Retains the cleaner **Merchant/Payee Name** from the UPI app notification and attaches the **Account/Card Last 4 Digits (`••1234`)** from the bank/SMS alert.

### 4. Interactive Visual Analytics & Warm Cashmere Aesthetic
- **Horizontal Flow Tree Diagram**: Custom Jetpack Compose Canvas diagram with spring-animated cubic Bézier curves and flowing motion particles branching from total spend into categories and payment modes.
- **Interactive Line Charts (Vico)**: Switch between *Daily Spend Trend* (14D, 30D, This Month) and *Cumulative Pace (This Month vs. Last Month)*.
- **7×4 Spending Rhythm Heatmap**: Visualizes spending intensity across days of the week (`Mon–Sun`) and times of day (`Morning`, `Afternoon`, `Evening`, `Night`).
- **1-Tap Merchant Memory**: Recategorizing any transaction offers a 1-tap prompt to retroactively update all past transactions from that merchant and remember the rule for future alerts.
- **Financial & Security Utilities**: Monthly overall and per-category budgets, local CSV & JSON export via Android's native Share Sheet (`FileProvider`), and `BiometricPrompt` app lock.

---

## 🏗️ Architecture & Tech Stack

- **UI & Design System**: Jetpack Compose (Material 3), custom Canvas motion graphics, Cashmere & Espresso palette (`#3A2E2B`, `#8A6D5A`, `#BDA890`, `#D5C7B0`, `#E5D8D0`, `#F1E9E2`), bundled `DM Sans` & `Inter` typography.
- **Architecture**: MVVM + Clean Architecture (`domain/parser`, `domain/analytics`, `data/local`, `data/repository`, `service`, `ui`).
- **Persistence**: Room SQLite (`transactions`, `merchant_memory`, `category_budgets`) + Jetpack Preferences DataStore.
- **Charts**: Vico (`com.patrykandpatrick.vico:compose-m3`) + Custom Compose Canvas Horizontal Tree Diagram.
- **Security**: AndroidX Biometric (`BiometricPrompt`) + Zero-permission `FileProvider` exports.
- **Testing**: JUnit 4 + Robolectric local JVM tests verifying regex currency extraction, OTP/promo blocking, alphanumeric SMS validation, and 90-second Room deduplication merges.

---

## 🚀 Building & Running

1. Clone the repository and open it in **Android Studio Ladybug / Meerkat** or newer.
2. Build the debug APK:
   ```bash
   ./gradlew assembleDebug
   ```
3. Run the unit and Robolectric test suite:
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```

---

## 🔒 Privacy Verification

You can verify that the compiled APK requests zero network permissions using `apkanalyzer` or `aapt2`:
```bash
aapt2 dump permissions app/build/outputs/apk/debug/app-debug.apk
```
`android.permission.INTERNET` is guaranteed not to appear in the output.
