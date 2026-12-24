# Alarm Ladder

Independent wake-up presets for Android 10 and newer. Pick a deadline and move the entire morning with it. The app stores your plan on the device and requests no internet permission.

[Download the Android APK](https://github.com/ColeMundus/AlarmLadder/releases/latest/download/AlarmLadder.apk)

<img src="docs/plan.png" width="250" alt="Wake window with custom gaps"> <img src="docs/dark.png" width="250" alt="Dark theme with the same wake window"> <img src="docs/challenge.png" width="250" alt="Silent card matching practice">

## Material You

The interface uses [Jetpack Compose Material 3](https://developer.android.com/develop/ui/compose/designsystems/material3), following the [Reply sample](https://github.com/android/compose-samples/tree/main/Reply). The wake-time display, controls, bottom sheets and challenges use the system dynamic palette on Android 12 and later. Older devices use the standard Material light and dark palettes. On supported launchers, enable themed icons to match the alarm icon to your wallpaper.

## Set a morning

1. Allow notifications and full-screen alarms if prompted. Check the system alarm volume and default alarm sound.
2. Tap the **Wake by** time to set the final wake time. The default gaps of 10, 5, 2 and 1 minutes give you five rings. For a 7 AM deadline they land at 6:42, 6:52, 6:57, 6:59 and 7:00.
3. Open **Alarm spacing**. Choose **Even** or **Shrinking** to set the first ring and total count (2 to 12 including both endpoints). **Even** puts extra minutes first, so five rings over ten minutes have gaps of 3, 3, 2 and 2 minutes. **Custom** accepts a list of whole-minute intervals. The maximum window is 12 hours.
4. Open **Repeat** and select weekdays to repeat, or leave all days clear to run once. Weekdays refer to the final ring. Arming uses the next complete window. Check the date under the wake time.
5. Open **Challenges** to pick a starting difficulty and try the final challenge silently. Tap any timeline row for silent practice. Use the switch at the bottom to arm the preset and see how long until its next ring. To shift an armed schedule, tap the wake time and choose **Update alarms**. Your existing alarms remain active until you confirm.

## Sound and alarm status

Tap **Alarm sound** to pick a tone for this preset or preview it for up to four seconds. Volume follows the phone’s alarm stream. Changing volume in Android settings affects all alarms. Alarm Ladder tries the system default alarm and then the ringtone if a selected tone becomes unavailable.

**Android confirmed** means the device’s next alarm clock matches the scheduled time and identifies Alarm Ladder. Android only reports the first alarm through this check. It cannot confirm audibility. Tap a timeline icon to practice its challenge silently. Swipe the timeline to reveal more rings. Faded edges indicate which way to scroll. Swipe outside the timeline to change presets.

## Try a real alarm

Tap **Test alarm in 1 minute** below the preset settings or inside **Alarm sound**. Check the tone and volume, tap **Start test**, then lock the phone. You can cancel during the countdown. The test uses the Android alarm clock scheduler, vibration, alarm audio and the first challenge. If the phone is unlocked, tap the alarm notification. Choose **Stop test** or solve the challenge to silence it. The test stops automatically after 30 seconds.

The test uses a separate one-time alarm. It never advances the regular schedule, pins the screen or starts a wake-up check. A running regular alarm takes priority. Android may list the test as the next alarm during the countdown.

## Manage presets

Swipe left or right between presets. Swipe past the last preset to create one with a name and wake time. Use the three-dot menu for **New preset**, **Clone**, **Rename** or **Delete**. A clone copies the settings on screen. New presets and clones start off. Open the sliders icon and choose **Manage presets** to toggle multiple schedules. Each can repeat on different days. To set up two schedules, choose weekdays for Morning, create Weekend, select Saturday and Sunday, and turn on each switch. If two rings overlap, the latest challenge takes over.

## Wake-up verification

Open **Wake-up check** on a preset to enable a follow-up 1–30 minutes after you solve its final challenge. The switch is off by default. Choose 30, 60 or 120 seconds to respond. These settings save immediately without moving your scheduled alarms.

Choose **I’m awake** on the completion screen, in the notification or on the preset to skip just that check. If you miss the countdown, the alarm rings once more unless another alarm is already sounding. The retry accepts **I’m awake** or the final challenge. Practice, emergency exits and timeouts do not start checks.

## While ringing

Each solution dismisses one ring. Mixed mode cycles through Pairs, Memory and Math. Match hidden icons, repeat the flashed sequence or solve arithmetic. Replay the same pattern if you need another look. Difficulty rises one level per ring up to level 7. A new ring replaces an unfinished challenge. When the phone is unlocked, tap the alarm notification to open the challenge.

The sliders icon opens settings. Back blocking is on by default. Optional Android screen pinning requires system support and user confirmation. The system unpin gesture remains available. Hold the emergency exit for five seconds to silence the current ring. Each ring times out after 15 minutes.

## Scheduling

Force-stopping the app, disabling permissions or muting alarms can prevent a wake-up. Re-arm after a force stop. Check the preview after time-zone or daylight-saving changes.

The scheduler registers the next exact alarm for each armed preset using AlarmManager.setAlarmClock and advances on delivery. A boot receiver restores pending alarms from device-protected storage. Sound and vibration run in a foreground service.

## Build

Use JDK 17 and Android SDK 36. Set ANDROID_HOME or configure local.properties.

```sh
./tests/run.sh
./gradlew lintDebug assembleDebug
```

The debug APK is in app/build/outputs/apk/debug/. Debug and release signatures differ.
