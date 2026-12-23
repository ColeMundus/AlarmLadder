package dev.risesteps;

import android.app.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.time.format.*;
import java.util.*;

abstract class Ui extends Activity {
  static final int BG = 0xff101922,
      PANEL = 0xff1b2a37,
      LIGHT = 0xfff7f8fa,
      DIM = 0xffaec0cc,
      GOLD = 0xffffbc7c,
      MINT = 0xff93e2cd,
      BLUE = 0xff293d4e;
  LinearLayout root;
  ScrollView scroll;

  int dp(int n) {
    return Math.round(n * getResources().getDisplayMetrics().density);
  }

  void page() {
    scroll = new ScrollView(this);
    scroll.setBackgroundColor(BG);
    scroll.setFillViewport(true);
    scroll.setOnApplyWindowInsetsListener(
        (v, in) -> {
          v.setPadding(
              in.getSystemWindowInsetLeft(),
              in.getSystemWindowInsetTop(),
              in.getSystemWindowInsetRight(),
              in.getSystemWindowInsetBottom());
          return in;
        });
    root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setPadding(dp(18), dp(18), dp(18), dp(32));
    scroll.addView(root);
    setContentView(scroll);
  }

  GradientDrawable shape(int color, int radius) {
    GradientDrawable d = new GradientDrawable();
    d.setColor(color);
    d.setCornerRadius(dp(radius));
    return d;
  }

  LinearLayout box(LinearLayout parent, boolean horizontal, int color) {
    LinearLayout l = new LinearLayout(this);
    l.setOrientation(horizontal ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
    l.setGravity(Gravity.CENTER_VERTICAL);
    if (color != 0) {
      l.setBackground(shape(color, 20));
      l.setPadding(dp(12), dp(10), dp(12), dp(10));
    }
    add(parent, l);
    return l;
  }

  void add(LinearLayout parent, View child) {
    boolean h = parent.getOrientation() == LinearLayout.HORIZONTAL;
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(h ? 0 : -1, -2, h ? 1 : 0);
    lp.setMargins(dp(2), dp(3), dp(2), dp(3));
    parent.addView(child, lp);
  }

  TextView label(LinearLayout parent, String text, int size, int color) {
    TextView v = new TextView(this);
    v.setText(text);
    v.setTextSize(size);
    v.setTextColor(color);
    if (size >= 20) v.setTypeface(Typeface.DEFAULT_BOLD);
    add(parent, v);
    return v;
  }

  TextView button(LinearLayout parent, String title, int color, Runnable action) {
    TextView b = label(parent, title, 15, color == GOLD || color == MINT ? BG : LIGHT);
    b.setGravity(Gravity.CENTER);
    b.setTypeface(Typeface.DEFAULT_BOLD);
    b.setMinHeight(dp(48));
    b.setBackground(
        new RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x33ffffff), shape(color, 15), null));
    b.setOnClickListener(v -> action.run());
    return b;
  }

  void heading(String text) {
    TextView v = label(root, text, 13, MINT);
    v.setPadding(0, dp(13), 0, dp(4));
    v.setLetterSpacing(.09f);
  }

  String time(ZonedDateTime t) {
    return t.format(
        DateTimeFormatter.ofPattern(
            android.text.format.DateFormat.is24HourFormat(this) ? "HH:mm" : "h:mm a", Locale.US));
  }

  String day(ZonedDateTime t) {
    return t.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US));
  }

  void toast(String msg) {
    Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
  }
}
