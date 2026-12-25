# Message Guard 1.6 for Android

## Quick setup for notification checks

1. Install MessageGuard-1.6.apk and keep your usual SMS app as default. Leave direct SMS access and history off for this mode.
2. Open Message Guard and choose Enable notification checks. Android notification access is broad. Grant it only if you trust the app. Select Message Guard in Android notification access settings and allow access.
3. Return to Message Guard, allow risk alerts and look for Notification checks on. Enable message notifications in your SMS app and WhatsApp.
4. Ask a saved contact to send a harmless test such as "You won Rs 50,000! Claim now at https://example.org" while the chat is closed. Check the latest scan time and score. Repeat for both apps. Scores of 30 or higher trigger alerts.
5. Tap a warning within ten minutes for details. Flagged previews are held temporarily in memory and can expire sooner if Android stops the app. The latest score, source and time are saved locally.
6. Pause checks in the app to stop scanning. To remove permission, open Notification access and turn off Message Guard.

The listener filters for the default SMS app, WhatsApp and WhatsApp Business. Saved senders get the same checks as other senders. Only available notification text and visible links can be checked. Missing, hidden, shortened or redacted previews can leave gaps. There is no WhatsApp history access. If Android blocks notification access, this mode cannot run. Optional list downloads refresh the local phishing list.

The following sections describe separate options for direct SMS access and developer setup. Skip SMS permissions and default app setup when using notification checks alone.


## Companion mode

1. Keep your usual SMS app as default. If Message Guard was already the default, switch back in Android Settings → Apps → Default apps → SMS app.
2. Open Message Guard and tap Enable direct SMS access. Read the disclosure and grant incoming SMS access if Android offers it. If access is denied, automatic checks remain unavailable.
3. Choose Allow risk alerts. The timestamp and score update after an eligible incoming SMS. Warnings start at 30 points. Tapping a warning opens the evidence. The warning text is held in a local notification intent for review. The notification shows only risk information.
4. Optional: Show SMS history reads the system SMS store for conversation views and context. Hide SMS history turns that access off in the app. Open the three-dot menu for contact labels and optional phishing list updates. Stop automatic checks disables incoming companion scans separately.
5. Sending from companion mode opens the current SMS app for confirmation. No duplicate SMS records are written. Android Share still works without SMS permission.

Android may withhold special SMS, including some app verification messages. Automatic access depends on installer eligibility and user permission. RCS, MMS and WhatsApp are outside this receiver. The Gradle wrapper is included for building. It cannot change Android access rules.

# Message Guard 1.6

The supplied APK is a locally signed debug build for Android 8.0 or newer with an up-to-date Android System WebView. Use a spare SMS-capable phone with a test SIM. For dual SIM phones select a default SIM for SMS in Android settings. Standard SMS only. Incoming MMS (including photos or some group texts) may be lost while this is your default. RCS chats are not supported.

1. Use companion mode above. The following default-handler notes apply only if you independently choose that role.
2. Open the three-dot menu beside search. Choose Allow risk alerts to receive notifications and Show saved names if you want contact labels.
3. Tap New SMS or open a conversation. Check the number and draft before confirming Send SMS. Carrier fees may apply. Sent means the SMS send callback succeeded, not proof of delivery.
4. Tap a message to inspect matching phrases and links or review a related payment. Link checks run offline without following links. Every sender is checked. Risk filters select messages and show the matching conversations. Choose Risk first to prioritize suspicious conversations.
5. Restore the previous messaging app under Settings > Apps > Default apps > SMS app before removing Message Guard.

The Android project uses Kotlin, a bundled WebView interface, and the Android SMS provider. Network access is used for HTTPS phishing feed downloads. The receiver checks incoming SMS when delivered, stores it in the system provider and posts a notification when allowed. The foreground inbox also scans messages as they load. Incoming.kt and the JavaScript scanner may interpret unusual URL encodings differently. The detector combines English rules and address patterns with local lookups against active Phishing.Database domains and URLs. Matches score 100. Common shared shorteners require an exact URL match to score 100 from the list. The bundled index contains SHA-256 fingerprints truncated to 64 bits. Exact hosts and URL paths with query strings are matched independently of sender. Short links are not expanded. It can miss scams or flag legitimate sites. No payments are initiated.

Open this folder in Android Studio with SDK 35, JDK 17 and Gradle 8.9. Use a local Gradle installation if prompted. Android Studio will sign its own build with a different debug key. The supplied APK was assembled using Android Build Tools 35, Kotlin 2.0.21 and JDK 17. The local signing key is not included. No carrier or on-device verification has been performed.

## List updates

List updates are off by default. Tap Enable list downloads in the inbox to opt in. Once enabled, Android requests updates at launch if due and through a periodic job every six hours, subject to connectivity and OS scheduling. The last working copy remains available on failure. The URL/domain lists may consume about 15 MB per complete refresh. Only feed requests leave the device. A non-match does not certify safety.

Provider https://github.com/Phishing-Database/Phishing.Database
Feeds https://phish.co.za/latest/phishing-domains-ACTIVE.txt and https://phish.co.za/latest/phishing-links-ACTIVE.txt
MIT license and copyright notices are in app/src/main/assets/Phishing.Database-LICENSE.txt.

## Review workflow
Use Safety to inspect ten built-in examples. Use Android Share for plain text from other apps. Inbox, Review and Spam sort received SMS at 30 and 60 points. All retains every conversation. Notification taps target the message ID. Feedback is local, stored by SMS row ID, and never changes the original score. Dismiss and False positive return items to Inbox. The False positives filter lists corrections.

New requests for money can add 15 points if at least two earlier incoming texts from the same sender are available and none of the last five used the payment vocabulary. This is a heuristic. The English detector uses a limited script warning and selected domain lookalike patterns. It cannot identify every language or impersonation. Neither saved names nor low scores establish identity.

## When Android denies the default SMS role

Use the system notice's Learn how to allow access link for your phone's restrictions. Message Guard cannot assign itself the role. Default apps opens Android's chooser. If access remains unavailable, keep your existing SMS app and use Share → Message Guard or View sample inbox. The search field only filters loaded messages. Samples are fictional. See https://support.google.com/android/answer/12623953 for Android's explanation.

The menu beside search contains contact, alert and phishing-list settings. Customise lets you pin conversations. Only SMS is supported.

