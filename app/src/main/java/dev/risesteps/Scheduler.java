package dev.risesteps;

import android.app.*;
import android.content.*;
import android.os.Build;
import java.time.*;

public class Scheduler extends BroadcastReceiver {
  // Separate request code and private preferences keep the test out of the preset list.
  static final int TEST = -2;

  static boolean startTest(Context c, int source, Plan plan) {
    if (!exact(c) || Ring.active >= 0) return false;
    Plan copy = plan.duplicate();
    copy.days = 0;
    copy.pin = false;
    copy.verifyMinutes = 0;
    save(c, TEST, copy);
    prefs(c, TEST).edit().putInt("source", source).commit();
    schedule(c, TEST, copy, ZonedDateTime.now().plusMinutes(copy.span + 1), 0);
    return true;
  }

  static SharedPreferences names(Context c) {
    SharedPreferences names =
        c.createDeviceProtectedStorageContext().getSharedPreferences("presets", 0);
    SharedPreferences meta =
        c.createDeviceProtectedStorageContext().getSharedPreferences("preset_meta", 0);
    if (!meta.contains("initialized")) {
      if (names.getAll().isEmpty()) names.edit().putString("0", "Morning").commit();
      meta.edit().putBoolean("initialized", true).commit();
    }
    return names;
  }

  static SharedPreferences prefs(Context c, int id) {
    return c.createDeviceProtectedStorageContext()
        .getSharedPreferences(id == 0 ? "wake" : "wake_" + id, 0);
  }

  static Plan read(Context c, int id) {
    SharedPreferences s = prefs(c, id);
    Plan p = new Plan();
    p.end = s.getInt("end", p.end);
    p.span = s.getInt("span", p.span);
    p.count = s.getInt("count", p.count);
    p.mode = s.getInt("mode", p.mode);
    p.days = s.getInt("days", 0);
    p.level = s.getInt("level", 1);
    p.type = s.getInt("type", 0);
    p.custom = s.getString("custom", p.custom);
    p.tone = s.getString("tone", "");
    p.verifyMinutes = s.getInt("verifyMinutes", 0);
    p.responseSeconds = s.getInt("responseSeconds", 60);
    p.pin = s.getBoolean("pin", false);
    p.guard = s.getBoolean("guard", true);
    return p;
  }

  static void save(Context c, int id, Plan p) {
    prefs(c, id)
        .edit()
        .putInt("end", p.end)
        .putInt("span", p.span)
        .putInt("count", p.count)
        .putInt("mode", p.mode)
        .putInt("days", p.days)
        .putInt("level", p.level)
        .putInt("type", p.type)
        .putString("custom", p.custom)
        .putString("tone", p.tone)
        .putInt("verifyMinutes", p.verifyMinutes)
        .putInt("responseSeconds", p.responseSeconds)
        .putBoolean("pin", p.pin)
        .putBoolean("guard", p.guard)
        .commit();
  }

  static PendingIntent trigger(Context c, int id, long at) {
    return PendingIntent.getBroadcast(
        c,
        id,
        new Intent(c, Scheduler.class).putExtra("preset", id).setAction("ring").putExtra("at", at),
        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
  }

  static void cancel(Context c, int id) {
    c.getSystemService(AlarmManager.class).cancel(trigger(c, id, 0));
    prefs(c, id).edit().remove("last").remove("next").commit();
  }

  static ZonedDateTime date(long t) {
    return Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault());
  }

  static boolean exact(Context c) {
    return Build.VERSION.SDK_INT < 31
        || c.getSystemService(AlarmManager.class).canScheduleExactAlarms();
  }

  static void schedule(Context c, int id, Plan p, ZonedDateTime last, int index) {
    long at = p.steps(last)[index].toInstant().toEpochMilli();
    PendingIntent show =
        PendingIntent.getActivity(
            c,
            id,
            new Intent(c, Main.class)
                .putExtra("preset", id == TEST ? prefs(c, id).getInt("source", 0) : id),
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    c.getSystemService(AlarmManager.class)
        .setAlarmClock(new AlarmManager.AlarmClockInfo(at, show), trigger(c, id, at));
    prefs(c, id)
        .edit()
        .putLong("last", last.toInstant().toEpochMilli())
        .putLong("next", at)
        .putInt("index", index)
        .putString("zone", ZoneId.systemDefault().getId())
        .commit();
  }

  @Override
  public void onReceive(Context c, Intent intent) {
    if ("ring".equals(intent.getAction())) restore(c, intent, intent.getIntExtra("preset", 0));
    else {
      if (prefs(c, TEST).getLong("next", 0) != 0) cancel(c, TEST);
      for (String key : names(c).getAll().keySet()) restore(c, intent, Integer.parseInt(key));
    }
  }

  private void restore(Context c, Intent intent, int id) {
    if (!"ring".equals(intent.getAction())) Verification.restore(c, id);
    SharedPreferences s = prefs(c, id);
    long next = s.getLong("next", 0);
    if (next == 0 || !exact(c)) return;
    Plan p = read(c, id);
    int i = s.getInt("index", 0);
    ZonedDateTime last = date(s.getLong("last", 0)), now = ZonedDateTime.now();
    if ("ring".equals(intent.getAction())) {
      if (intent.getLongExtra("at", 0) != next) return;
      if (id == TEST) {
        cancel(c, TEST);
        if (Ring.active >= 0 || System.currentTimeMillis() - next > 30000) return;
      }
      c.startForegroundService(
          new Intent(c, Ring.class).putExtra("preset", id).putExtra("step", i));
      if (id == TEST) return;
      i++;
    } else if (!ZoneId.systemDefault().getId().equals(s.getString("zone", ""))) {
      last = p.next(now, true);
      i = 0;
    }
    ZonedDateTime[] times = p.steps(last);
    while (i < p.count && !times[i].isAfter(now)) i++;
    if (i < p.count) schedule(c, id, p, last, i);
    else if (p.days != 0) schedule(c, id, p, p.next(now.isAfter(last) ? now : last, false), 0);
    else cancel(c, id);
  }
}
