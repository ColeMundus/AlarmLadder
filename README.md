# RiseSteps

One wake-up window for Android 10 and newer. Pick a deadline and move the entire morning with it. The app stores your plan on the device and requests no internet permission.

[Download the Android APK](https://github.com/ColeMundus/RiseSteps/releases/latest/download/RiseSteps.apk)

<img src="docs/plan.png" width="290" alt="Wake window with custom gaps"> <img src="docs/challenge.png" width="290" alt="Silent math practice">

## Set a morning

1. Allow notifications and full-screen alarms if prompted. Check the system alarm volume and default alarm sound.
2. Tap **Move window** to set the final wake time. The default gaps of 10, 5, 2 and 1 minutes give you five rings. For a 7 AM deadline they land at 6:42, 6:52, 6:57, 6:59 and 7:00.
3. Choose **Even** or **Shrinking** to set the first ring and total count (2 to 12 including both endpoints). **Custom** accepts a list of whole-minute intervals. The maximum window is 12 hours.
4. Select weekdays to repeat, or leave all days clear to run once. Weekdays refer to the final ring. Arming uses the next complete window. Check the date in the confirmation dialog.
5. Pick a starting difficulty and try the final challenge silently. Tap **Arm** to schedule. Use **Edit plan** to shift an armed schedule, then **Update alarms**.

## While ringing

Each solution dismisses one ring. Mixed mode alternates arithmetic and ordered taps. Difficulty rises one level per ring up to level 7. A new ring replaces an unfinished challenge. When the phone is unlocked, tap the alarm notification to open the challenge.

Back blocking is on by default. Optional Android screen pinning requires system support and user confirmation. The system unpin gesture remains available. Hold the emergency exit for five seconds to silence the current ring. Each ring times out after 15 minutes.

## Testing and limitations

This is an early release. Try a short window with the screen locked and keep a backup alarm until you verify sound and full-screen behavior on your phone. Force-stopping the app, disabling permissions or muting alarms can prevent a wake-up. Re-arm after a force stop. Check the preview after time-zone or daylight-saving changes.

The scheduler registers the next exact alarm using AlarmManager.setAlarmClock and advances on delivery. A boot receiver restores pending alarms from device-protected storage. Sound and vibration run in a foreground service.

## Build

Use JDK 17 and Android SDK 36. Set ANDROID_HOME or configure local.properties.

```sh
./tests/run.sh
./gradlew lintDebug assembleDebug
```

The debug APK is in app/build/outputs/apk/debug/. Debug and release signatures differ.
