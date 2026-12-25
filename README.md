# Message Guard

**Detect scams. Understand risks. Stay protected.**

![Version](https://img.shields.io/badge/version-1.6-blue) ![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84) ![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF) ![Status](https://img.shields.io/badge/status-prototype-orange)

Message Guard is a privacy-focused Android security application designed to identify potentially fraudulent messages and phishing links through explainable, on-device risk scoring. It can analyze readable notifications from the default SMS app, WhatsApp and WhatsApp Business after the user grants notification access, without requiring a manual copy-and-paste workflow or replacing the user's messaging app.

## Why Message Guard?

Scammers exploit urgency, impersonation, financial requests and malicious links to persuade people to act before verifying a message. Even familiar contacts can be compromised. Message Guard aims to make these warning signs understandable rather than simply assigning a spam label.

## Features

- **Automatic notification checks:** analyze available message previews from supported messaging apps with explicit user consent.
- **Explainable risk scoring:** assign a score from 0 to 100 and expose suspicious phrases and URL indicators.
- **Offline phishing detection:** compare links against a bundled local reputation snapshot without opening their destinations.
- **Sender-independent checks:** apply the same preview-scoring rules to saved and unknown senders.
- **Risk alerts:** warn about suspicious previews and provide temporary evidence review.
- **Messaging-style interface:** dark UI, conversation search, pinned conversations and risk filters for available inbox data.
- **Safety examples:** ten built-in fictional examples for exploring detection behavior.
- **Optional SMS integration:** direct SMS scanning and history access are separate permission paths.
- **Optional reputation updates:** refresh phishing lists over HTTPS when enabled.

## How it works

```mermaid
flowchart TD
    A[SMS or WhatsApp notification] --> B[Android notification listener]
    B --> C[Source filtering and preview extraction]
    C --> D[Duplicate suppression]
    D --> E[Local Kotlin risk engine]
    F[Bundled phishing reputation index] --> E
    E --> G{Risk score}
    G -->|0-29| H[No preview warning]
    G -->|30-59| I[Review alert]
    G -->|60-100| J[Likely scam alert]
    I --> K[Temporary evidence review]
    J --> K
```

### Risk scoring

| Score | Classification | Preview behavior |
| --- | --- | --- |
| 0–29 | Lower risk | No warning |
| 30–59 | Suspicious | Review alert |
| 60–100 | Likely scam | High-risk alert |

Example native scoring rules:

| Indicator | Points |
| --- | ---: |
| Prize or reward language | +30 |
| Urgency | +20 |
| Credential request | +60 |
| Unknown domain | +30 |
| Bait domain label | +30 |
| Reputation database match | +100 |

Matching rules and URL flag types are counted once per message, with the total capped at 100. Scores are heuristic points, **not calibrated probabilities**. A low score does not establish that a message is safe. Foreground JavaScript and background Kotlin scoring are separate implementations and may differ.

## Technology stack

| Component | Technology |
| --- | --- |
| Android application | Kotlin 2.0.21 |
| Interface | HTML, CSS, JavaScript, Android WebView |
| Notification integration | NotificationListenerService |
| Detection | Rule-based scoring and local URL/domain reputation lookup |
| Build | Gradle 8.9, Android Gradle Plugin 8.7.3, JDK 17 |
| Android SDK | Minimum API 26, target API 34, compile API 35 |

## Project structure

The following layout assumes the complete transfer bundle is retained in the repository. If publishing only the Android project, open the repository root instead of `MessageGuard/`.

```text
MessageGuard/
├── app/
│   ├── build.gradle.kts
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/app/messageguard/local/
│       │   ├── MainActivity.kt
│       │   ├── PreviewListener.kt
│       │   ├── Incoming.kt
│       │   ├── Messaging.kt
│       │   └── Phishing.kt
│       ├── assets/
│       │   ├── index.html
│       │   ├── phishing.bin
│       │   └── Phishing.Database-LICENSE.txt
│       └── res/
├── gradle/wrapper/
├── gradlew
├── gradlew.bat
├── build.gradle.kts
└── settings.gradle.kts
```

The original transfer also includes `Research/`, `HANDOFF.md`, a debug APK and transfer checksums.

## Getting started

### Requirements

- Android Studio with SDK Platform 35, Build Tools 35 and Platform Tools
- JDK 17 configured as the Gradle JDK
- Android 8.0 (API 26) or newer with an up-to-date Android System WebView
- Internet access for the initial Gradle dependency download

### Build from source

1. Clone or download this repository using GitHub's **Code** menu.
2. Open the Android project folder containing `settings.gradle.kts` in Android Studio.
3. Allow Gradle synchronization to complete.
4. Run the following commands from that folder.

**Windows (PowerShell)**

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:lintDebug
```

**Linux / macOS**

```bash
chmod +x gradlew
./gradlew :app:assembleDebug
./gradlew :app:lintDebug
```

Expected APK location: `app/build/outputs/apk/debug/app-debug.apk`.

A locally signed v1.6 debug APK is included in the original transfer. A newly built APK may use a different debug signing key and may not install over that APK. Use a trusted spare test device or emulator; uninstalling clears application data.

### Enable notification checks

1. Keep your existing SMS app as the default.
2. Open Message Guard and select **Enable notification checks**.
3. Review the disclosure and grant notification access in Android settings if available.
4. Return to Message Guard, allow risk alerts and verify that notification checks are on.
5. Enable readable notifications in the supported messaging apps. Test with fictional messages while the tested chat is closed.
6. Inspect the latest scan source, timestamp and score. Tap an alert to review its evidence.

If Android blocks notification access, consult [Google's restricted settings guidance](https://support.google.com/android/answer/12623953). Do not bypass device-management restrictions or force permission grants. Safety samples and Android Share provide limited alternatives.

## Example scenarios

These are illustrative synthetic inputs, not verified test results.

| Message | Indicators to inspect |
| --- | --- |
| You won a prize! Claim now at https://reward.example | Prize, urgency, link |
| Verify your account password immediately | Credential request, urgency |
| Please send money to this new account | Financial request |
| Meeting starts at 10 AM tomorrow | Benign control |
| I have reached home safely | Benign control |

## Privacy and permissions

Message analysis and reputation checks run locally. Notification access is a broad Android permission that may expose sensitive notifications across apps; Message Guard filters the sources it processes. The notification path does not require contact access, SMS history access or the default SMS role.

Flagged notification previews are held in a bounded in-memory cache of up to 12 entries for up to ten minutes; they may expire earlier. The latest scan source, timestamp and score are stored locally. Optional phishing-list downloads are disabled by default and use HTTPS when enabled. The app does not retrieve WhatsApp chat history or initiate bank transfers.

Users can pause notification checks or revoke notification access through Android settings.

## Current limitations

- Notification checks depend on Android permissions and readable notification content; hidden, suppressed or redacted previews may be missed.
- Notification access was blocked by restricted settings on a previously observed phone; this build does not resolve that restriction.
- The detector uses primarily English-language heuristics and can produce false positives or false negatives.
- Links are not opened and shortened URLs are not expanded. Reputation data may become stale.
- WhatsApp history is not imported into a permanent inbox.
- Optional default SMS-handler mode does not support RCS and may lose incoming MMS. Companion mode is recommended.
- This is a research prototype, not a guarantee against fraud or a replacement for independent verification.

## Research and validation

The original transfer contains a research report and synthetic paired-case CSV under `Research/`. These materials support further evaluation but do not establish real-world detection accuracy or Android notification delivery.

The supplied APK passed v2/v3 signature verification according to the handoff. Fresh Gradle builds, lint, real-device notification delivery, carrier behavior and live reputation refresh remain unverified. No new build or device testing was performed for this README.

## Roadmap

- [ ] Remove the Payment tab and related review entry points while preserving financial scam detection.
- [ ] Improve notification permission and listener-status troubleshooting.
- [ ] Test SMS and WhatsApp previews from saved and unknown senders on consenting devices.
- [ ] Compare foreground and background scoring implementations.
- [ ] Expand benign, malicious, offline and duplicate-notification test coverage.
- [ ] Publish a verified release with a reproducible build and test report.

## Contributing

Feedback, reproducible bug reports and detection improvements are welcome. Use fictional or anonymized messages when reporting issues. Never publish real OTPs, private conversations, phone numbers or credentials. Clearly distinguish scoring tests from actual notification-delivery tests.

## Credits and licensing

- Phishing reputation data: [Phishing.Database](https://github.com/Phishing-Database/Phishing.Database). Its MIT license notice is retained in `app/src/main/assets/Phishing.Database-LICENSE.txt`.
- Payment-review concept reference: [hackharvard2025](https://github.com/HaoChiBao/hackharvard2025/tree/2a28f286757652ad7209b5a3e87f6805f88aabfb). Message Guard does not call its merchant API or execute transfers.

The supplied archive does not contain a separate project-wide license. A license for Message Guard's own source code should be selected by the copyright holder before granting reuse rights.

---

**Message Guard — making suspicious messages easier to recognize and understand.**
