package dev.risesteps;

import android.annotation.SuppressLint;
import android.app.*;
import android.content.*;
import android.net.Uri;
import android.text.format.DateFormat;
import java.util.Date;

/** One pending check per preset. The due time identifies this occurrence across restarts. */
public class Verification extends BroadcastReceiver {
  private static final String PROMPT = "check.prompt", RETRY = "check.retry", ACK = "check.awake";
  private static final int IMMUTABLE =
      PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;

  static long begin(Context c, int id, Plan p) {
    if (p.verifyMinutes <= 0 || !Scheduler.exact(c)) return 0;
    cancel(c, id);
    long due = System.currentTimeMillis() + p.verifyMinutes * 60000L;
    Scheduler.prefs(c, id)
        .edit()
        .putLong("checkDue", due)
        .putLong("checkDeadline", due + p.responseSeconds * 1000L)
        .commit();
    restore(c, id);
    return due;
  }

  static Intent screen(Context c, int id, long due) {
    return new Intent(c, CheckIn.class)
        .putExtra("preset", id)
        .putExtra("due", due)
        .setData(Uri.parse("risesteps://check/" + id + "/" + due))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
  }

  private static PendingIntent action(Context c, int id, long due, String action) {
    Intent i =
        new Intent(c, Verification.class)
            .setAction(action)
            .putExtra("preset", id)
            .putExtra("due", due)
            .setData(Uri.parse("risesteps://check/" + id + "/" + due));
    return PendingIntent.getBroadcast(c, id, i, IMMUTABLE);
  }

  static void cancel(Context c, int id) {
    SharedPreferences s = Scheduler.prefs(c, id);
    long due = s.getLong("checkDue", 0);
    if (due == 0) return;
    s.edit().remove("checkDue").remove("checkDeadline").commit();
    AlarmManager manager = c.getSystemService(AlarmManager.class);
    manager.cancel(action(c, id, due, PROMPT));
    manager.cancel(action(c, id, due, RETRY));
    c.getSystemService(NotificationManager.class).cancel("verification", id);
  }

  static void confirm(Context c, int id, long due) {
    if (Scheduler.prefs(c, id).getLong("checkDue", 0) == due) cancel(c, id);
  }

  static void restore(Context c, int id) {
    SharedPreferences s = Scheduler.prefs(c, id);
    long due = s.getLong("checkDue", 0), deadline = s.getLong("checkDeadline", 0);
    if (due == 0) return;
    long now = System.currentTimeMillis();
    if (now >= deadline || !Scheduler.exact(c)) {
      cancel(c, id);
      return;
    }
    AlarmManager am = c.getSystemService(AlarmManager.class);
    PendingIntent open = PendingIntent.getActivity(c, id, screen(c, id, due), IMMUTABLE);
    // Reserve the audible fallback independently, even if Android suppresses the prompt.
    am.setAlarmClock(new AlarmManager.AlarmClockInfo(deadline, open), action(c, id, due, RETRY));
    if (now < due)
      am.setAlarmClock(new AlarmManager.AlarmClockInfo(due, open), action(c, id, due, PROMPT));
    notifyCheck(c, id, due, deadline, now >= due);
  }

  @SuppressLint("MissingPermission")
  private static void notifyCheck(Context c, int id, long due, long deadline, boolean prompt) {
    NotificationManager manager = c.getSystemService(NotificationManager.class);
    if (!manager.areNotificationsEnabled()) return;
    String channel = prompt ? "verify" : "verify_wait";
    NotificationChannel n =
        new NotificationChannel(
            channel,
            prompt ? "Wake-up checks" : "Pending wake-up checks",
            prompt ? NotificationManager.IMPORTANCE_HIGH : NotificationManager.IMPORTANCE_LOW);
    if (prompt) n.enableVibration(true);
    manager.createNotificationChannel(n);
    PendingIntent open = PendingIntent.getActivity(c, id, screen(c, id, due), IMMUTABLE);
    String time = DateFormat.getTimeFormat(c).format(new Date(prompt ? deadline : due));
    String name = Scheduler.names(c).getString(String.valueOf(id), "Alarm Ladder");
    Notification.Builder b =
        new Notification.Builder(c, channel)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle(name + (prompt ? " · Are you awake?" : " · Wake-up check at " + time))
            .setContentText(
                prompt
                    ? "Confirm now or the alarm rings again at " + time
                    : "Already up? Skip this check.")
            .setContentIntent(open)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_ALARM)
            .addAction(
                new Notification.Action.Builder(null, "I’m awake", action(c, id, due, ACK))
                    .build());
    if (prompt) {
      manager.cancel("verification", id);
      b.setFullScreenIntent(open, true)
          .setWhen(deadline)
          .setUsesChronometer(true)
          .setChronometerCountDown(true);
    }
    manager.notify("verification", id, b.build());
  }

  @Override
  public void onReceive(Context c, Intent intent) {
    int id = intent.getIntExtra("preset", -1);
    long due = intent.getLongExtra("due", 0);
    SharedPreferences s = Scheduler.prefs(c, id);
    if (due == 0 || due != s.getLong("checkDue", 0)) return;
    long deadline = s.getLong("checkDeadline", 0);
    switch (intent.getAction()) {
      case ACK:
        confirm(c, id, due);
        break;
      case PROMPT:
        if (System.currentTimeMillis() < deadline) notifyCheck(c, id, due, deadline, true);
        break;
      case RETRY:
        cancel(c, id);
        if (Ring.active < 0)
          c.startForegroundService(
              new Intent(c, Ring.class)
                  .putExtra("preset", id)
                  .putExtra("step", Scheduler.read(c, id).count - 1)
                  .putExtra("verification", true));
        break;
    }
  }
}
