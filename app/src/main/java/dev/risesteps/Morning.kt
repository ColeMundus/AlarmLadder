package dev.risesteps

import android.app.Activity
import android.content.Intent
import android.media.*
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

@Composable
internal fun Morning(
    p: Plan,
    times: Array<ZonedDateTime>,
    is24: Boolean,
    next: Long,
    practice: (Int) -> Unit,
) {
    val fmt = DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm", Locale.US)
    val samePeriod = times.first().hour / 12 == times.last().hour / 12
    fun period(t: ZonedDateTime) = if (is24) "" else if (t.hour < 12) "AM" else "PM"
    Row(
        Modifier.fillMaxWidth().padding(start = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Your morning", style = type.titleMedium, modifier = Modifier.weight(1f))
        TextButton(onClick = { practice(p.count - 1) }) { Text("Practice") }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val tile =
            (if (!samePeriod && !is24) 82 else 57) *
                LocalDensity.current.fontScale.coerceAtLeast(1f)
        val maxColumns = (maxWidth.value / tile).toInt().coerceIn(1, 6)
        val rows = (times.size + maxColumns - 1) / maxColumns
        val columns = (times.size + rows - 1) / rows
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            times.indices.chunked(columns).forEach { line ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (i in line) {
                        val t = times[i]
                        val game = p.game(i)
                        val label = listOf("", "Math", "Memory", "Pairs")[game]
                        val level = p.difficulty(i)
                        val time = t.format(fmt)
                        val final = i == p.count - 1
                        val past = t.toInstant().toEpochMilli() < next
                        Surface(
                            onClick = { practice(i) },
                            modifier =
                                Modifier.weight(1f).semantics {
                                    contentDescription =
                                        "Practice $time ${period(t)}, $label level $level"
                                },
                            shape = RoundedCornerShape(16.dp),
                            color = if (final) colors.primaryContainer else colors.surfaceContainer,
                            contentColor =
                                if (past) colors.outline
                                else if (final) colors.onPrimaryContainer else colors.onSurface,
                        ) {
                            Column(
                                Modifier.padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    time +
                                        if (!is24 && (!samePeriod || i == 0)) " ${period(t)}"
                                        else "",
                                    style = type.labelLarge,
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        when (game) {
                                            1 -> Icons.Rounded.Calculate
                                            2 -> Icons.Rounded.GridView
                                            else -> Icons.Rounded.Style
                                        },
                                        null,
                                        Modifier.size(15.dp),
                                    )
                                    Text("L$level", style = type.labelMedium)
                                }
                            }
                        }
                    }
                    repeat(columns - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
    Spacer(Modifier.height(16.dp))
}

@Composable
internal fun SoundSettings(tone: String, title: String, save: (String) -> Unit) {
    val context = LocalContext.current
    val audio = context.getSystemService(AudioManager::class.java)
    val volume = audio.getStreamVolume(AudioManager.STREAM_ALARM)
    val max = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    fun stop() {
        player?.release()
        player = null
    }
    DisposableEffect(Unit) { onDispose { stop() } }
    LaunchedEffect(player) {
        if (player != null) {
            delay(4000)
            stop()
        }
    }
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result
            ->
            if (result.resultCode == Activity.RESULT_OK) {
                val uri =
                    result.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
                if (uri != null) {
                    val check = Tone.prepare(context, uri, false)
                    if (check != null) {
                        check.release()
                        save(if (RingtoneManager.isDefault(uri)) "" else uri.toString())
                    } else
                        Toast.makeText(
                                context,
                                "Couldn’t open that sound. Your previous sound is unchanged.",
                                Toast.LENGTH_LONG,
                            )
                            .show()
                }
            }
        }
    Text("Alarm sound", style = type.headlineMedium)
    Group {
        Setting(
            Icons.Rounded.MusicNote,
            title,
            if (tone.isEmpty()) "System default" else "This preset",
            {
                stop()
                val intent =
                    Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, Tone.uri(""))
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Tone.uri(tone))
                runCatching { picker.launch(intent) }
                    .onFailure {
                        Toast.makeText(
                                context,
                                "No system sound picker available",
                                Toast.LENGTH_LONG,
                            )
                            .show()
                    }
            },
        ) {
            Icon(Icons.Rounded.ChevronRight, "Choose sound")
        }
        Setting(
            Icons.Rounded.VolumeUp,
            "Alarm volume  ·  $volume/$max",
            "Shared by all alarms on your phone",
            {
                stop()
                context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS))
            },
        ) {
            Icon(Icons.Rounded.OpenInNew, null)
        }
    }
    FilledTonalButton(
        onClick = {
            if (player != null) stop()
            else {
                player = Tone.play(context, tone, false)
                if (player == null)
                    Toast.makeText(context, "No playable alarm sound", Toast.LENGTH_LONG).show()
            }
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Icon(if (player == null) Icons.Rounded.PlayArrow else Icons.Rounded.Stop, null)
        Text(if (player == null) "Preview for 4 seconds" else "Stop preview")
    }
    if (tone.isNotEmpty())
        TextButton(
            onClick = {
                stop()
                save("")
            }
        ) {
            Text("Use system default")
        }
    Text(
        "Sound changes save immediately. If a sound is unavailable, RiseSteps tries the system alarm and then the ringtone.",
        style = type.bodyMedium,
    )
}
