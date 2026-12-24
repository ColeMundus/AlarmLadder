package dev.risesteps

import android.app.Activity
import android.content.Intent
import android.media.*
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

@Composable
internal fun WakeTime(last: ZonedDateTime, is24: Boolean, edit: () -> Unit) {
    Surface(
        onClick = edit,
        color = colors.surface,
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.padding(top = 18.dp, bottom = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Wake by", style = type.titleMedium)
                Spacer(Modifier.width(7.dp))
                Icon(Icons.Rounded.Edit, null, Modifier.size(16.dp))
            }
            BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                val fmt = DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm", Locale.US)
                val clock = last.format(fmt)
                val size =
                    minOf(
                        92f,
                        maxWidth.value /
                            (clock.length * .56f + if (is24) 0f else .8f) /
                            LocalDensity.current.fontScale,
                    )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        clock,
                        fontSize = size.sp,
                        letterSpacing = (-3).sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.primary,
                    )
                    if (!is24) {
                        Spacer(Modifier.width(9.dp))
                        Text(
                            if (last.hour < 12) "AM" else "PM",
                            style = type.headlineSmall,
                            fontWeight = FontWeight.Medium,
                            color = colors.primary,
                        )
                    }
                }
            }
            Text(
                last.format(DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.US)),
                style = type.bodyLarge,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun OptionRow(icon: ImageVector, title: String, detail: String, open: () -> Unit) {
    Surface(onClick = open, color = colors.surfaceContainer) {
        Row(
            Modifier.fillMaxWidth()
                .heightIn(min = 62.dp)
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, Modifier.size(22.dp), tint = colors.primary)
            Spacer(Modifier.width(14.dp))
            Text(title, modifier = Modifier.weight(1.1f), style = type.bodyLarge)
            Text(
                detail,
                style = type.bodyMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.weight(1f),
                textAlign = androidx.compose.ui.text.style.TextAlign.End,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(6.dp))
            Icon(
                Icons.Rounded.ChevronRight,
                null,
                Modifier.size(18.dp),
                tint = colors.onSurfaceVariant,
            )
        }
    }
}

// Do not pass leftover horizontal drag or fling velocity to the preset pager at either end.
private object RailBoundary : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) =
        Offset(available.x, 0f)

    override suspend fun onPostFling(consumed: Velocity, available: Velocity) =
        Velocity(available.x, 0f)
}

// Draw in the card's own Material color. Read scroll offsets only in the draw phase.
private fun Modifier.fadingEdges(state: LazyListState, background: Color) = drawWithContent {
    drawContent()
    val info = state.layoutInfo
    val end = info.visibleItemsInfo.lastOrNull() ?: return@drawWithContent
    val fade = minOf(30.dp.toPx(), size.width * .22f)
    fun edge(start: Boolean, hidden: Float) {
        if (hidden <= 0f) return
        val left = start == (layoutDirection == LayoutDirection.Ltr)
        val tint = background.copy(alpha = (hidden / fade).coerceIn(0f, 1f))
        val x = if (left) 0f else size.width - fade
        val gradient =
            Brush.horizontalGradient(
                listOf(tint, tint.copy(alpha = .82f * tint.alpha), tint.copy(alpha = 0f)),
                startX = if (left) 0f else size.width,
                endX = if (left) fade else x,
            )
        drawRect(gradient, topLeft = Offset(x, 0f), size = Size(fade, size.height))
    }
    if (state.canScrollBackward)
        edge(
            true,
            if (state.firstVisibleItemIndex == 0) state.firstVisibleItemScrollOffset.toFloat()
            else fade,
        )
    if (state.canScrollForward)
        edge(
            false,
            if (end.index == info.totalItemsCount - 1)
                (end.offset + end.size - info.viewportEndOffset).toFloat()
            else fade,
        )
}

@Composable
internal fun Morning(
    p: Plan,
    times: Array<ZonedDateTime>,
    is24: Boolean,
    next: Long,
    practice: (Int) -> Unit,
) {
    val periods = !is24 && times.first().hour / 12 != times.last().hour / 12
    val fmt =
        DateTimeFormatter.ofPattern(
            if (is24) "HH:mm" else if (periods) "h:mm a" else "h:mm",
            Locale.US,
        )
    Surface(shape = RoundedCornerShape(28.dp), color = colors.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 14.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Your morning", style = type.titleMedium, modifier = Modifier.weight(1f))
                Text("${p.span} min", style = type.labelLarge, color = colors.primary)
            }
            Spacer(Modifier.height(12.dp))
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                // Keep the tap area at least 48 dp wide and allow for longer time formats.
                val labelWidth =
                    when {
                        periods -> 82f
                        is24 || times.any { it.hour % 12 !in 1..9 } -> 54f
                        else -> 46f
                    }
                val minWidth = maxOf(50f, labelWidth * LocalDensity.current.fontScale)
                val capacity = (maxWidth.value / minWidth).toInt().coerceIn(1, 6)
                val scroll = times.size > capacity
                // Show a partial next item without stretching short schedules across the card.
                val slots =
                    if (scroll) ((maxWidth.value / minWidth - .5f).toInt() + .5f).coerceIn(1f, 6.5f)
                    else times.size.toFloat()
                val width =
                    with(LocalDensity.current) {
                        val limit = if (scroll) maxWidth else maxOf(62.dp, minWidth.dp)
                        minOf(limit, (constraints.maxWidth / slots).toInt().toDp())
                    }
                val state = rememberLazyListState()
                LaunchedEffect(next, times.size, capacity) {
                    val upcoming =
                        times
                            .indexOfFirst { it.toInstant().toEpochMilli() >= next }
                            .coerceAtLeast(0)
                    state.scrollToItem(if (scroll) upcoming else 0)
                }
                LazyRow(
                    state = state,
                    modifier =
                        Modifier.fillMaxWidth()
                            .then(
                                if (scroll)
                                    Modifier.nestedScroll(RailBoundary)
                                        .fadingEdges(state, colors.surfaceContainer)
                                else Modifier
                            ),
                    horizontalArrangement = Arrangement.Center,
                    userScrollEnabled = scroll,
                    flingBehavior =
                        rememberSnapFlingBehavior(state, snapPosition = SnapPosition.Start),
                ) {
                    items(times.size) { i ->
                        val game = p.game(i)
                        val time = times[i].format(fmt)
                        val level = p.difficulty(i)
                        val label = listOf("", "Math", "Memory", "Pairs")[game]
                        val final = i == times.lastIndex
                        val past = times[i].toInstant().toEpochMilli() < next
                        Column(
                            Modifier.width(width)
                                .clickable(onClickLabel = "Practice $label") { practice(i) }
                                .semantics { contentDescription = "$time, $label level $level" },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                HorizontalDivider(
                                    Modifier.fillMaxWidth(if (i == 0 || final) .5f else 1f)
                                        .align(
                                            when {
                                                i == 0 -> Alignment.CenterEnd
                                                final -> Alignment.CenterStart
                                                else -> Alignment.Center
                                            }
                                        ),
                                    color = colors.outlineVariant,
                                    thickness = 2.dp,
                                )
                                Surface(
                                    shape = CircleShape,
                                    color =
                                        when {
                                            final -> colors.primary
                                            past -> colors.surfaceContainerHighest
                                            else -> colors.secondaryContainer
                                        },
                                ) {
                                    Icon(
                                        when (game) {
                                            1 -> Icons.Rounded.Calculate
                                            2 -> Icons.Rounded.GridView
                                            else -> Icons.Rounded.Style
                                        },
                                        null,
                                        Modifier.padding(10.dp).size(20.dp),
                                    )
                                }
                            }
                            Spacer(Modifier.height(5.dp))
                            Text(
                                time,
                                style = type.titleMedium,
                                color = if (past) colors.outline else colors.onSurface,
                            )
                            Text(
                                "Lv $level",
                                style = type.labelMedium,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(18.dp))
}

@Composable
internal fun SoundSettings(tone: String, title: String, test: () -> Unit, save: (String) -> Unit) {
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
    OutlinedButton(
        onClick = {
            stop()
            test()
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text("Test alarm in 1 minute")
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
        "Sound changes save immediately. If a sound is unavailable, Alarm Ladder tries the system alarm and then the ringtone.",
        style = type.bodyMedium,
    )
}
