package dev.risesteps;

import android.content.Context;
import android.media.*;
import android.net.Uri;
import android.os.PowerManager;

final class Tone {
  static final AudioAttributes ALARM =
      new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build();

  static Uri uri(String value) {
    return value.isEmpty()
        ? RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        : Uri.parse(value);
  }

  static String name(Context c, String value) {
    try {
      Uri sound =
          value.isEmpty()
              ? RingtoneManager.getActualDefaultRingtoneUri(c, RingtoneManager.TYPE_ALARM)
              : uri(value);
      if (sound != null) {
        Ringtone ringtone = RingtoneManager.getRingtone(c, sound);
        if (ringtone != null) return ringtone.getTitle(c);
      }
    } catch (RuntimeException ignored) {
    }
    return value.isEmpty() ? "Default unavailable" : "Selected sound unavailable";
  }

  static MediaPlayer prepare(Context c, Uri sound, boolean loop) {
    MediaPlayer player = new MediaPlayer();
    try {
      player.setAudioAttributes(ALARM);
      player.setWakeMode(c, PowerManager.PARTIAL_WAKE_LOCK);
      player.setDataSource(c, sound);
      player.setLooping(loop);
      player.prepare();
      return player;
    } catch (Exception e) {
      player.release();
      return null;
    }
  }

  static MediaPlayer play(Context c, String tone, boolean loop) {
    for (Uri candidate :
        new Uri[] {
          uri(tone), uri(""), RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        }) {
      MediaPlayer player = prepare(c, candidate, loop);
      if (player != null) {
        try {
          player.start();
          return player;
        } catch (RuntimeException e) {
          player.release();
        }
      }
    }
    return null;
  }
}
