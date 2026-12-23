package dev.risesteps;

import android.app.*;
import android.content.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.util.*;

public class Main extends Ui {
  Plan p;
  boolean editing;

  @Override
  protected void onCreate(Bundle b) {
    super.onCreate(b);
    p = Scheduler.read(this);
    Ring.channel(this);
  }

  @Override
  protected void onResume() {
    super.onResume();
    if (Ring.active >= 0) {
      startActivity(new Intent(this, Challenge.class));
      return;
    }
    render();
  }

  void render() {
    int y = scroll == null ? 0 : scroll.getScrollY();
    page();
    SharedPreferences s = Scheduler.prefs(this);
    long next = s.getLong("next", 0);
    boolean armed = next != 0;
    boolean locked = armed && !editing;
    if (locked) p = Scheduler.read(this);
    ZonedDateTime last =
        locked ? Scheduler.date(s.getLong("last", 0)) : p.next(ZonedDateTime.now(), false);
    ZonedDateTime[] times = p.steps(last);
    LinearLayout top = box(root, true, 0);
    label(top, "RiseSteps", 26, LIGHT);
    label(top, locked ? "●  ARMED" : armed ? "EDITING" : "●  OFF", 13, locked ? MINT : DIM)
        .setGravity(Gravity.END);
    if (armed) {
      ZonedDateTime n = Scheduler.date(next);
      label(root, "Next ring   " + day(n) + "  ·  " + time(n), 17, MINT);
      if (editing) label(root, "Your saved alarms stay on until you update.", 14, DIM);
    }
    LinearLayout panel = box(root, false, PANEL);
    label(panel, "WAKE BY   /   " + day(last).toUpperCase(Locale.US), 12, GOLD);
    TextView end = label(panel, time(last), 42, LIGHT);
    if (!locked) {
      end.setOnClickListener(v -> pick(true));
      LinearLayout actions = box(panel, true, 0);
      button(actions, "Start  " + time(times[0]), BLUE, () -> pick(false));
      button(actions, "Move window", BLUE, () -> pick(true));
    } else label(panel, "First ring  " + time(times[0]), 16, LIGHT);
    label(
        panel, p.count + " alarms   ·   " + p.span + " min   ·   " + gaps() + " min gaps", 14, DIM);
    if (!locked && !times[0].toLocalDate().equals(last.toLocalDate()))
      label(panel, "Starts " + day(times[0]), 14, GOLD);
    permissions();
    if (locked) {
      LinearLayout row = box(root, true, 0);
      button(
          row,
          "Edit plan",
          BLUE,
          () -> {
            editing = true;
            render();
          });
      button(
          row,
          "Turn off",
          BLUE,
          () ->
              new AlertDialog.Builder(this)
                  .setTitle("Cancel all upcoming rings?")
                  .setPositiveButton(
                      "Turn off",
                      (d, w) -> {
                        Scheduler.cancel(this);
                        render();
                      })
                  .setNegativeButton("Keep on", null)
                  .show());
    } else {
      button(root, armed ? "Update alarms" : "Arm " + p.count + " alarms", GOLD, this::arm);
      if (armed)
        button(
            root,
            "Discard edits",
            BLUE,
            () -> {
              editing = false;
              render();
            });
      heading("SPACING");
      choices(
          new String[] {"Even", "Shrinking", "Custom"},
          p.mode,
          i -> {
            if (i == 2) {
              custom();
              return;
            }
            p.mode = i;
            change();
          });
      if (p.mode == 2) button(root, "Edit gaps   ·   " + gaps(), PANEL, this::custom);
      else {
        LinearLayout number = box(root, true, PANEL);
        button(
            number,
            "−",
            BLUE,
            () -> {
              p.count = Math.max(2, p.count - 1);
              change();
            });
        label(number, p.count + " rings", 16, LIGHT).setGravity(Gravity.CENTER);
        button(
            number,
            "+",
            BLUE,
            () -> {
              p.count = Math.min(Math.min(12, p.span + 1), p.count + 1);
              change();
            });
      }
      heading(p.days == 0 ? "REPEAT   /   ONCE" : "REPEAT   /   WAKE DAYS");
      LinearLayout week = box(root, true, 0);
      for (int i = 0; i < 7; i++) {
        int bit = 1 << i;
        button(
                week,
                "MTWTFSS".substring(i, i + 1),
                (p.days & bit) != 0 ? MINT : PANEL,
                () -> {
                  p.days ^= bit;
                  change();
                })
            .setContentDescription(DayOfWeek.of(i + 1).toString());
      }
      heading("CHALLENGES");
      choices(
          new String[] {"Mixed", "Math", "Tap order"},
          p.type,
          i -> {
            p.type = i;
            change();
          });
      choices(
          new String[] {"Gentle", "Standard", "Hard"},
          p.level - 1,
          i -> {
            p.level = i + 1;
            change();
          });
      check("Block Back during a challenge", p.guard, v -> p.guard = v);
      check("Prompt for Android screen pinning", p.pin, v -> p.pin = v);
      if (p.pin)
        label(
            root,
            "Enable app pinning in Android settings. Confirm pinning when prompted. Android’s unpin"
                + " gesture stays available.",
            14,
            DIM);
    }
    heading("YOUR MORNING");
    LinearLayout list = box(root, false, PANEL);
    for (int i = 0; i < p.count; i++) {
      LinearLayout row = box(list, true, 0);
      int color =
          locked && times[i].toInstant().toEpochMilli() < next
              ? DIM
              : i == p.count - 1 ? GOLD : LIGHT;
      label(row, time(times[i]), 17, color);
      label(row, (p.math(i) ? "Math" : "Tap order") + "   ·   L" + p.difficulty(i), 15, color)
          .setGravity(Gravity.END);
    }
    button(
        root,
        "Practice final challenge  ·  silent",
        BLUE,
        () ->
            startActivity(
                new Intent(this, Challenge.class)
                    .putExtra("practice", true)
                    .putExtra("level", p.difficulty(p.count - 1))
                    .putExtra("math", p.math(p.count - 1))));
    label(
        root,
        "Each challenge clears one ring. Hold the emergency exit for 5 seconds to silence it. Uses"
            + " your default alarm sound and volume.",
        14,
        DIM);
    scroll.post(() -> scroll.scrollTo(0, y));
  }

  String gaps() {
    return Arrays.stream(p.gaps())
        .mapToObj(String::valueOf)
        .collect(java.util.stream.Collectors.joining(" / "));
  }

  void change() {
    if (!editing) Scheduler.save(this, p);
    render();
  }

  void check(String text, boolean value, java.util.function.Consumer<Boolean> consumer) {
    CheckBox b = new CheckBox(this);
    b.setText(text);
    b.setChecked(value);
    b.setMinHeight(dp(48));
    b.setOnCheckedChangeListener(
        (v, x) -> {
          consumer.accept(x);
          change();
        });
    add(root, b);
  }

  void choices(String[] names, int selected, java.util.function.IntConsumer action) {
    LinearLayout row = box(root, true, 0);
    for (int i = 0; i < names.length; i++) {
      int index = i;
      button(row, names[i], selected == i ? MINT : PANEL, () -> action.accept(index));
    }
  }

  void pick(boolean end) {
    int m = (1440 + p.end - (end ? 0 : p.span)) % 1440;
    TimePickerDialog dialog =
        new TimePickerDialog(
            this,
            (v, h, min) -> {
              int t = h * 60 + min;
              if (end) p.end = t;
              else {
                int span = (1440 + p.end - t) % 1440;
                if (span < p.count - 1 || span > 720) {
                  toast("Choose a start " + (p.count - 1) + " to 720 minutes before wake-up.");
                  return;
                }
                if (p.mode == 2 && span != p.span) {
                  p.mode = 1;
                  toast("Switched to shrinking gaps to fit the window.");
                }
                p.span = span;
              }
              change();
            },
            m / 60,
            m % 60,
            android.text.format.DateFormat.is24HourFormat(this));
    dialog.setTitle(end ? "Wake by · moves every ring" : "First ring · keeps wake time");
    dialog.show();
  }

  void custom() {
    EditText field = new EditText(this);
    field.setText(p.custom);
    field.selectAll();
    new AlertDialog.Builder(this)
        .setTitle("Minutes between rings")
        .setMessage("Enter 1–11 gaps, up to 720 minutes total. Wake time stays fixed.")
        .setView(field)
        .setPositiveButton(
            "Apply",
            (d, w) -> {
              int old = p.mode;
              String previous = p.custom;
              p.mode = 2;
              p.custom = field.getText().toString();
              try {
                p.applyCustom();
                change();
              } catch (IllegalArgumentException e) {
                p.mode = old;
                p.custom = previous;
                toast("Enter positive minutes like 10, 5, 2, 1.");
              }
            })
        .setNegativeButton("Cancel", null)
        .show();
  }

  void settings(String action) {
    try {
      startActivity(new Intent(action, Uri.parse("package:" + getPackageName())));
    } catch (ActivityNotFoundException e) {
      startActivity(
          new Intent(
              Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
              Uri.parse("package:" + getPackageName())));
    }
  }

  boolean notifications() {
    NotificationManager n = getSystemService(NotificationManager.class);
    return n.areNotificationsEnabled()
        && n.getNotificationChannel("wake").getImportance() >= NotificationManager.IMPORTANCE_HIGH;
  }

  boolean full() {
    return Build.VERSION.SDK_INT < 34
        || getSystemService(NotificationManager.class).canUseFullScreenIntent();
  }

  void permissions() {
    if (!Scheduler.exact(this))
      button(
          root,
          "Allow exact alarms",
          BLUE,
          () -> settings(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM));
    if (!notifications())
      button(
          root,
          "Enable alarm notifications",
          BLUE,
          () -> {
            if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                    != android.content.pm.PackageManager.PERMISSION_GRANTED
                && !getPreferences(0).getBoolean("asked", false)) {
              getPreferences(0).edit().putBoolean("asked", true).apply();
              requestPermissions(new String[] {android.Manifest.permission.POST_NOTIFICATIONS}, 1);
            } else
              startActivity(
                  new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                      .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())
                      .putExtra(Settings.EXTRA_CHANNEL_ID, "wake"));
          });
    if (!full())
      button(
          root,
          "Allow full-screen alarms",
          BLUE,
          () -> settings(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT));
    if (getSystemService(AudioManager.class).getStreamVolume(AudioManager.STREAM_ALARM) == 0)
      label(root, "Alarm volume is muted. Raise it in Sound settings.", 15, GOLD);
  }

  void arm() {
    if (!notifications() || !full() || !Scheduler.exact(this)) {
      toast("Enable the alarm permissions above first.");
      return;
    }
    ZonedDateTime last = p.next(ZonedDateTime.now(), false);
    ZonedDateTime first = p.steps(last)[0];
    new AlertDialog.Builder(this)
        .setTitle("Start " + day(first) + " at " + time(first) + "?")
        .setMessage(
            "Wake by "
                + day(last)
                + " at "
                + time(last)
                + (p.days == 0 ? " · once" : " · repeats weekly"))
        .setPositiveButton(
            "Arm",
            (d, w) -> {
              if (!first.isAfter(ZonedDateTime.now())) {
                toast("Start time passed. Check the new date.");
                render();
                return;
              }
              Scheduler.save(this, p);
              Scheduler.schedule(this, p, last, 0);
              editing = false;
              render();
            })
        .setNegativeButton("Cancel", null)
        .show();
  }
}
