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
            .setSmallIcon(R.drawable.sun)
            .setContentTitle(
                verification ? "Wake-up check missed" : "RiseSteps  ·  Alarm " + (active + 1))
            .setContentText("Tap to solve your wake-up challenge")
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setFullScreenIntent(open, true)
            .setContentIntent(open)
            .build();
    startForeground(11, n);
    if (player == null) {
      AudioAttributes attr =
          new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build();
      vibrator = getSystemService(Vibrator.class);
      vibrator.vibrate(
          VibrationEffect.createWaveform(new long[] {0, 500, 450, 350, 1800}, 0), attr);
      for (int type : new int[] {RingtoneManager.TYPE_ALARM, RingtoneManager.TYPE_RINGTONE}) {
        player = new MediaPlayer();
        try {
          player.setAudioAttributes(attr);
          player.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK);
          player.setDataSource(this, RingtoneManager.getDefaultUri(type));
          player.setLooping(true);
          player.prepare();
          player.start();
          break;
        } catch (Exception e) {
          player.release();
          player = null;
        }
      }
    }
    handler.removeCallbacksAndMessages(null);
    handler.postDelayed(() -> stopSelf(id), 15 * 60_000L);
    return START_REDELIVER_INTENT;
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
