package dev.risesteps;

import java.time.*;
import java.util.*;

public class PlanTest {
  public static void main(String[] args) {
    Plan p = new Plan();
    assert p.game(0) == 3 && p.game(1) == 2 && p.game(2) == 1;
    Plan weekend = p.duplicate();
    weekend.days = 96;
    weekend.type = 2;
    assert p.days == 0 && p.type == 0 && weekend.game(5) == 2;
    assert weekend
            .next(ZonedDateTime.parse("2026-12-23T00:55:00-06:00[America/Chicago]"), false)
            .getDayOfWeek()
        == DayOfWeek.SATURDAY;
    p.mode = 2;
    p.applyCustom();
    assert Arrays.equals(p.gaps(), new int[] {10, 5, 2, 1});
    assert p.span == 18 && p.count == 5;
    p.end = 5;
    p.days = 1;
    ZonedDateTime sunday = ZonedDateTime.parse("2026-12-20T23:45:00-06:00[America/Chicago]");
    ZonedDateTime monday = p.next(sunday, false);
    assert monday.equals(sunday.plusMinutes(20));
    assert p.steps(monday)[0].equals(sunday.plusMinutes(2));
    assert p.next(sunday.plusMinutes(3), false).equals(monday.plusWeeks(1));
    assert p.next(sunday.plusMinutes(3), true).equals(monday);
    p.mode = 0;
    p.span = 10;
    assert Arrays.equals(p.gaps(), new int[] {3, 3, 2, 2});
    for (int mode = 0; mode <= 1; mode++) {
      p.mode = mode;
      for (p.count = 2; p.count <= 12; p.count++) {
        for (p.span = p.count - 1; p.span <= 720; p.span++) {
          int[] g = p.gaps();
          assert g.length == p.count - 1;
          assert Arrays.stream(g).sum() == p.span;
          assert Arrays.stream(g).min().getAsInt() > 0;
          for (int i = 1; i < g.length; i++) assert g[i] <= g[i - 1];
          if (mode == 0) assert g[0] - g[g.length - 1] <= 1;
        }
      }
    }
    System.out.println("Plan tests passed");
  }
}
