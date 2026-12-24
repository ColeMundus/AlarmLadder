package dev.risesteps;

import android.app.*;
import android.content.*;
import android.media.*;
import android.os.*;

public class Ring extends Service {
  static int preset;
  static boolean verification;
  static int active = -1;
  static long generation;
  MediaPlayer player;
  Vibrator vibrator;
  Handler handler = new Handler(Looper.getMainLooper());

  static void channel(Context c) {
    NotificationChannel n =
        new NotificationChannel("wake", "Wake alarms", NotificationManager.IMPORTANCE_HIGH);
    n.setSound(null, null);
    n.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
    c.getSystemService(NotificationManager.class).createNotificationChannel(n);
  }

  @Override
  public IBinder onBind(Intent intent) {
    return null;
  }

  @Override
  public int onStartCommand(Intent intent, int flags, int id) {
    boolean test = intent.getIntExtra("preset", 0) == Scheduler.TEST;
    if (test && active >= 0 && preset != Scheduler.TEST) return START_NOT_STICKY;
    verification = intent.getBooleanExtra("verification", false);
    preset = intent.getIntExtra("preset", 0);
    active = intent.getIntExtra("step", 0);
    generation++;
    channel(this);
    PendingIntent open =
        PendingIntent.getActivity(
            this,
            1,
            new Intent(this, Challenge.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE);
    Notification n =
        new Notification.Builder(this, "wake")
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle(
                test
                    ? "Alarm Ladder · Test alarm"
                    : verification
                        ? "Wake-up check missed"
                        : "Alarm Ladder  ·  Alarm " + (active + 1))
            .setContentText(
                test ? "Tap to stop the test alarm" : "Tap to solve your wake-up challenge")
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setFullScreenIntent(open, true)
            .setContentIntent(open)
            .build();
    startForeground(11, n);
    if (player != null) player.release();
    vibrator = getSystemService(Vibrator.class);
    vibrator.vibrate(
        VibrationEffect.createWaveform(new long[] {0, 500, 450, 350, 1800}, 0), Tone.ALARM);
    player = Tone.play(this, Scheduler.read(this, preset).tone, true);
    handler.removeCallbacksAndMessages(null);
    handler.postDelayed(() -> stopSelf(id), test ? 30000L : 15 * 60_000L);
    return test ? START_NOT_STICKY : START_REDELIVER_INTENT;
  }

  @Override
  public void onDestroy() {
    active = -1;
    handler.removeCallbacksAndMessages(null);
    if (player != null) player.release();
    if (vibrator != null) vibrator.cancel();
    super.onDestroy();
  }
}
