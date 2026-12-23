package dev.risesteps;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;

public class Challenge extends Ui {
  boolean practice, math, blocked, pinned, finished;
  int level, remaining, expected;
  long generation;
  Handler handler = new Handler(Looper.getMainLooper());
  Random random = new Random();
  Runnable tick =
      new Runnable() {
        public void run() {
          if (finished) return;
          if (Ring.active >= 0 && (practice || generation != Ring.generation)) begin(false);
          else if (!practice && Ring.active < 0) {
            close();
            return;
          }
          handler.postDelayed(this, 250);
        }
      };

  @Override
  protected void onCreate(Bundle b) {
    super.onCreate(b);
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    begin(Ring.active < 0 && getIntent().getBooleanExtra("practice", false));
    handler.post(tick);
  }

  boolean offered;

  @Override
  protected void onPostResume() {
    super.onPostResume();
    if (!practice && !finished && !offered && Scheduler.read(this).pin) {
      offered = true;
      if (getSystemService(ActivityManager.class).getLockTaskModeState()
          == ActivityManager.LOCK_TASK_MODE_NONE) {
        try {
          startLockTask();
          pinned = true;
        } catch (RuntimeException e) {
          toast("Enable app pinning in Android settings.");
        }
      }
    }
  }

  void begin(boolean demo) {
    practice = demo;
    if (!practice && Ring.active < 0) {
      close();
      return;
    }
    generation = Ring.generation;
    Plan p = Scheduler.read(this);
    level = practice ? getIntent().getIntExtra("level", 1) : p.difficulty(Ring.active);
    math = practice ? getIntent().getBooleanExtra("math", true) : p.math(Ring.active);
    blocked = !practice && p.guard;
    if (Build.VERSION.SDK_INT >= 33) {
      if (back != null) getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(back);
      back =
          () -> {
            if (!blocked) close();
          };
      getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, back);
    }
    remaining = math ? 1 + (level - 1) / 2 : 1;
    showRound();
  }

  android.window.OnBackInvokedCallback back;

  @Override
  public void onBackPressed() {
    if (!blocked) close();
  }

  void showRound() {
    page();
    heading(
        practice
            ? "PRACTICE   /   SILENT"
            : "ALARM  " + (Ring.active + 1) + "   /   LEVEL  " + level);
    label(root, math ? "Solve to dismiss" : "Tap in order", 30, LIGHT);
    if (math) question();
    else sequence();
    if (practice) button(root, "End practice", BLUE, this::close);
    else {
      if (Scheduler.read(this).pin)
        button(
            root,
            "Pin this screen",
            BLUE,
            () -> {
              if (getSystemService(ActivityManager.class).getLockTaskModeState() == 0) {
                try {
                  startLockTask();
                  pinned = true;
                } catch (RuntimeException e) {
                  toast("Enable app pinning in Android settings.");
                }
              }
            });
      TextView exit = button(root, "Emergency exit  ·  hold 5s", PANEL, () -> {});
      Runnable escape =
          () -> {
            if (exit.isAttachedToWindow()) dismiss();
          };
      exit.setOnTouchListener(
          (v, e) -> {
            switch (e.getActionMasked()) {
              case MotionEvent.ACTION_DOWN:
                exit.setText("Keep holding to silence…");
                exit.postDelayed(escape, 5000);
                break;
              case MotionEvent.ACTION_UP:
              case MotionEvent.ACTION_CANCEL:
                exit.removeCallbacks(escape);
                exit.setText("Emergency exit  ·  hold 5s");
                break;
            }
            return true;
          });
    }
  }

  void question() {
    int a = 1 + random.nextInt(level == 1 ? 8 : level * 8), b = 1 + random.nextInt(level * 5);
    boolean multiply = level >= 4;
    if (multiply) {
      a = 3 + random.nextInt(2 * level);
      b = 3 + random.nextInt(2 * level);
    }
    int answer = multiply ? a * b : a + b;
    TextView info = label(root, remaining + " left", 16, DIM);
    label(root, a + (multiply ? " × " : " + ") + b, 40, GOLD).setGravity(Gravity.CENTER);
    TextView input = label(root, "", 28, MINT);
    input.setGravity(Gravity.CENTER);
    LinearLayout row = null;
    for (String key : "1 2 3 4 5 6 7 8 9 ⌫ 0 OK".split(" ")) {
      if (row == null || row.getChildCount() == 3) row = box(root, true, 0);
      button(
              row,
              key,
              key.equals("OK") ? MINT : PANEL,
              () -> {
                String s = input.getText().toString();
                if (key.equals("OK")) {
                  if (s.equals("" + answer)) {
                    if (--remaining == 0) dismiss();
                    else showRound();
                  } else {
                    info.setText("Try again  ·  " + remaining + " left");
                    input.setText("");
                  }
                } else if (key.equals("⌫"))
                  input.setText(s.substring(0, Math.max(0, s.length() - 1)));
                else if (s.length() < 4) input.append(key);
              })
          .setMinHeight(dp(57));
    }
  }

  void sequence() {
    int size = level + 3;
    expected = 1;
    TextView prompt = label(root, "Find 1  ·  " + size + " numbers", 19, GOLD);
    List<Integer> numbers = new ArrayList<>();
    for (int i = 1; i <= size; i++) numbers.add(i);
    Collections.shuffle(numbers);
    LinearLayout row = null;
    for (int number : numbers) {
      if (row == null || row.getChildCount() == 3) row = box(root, true, 0);
      TextView tile = button(row, "" + number, PANEL, () -> {});
      tile.setTextSize(24);
      tile.setMinHeight(dp(75));
      tile.setOnClickListener(
          v -> {
            if (number != expected) {
              showRound();
              toast("Start again at 1");
              return;
            }
            v.setAlpha(.25f);
            v.setEnabled(false);
            if (++expected > size) dismiss();
            else prompt.setText("Find " + expected + "  ·  " + size + " numbers");
          });
    }
  }

  void dismiss() {
    if (!practice && generation != Ring.generation) {
      begin(false);
      return;
    }
    if (!practice) stopService(new Intent(this, Ring.class));
    else toast("Practice complete");
    close();
  }

  void close() {
    finished = true;
    if (pinned
        || getSystemService(ActivityManager.class).getLockTaskModeState()
            == ActivityManager.LOCK_TASK_MODE_PINNED)
      try {
        stopLockTask();
      } catch (RuntimeException ignored) {
      }
    finishAndRemoveTask();
  }

  @Override
  protected void onDestroy() {
    handler.removeCallbacksAndMessages(null);
    super.onDestroy();
  }
}
