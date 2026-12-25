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

# Message Guard 1.6 • Windows setup guide

**Start with the emulator.** It is a virtual Android phone on your PC. You can show the inbox, a fake incoming SMS and a saved contact without a SIM, real messages or carrier charges. No coding is needed.

## 1. Choose how to start

- **Quick demo with the APK** — install Android Studio and create a virtual phone using sections 2 and 4. Drag MessageGuard-1.6.apk onto the running phone screen. If drag and drop is unavailable, use the source route. Continue at section 6.
- **Open the project and make changes** — use MessageGuard-1.6-Studio.zip and follow sections 2–8. You can build the APK yourself.
- **Install directly on a spare Android phone** — skip to section 9. Android Studio is optional for this route.

Choose one install method per device. Android Studio creates a different signing key from the supplied APK. Android rejects updates across different keys.

## 2. Install Android Studio on Windows

1. Open https://developer.android.com/studio and download the stable Windows installer.
2. Run the EXE. Keep Android Studio and Android Virtual Device selected. Finish installation and launch Android Studio.
3. If asked about previous settings, choose the option to start without importing them. Pick Standard setup. Review the licenses and accept those you agree to. Let the setup wizard finish downloading components.
4. On the welcome screen choose More Actions → SDK Manager. With a project open, use Tools → SDK Manager.
5. In SDK Platforms, select Android 15 (API 35). In SDK Tools, select Android SDK Platform-Tools, Android Emulator, Android SDK Command-line Tools (latest) and Android SDK Build-Tools. Use Show Package Details to select Build-Tools 34.0.0 and 35.0.0 if needed. Choose Apply → OK.
6. Note the Android SDK Location shown at the top. You may need it if the project cannot find the SDK.

A first install needs internet access and several GB of free space. The emulator needs hardware virtualization. Check Task Manager → Performance → CPU → Virtualization. If you cannot enable virtualization, use a spare phone instead.

## 3. Open the source project

1. In File Explorer, right-click MessageGuard-1.6-Studio.zip → Extract All. Choose a short location such as C:\AndroidProjects.
2. Find the MessageGuard folder containing settings.gradle.kts, gradlew.bat, gradle and app. If Windows added an outer folder, open it to find MessageGuard.
3. In Android Studio click Open, or File → Open. Select that MessageGuard folder. Do not select the ZIP, APK or app subfolder.
4. Review the trust prompt. Trust the project only if it is the copy you intended to open.
5. Let Gradle sync. Gradle is the build tool. Its included wrapper downloads version 8.9. Leave suggested plugin upgrades for later. No API key, Firebase account or separate Gradle installation is required.
6. If prompted for Java, go to File → Settings → Build, Execution, Deployment → Build Tools → Gradle. Select Gradle JDK → Download JDK → version 17, such as Eclipse Temurin. If an existing JDK 17 is listed, select it. Use the Gradle wrapper as the distribution. Apply, then File → Sync Project with Gradle Files.
7. Wait for downloads and indexing to finish. Look for the app run configuration near the green Run triangle. A failed sync is covered in section 10.

Project versions are Android Gradle Plugin 8.7.3, Gradle 8.9, Kotlin 2.0.21, JDK 17, compile SDK 35, target SDK 34 and minimum Android 8.0 (API 26).

## 4. Create a virtual phone

1. Open Tools → Device Manager, or More Actions → Virtual Device Manager from the welcome screen.
2. Click + → Create Virtual Device. Choose Phone → Pixel 6 or another phone profile. Avoid tablets, TV and Wear OS.
3. Select an Android 14 (API 34) Google APIs system image for your processor. On most Windows PCs choose x86_64. Download the image if necessary. The emulator can run Android 14 while the project compiles with SDK 35.
4. Click Next → Finish. Press the play triangle next to the new device. Wait for the Android home screen, then unlock it.
5. For the quick APK demo, drag the APK onto the phone now and open Message Guard from the app drawer. For the source route, continue to section 5.

## 5. Run the project

1. In the Android Studio toolbar select app and the running virtual phone.
2. Click the green Run triangle or press Shift+F10. The first build can take several minutes.
3. Wait for Message Guard to open. You should see Messages, Inbox, Payment and Safety. If the app is already installed and the signing keys conflict, use section 10.

## 6. Enable the inbox

1. For optional default mode, use Android Settings → Apps → Default apps → SMS app. Read the limitations and tap Choose SMS app. Select Message Guard and confirm the Android prompt. If needed, use Android Settings → Apps → Default apps → SMS app.
2. Allow SMS access if Android prompts. Open the three-dot menu beside search. Choose Allow risk alerts and allow notifications. Some buttons disappear when the permission is already granted.
3. Choose Show saved names if you want contact labels. The scanner checks both saved and unsaved numbers regardless of this setting.
4. Open the three-dot menu beside search. The built-in phishing list works offline. For network updates, tap Enable list downloads and review the prompt. The app requests updates about every six hours when Android permits. Refresh requests an immediate check. Downloads can be about 15 MB. A failed refresh leaves the previous list available.
5. Open Safety → 10 sample messages. Try Prize offer, then Login code. Samples are available even before you make the app the default. The real inbox can be empty on a new device.

## 7. Demonstrate a real incoming SMS event in the emulator

1. In the emulator toolbar click the three dots (…) for Extended controls → Phone. If Phone is missing in the embedded view, use the emulator in a separate window.
2. Enter 5551234567 as the sender. In SMS message type the following fictional text.

> You have won Rs. 50,000! Claim within 10 minutes.

3. Click Send Message in the emulator controls. This injects an incoming SMS into the virtual phone. The app's own Send button is for outgoing messages.
4. Tap the notification or open Spam and select the message. Expect 60/100 from the prize, claim and deadline rules. Tap the message bubble if you are in the conversation.
5. In the emulator Contacts app, save 5551234567 as Amma. Save locally if available. Return to Message Guard and grant contact access. Send another simulated SMS from the exact same number.

> Please check https://examplepost.example/track and https://paypa1.test/login

6. Look for two separate link results. The second uses a digit in a familiar-looking name. The saved name must not suppress the warning. These are fictional addresses. Do not visit them.
7. Send another message with only the text “You won a prize”. Expect 30/100 in Review. Try False positive, inspect the False positives filter and undo the correction. Feedback stays on the device.
8. To show sharing, select plain text in an app that offers Share, choose Share → Message Guard and inspect the result. Notification checks for WhatsApp are optional. Gmail is excluded.
9. For a payment demo, open a verdict → Check a related payment → enter a fictional amount and method → Check payment risk. This does not transfer money.
10. To inspect the outgoing flow, tap New SMS and enter a fictional number and message on the emulator. Review the confirmation and cancel. Actual carrier delivery requires a suitable SIM and a consenting recipient.

## 8. Build your own APK

1. Select the debug variant in Build Variants if prompted.
2. Open Build and look for Generate App Bundles or APKs → Generate APKs, or Build Bundle(s) / APK(s) → Build APK(s). Menu wording varies. Alternatively, open View → Tool Windows → Terminal in the project folder and run this PowerShell command with JDK 17 on your PATH.

    .\gradlew.bat assembleDebug

3. Click Locate in the completion notification, or open MessageGuard\app\build\outputs\apk\debug\app-debug.apk. This is a debug build for development. The supplied APK is also a locally signed debug build.

## 9. Optional spare phone setup

Use Android 8.0 or newer with an up-to-date Android System WebView. Use a spare SMS-capable device. While Message Guard is the default, incoming MMS pictures and some group messages may be missed. RCS is unsupported. Outgoing SMS may incur carrier charges.

- **Direct APK** — copy MessageGuard-1.6.apk to the phone's Downloads folder by USB. In Files → Downloads, tap the APK. Android may request permission to install apps from that source. If you trust this copy and Android permits it, allow that source for installation, then turn the permission off again. If Play Protect blocks installation, leave protection enabled and use the emulator.
- **Android Studio via USB** — in phone Settings → About phone, tap Build number seven times. Some phones place it under Software information. Open Developer options, enable USB debugging, connect a data-capable USB cable and authorize only your own computer. Select the phone in the Android Studio device list and press Run. Turn USB debugging off afterward.
- Follow section 6. On dual SIM devices, select a default SIM for SMS first. Use a consenting test recipient for any live texts.
- **Restore your original app before uninstalling.** Open Settings → Apps → Default apps → SMS app → select your previous app. Confirm the selection before removing Message Guard.

## 10. Troubleshooting

| Symptom | What to do |
| --- | --- |
| No app configuration or Run is grey | Open the folder containing settings.gradle.kts, then sync and select a device. |
| SDK location not found | Check SDK Manager and select the installed SDK path in project settings. |
| Java or Gradle incompatibility | Use Gradle JDK 17, the included wrapper and SDK Platform 35. |
| Gradle download fails | Check your connection, disable Gradle offline mode and sync again. |
| Emulator will not start | Check virtualization and Windows Hypervisor Platform. Restart after changing Windows features. |
| APK conflicts with installed app | Prefer a fresh emulator. On a spare device, restore the old default SMS handler first. Removing an earlier build deletes its local settings and feedback. |
| No messages | Confirm the default SMS role, SMS permissions and a phone emulator profile. Inject a message from Extended controls → Phone. |
| No notification | Check Settings → Apps → Message Guard → Notifications and Do Not Disturb. |
| Contact still appears as a number | Confirm contact permission and use the same number format for the saved contact and simulated SMS. |
| Database says offline | Enable list downloads. If a refresh fails, use the last local list and retry later. |

For help, share the first red error from the Build window. Remove phone numbers, codes and private message text first.

## Official references

- [Install Android Studio](https://developer.android.com/studio/install)
- [Gradle and Java compatibility](https://developer.android.com/build/releases/past-releases/agp-8-7-0-release-notes)
- [Create a virtual device](https://developer.android.com/studio/run/managing-avds)
- [Simulate incoming SMS](https://developer.android.com/studio/run/emulator-extended-controls)
- [Run on a hardware device](https://developer.android.com/studio/run/device)
- [Android app installation](https://support.google.com/android/answer/9457058)

## When Android denies the default SMS role

Use the system notice's Learn how to allow access link for your phone's restrictions. Message Guard cannot assign itself the role. Default apps opens Android's chooser. If access remains unavailable, keep your existing SMS app and use Share → Message Guard or View sample inbox. The search field only filters loaded messages. Samples are fictional. See https://support.google.com/android/answer/12623953 for Android's explanation.

The menu beside search contains contact, alert and phishing-list settings. Customise lets you pin conversations. Only SMS is supported.

