package dev.risesteps;

import java.time.*;
import java.util.*;

final class Plan implements java.io.Serializable, Cloneable {
  Plan duplicate() {
    try {
      return (Plan) super.clone();
    } catch (CloneNotSupportedException e) {
      throw new AssertionError(e);
    }
  }

  int end = 420, span = 18, count = 5, mode = 2, days = 0, level = 1, type = 0;
  String custom = "10, 5, 2, 1";
  String tone = "";
  int verifyMinutes = 0, responseSeconds = 60;
  boolean pin = false, guard = true;

  int[] gaps() {
    if (mode == 2) {
      String[] parts = custom.trim().split("[, ]+");
      if (parts.length < 1 || parts.length > 11) throw new IllegalArgumentException();
      int[] result = new int[parts.length];
      int total = 0;
      for (int i = 0; i < parts.length; i++) {
        int n = Integer.parseInt(parts[i]);
        if (n < 1 || n > 720) throw new IllegalArgumentException();
        total += n;
        result[i] = n;
      }
      if (total > 720) throw new IllegalArgumentException();
      return result;
    }
    int n = count - 1;
    int[] result = new int[n];
    double sum = 0, cumulative = 0;
    for (int i = 0; i < n; i++) sum += weight(i, n);
    int previous = 0;
    for (int i = 0; i < n; i++) {
      cumulative += weight(i, n);
      int target = (int) Math.round((span - n) * cumulative / sum);
      result[i] = 1 + target - previous;
      previous = target;
    }
    // Put any longer gaps first, including extra minutes from rounding.
    Arrays.sort(result);
    for (int i = 0; i < n / 2; i++) {
      int temp = result[i];
      result[i] = result[n - 1 - i];
      result[n - 1 - i] = temp;
    }
    return result;
  }

  private double weight(int i, int n) {
    return mode == 0 ? 1 : Math.pow(10.0, -i / Math.max(1.0, n - 1));
  }

  void applyCustom() {
    int[] g = gaps();
    count = g.length + 1;
    span = Arrays.stream(g).sum();
  }

  // Weekday belongs to the final alarm, even if the first ring is yesterday.
  ZonedDateTime next(ZonedDateTime now, boolean includeStarted) {
    for (int i = 0; i <= 8; i++) {
      LocalDate d = now.toLocalDate().plusDays(i);
      if (days != 0 && (days & (1 << (d.getDayOfWeek().getValue() - 1))) == 0) continue;
      ZonedDateTime last = d.atTime(end / 60, end % 60).atZone(now.getZone());
      if (last.minusMinutes(includeStarted ? 0 : span).isAfter(now)) return last;
    }
    throw new IllegalStateException();
  }

  ZonedDateTime[] steps(ZonedDateTime last) {
    int[] g = gaps();
    ZonedDateTime[] times = new ZonedDateTime[count];
    times[count - 1] = last;
    for (int i = count - 2; i >= 0; i--) times[i] = times[i + 1].minusMinutes(g[i]);
    return times;
  }

  int difficulty(int i) {
    return Math.min(7, level + i);
  }

  int game(int i) {
    return type == 0 ? new int[] {3, 2, 1}[Math.floorMod(i, 3)] : type;
  }
}
