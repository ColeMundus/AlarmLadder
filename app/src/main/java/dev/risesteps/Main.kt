@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package dev.risesteps

import android.app.NotificationManager
import android.content.*
import android.media.AudioManager
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.*
import androidx.activity.compose.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

private enum class Sheet {
    Wake,
    Start,
    Rhythm,
    Days,
    Tasks,
    Settings,
    Arm,
    Off,
    None,
}

private val modes = listOf("Even", "Shrinking", "Custom")
private val tasks = listOf("Mixed", "Math", "Tap order")

private fun ZonedDateTime.day() = format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US))

private fun Plan.repeatLabel() =
    when (days) {
        0 -> "Once"
        31 -> "Weekdays"
        96 -> "Weekends"
        127 -> "Every day"
        else ->
            listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
                .filterIndexed { i, _ -> days and (1 shl i) != 0 }
                .joinToString(", ")
    }

class Main : ComponentActivity() {
    private var refresh by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Ring.channel(this)
        setContent { RiseTheme { Home() } }
    }

    override fun onResume() {
        super.onResume()
        refresh++
        if (Ring.active >= 0) startActivity(Intent(this, Challenge::class.java))
    }

    private fun message(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    private fun clock(t: ZonedDateTime) =
        DateFormat.getTimeFormat(this).format(java.util.Date.from(t.toInstant()))

    private fun practice(p: Plan) {
        startActivity(
            Intent(this, Challenge::class.java)
                .putExtra("practice", true)
                .putExtra("level", p.difficulty(p.count - 1))
                .putExtra("math", p.math(p.count - 1))
        )
    }

    private fun permission(): Pair<String, () -> Unit>? {
        val n = getSystemService(NotificationManager::class.java)
        fun open(action: String) = startActivity(Intent(action, Uri.parse("package:$packageName")))
        if (!Scheduler.exact(this))
            return "Allow exact alarms" to { open(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM) }
        if (
            !n.areNotificationsEnabled() ||
                n.getNotificationChannel("wake").importance < NotificationManager.IMPORTANCE_HIGH
        )
            return "Enable alarm notifications" to
                {
                    if (
                        Build.VERSION.SDK_INT >= 33 &&
                            !n.areNotificationsEnabled() &&
                            !getPreferences(0).getBoolean("asked", false)
                    ) {
                        getPreferences(0).edit().putBoolean("asked", true).apply()
                        requestPermissions(
                            arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),
                            1,
                        )
                    } else
                        startActivity(
                            Intent(
                                    if (n.areNotificationsEnabled())
                                        Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS
                                    else Settings.ACTION_APP_NOTIFICATION_SETTINGS
                                )
                                .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                                .putExtra(Settings.EXTRA_CHANNEL_ID, "wake")
                        )
                }
        if (Build.VERSION.SDK_INT >= 34 && !n.canUseFullScreenIntent())
            return "Allow full-screen alarms" to
                {
                    open(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT)
                }
        return null
    }

    @Composable
    private fun Home() {
        var sheet by rememberSaveable { mutableStateOf(Sheet.None) }
        var draft by rememberSaveable { mutableStateOf<Plan?>(null) }
        var now by remember { mutableStateOf(ZonedDateTime.now()) }
        LaunchedEffect(refresh) {
            while (true) {
                if (Ring.active >= 0 && hasWindowFocus())
                    startActivity(Intent(this@Main, Challenge::class.java))
                now = ZonedDateTime.now().withSecond(0).withNano(0)
                delay(1500)
            }
        }
        val prefs = Scheduler.prefs(this)
        val next = prefs.getLong("next", 0)
        val armed = next != 0L
        val p = draft ?: Scheduler.read(this)
        fun edit(change: Plan.() -> Unit) {
            draft = p.duplicate().apply(change)
            if (!armed) Scheduler.save(this, draft)
        }
        val last =
            if (armed && draft == null) Scheduler.date(prefs.getLong("last", 0))
            else p.next(now, false)
        val times = p.steps(last)
        val first = times.first()
        val required = remember(refresh) { permission() }
        val gaps = p.gaps().joinToString("  ·  ")
        val nextRing = if (armed) Scheduler.date(next) else first
        val is24 = DateFormat.is24HourFormat(this)
        val close = { sheet = Sheet.None }
        Scaffold(
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text("RiseSteps", style = type.titleLarge, fontWeight = FontWeight.Medium)
                    },
                    navigationIcon = {
                        IconButton(onClick = { practice(p) }) {
                            Icon(Icons.Rounded.PlayCircleOutline, "Practice final challenge")
                        }
                    },
                    actions = {
                        IconButton(onClick = { sheet = Sheet.Settings }) {
                            Icon(Icons.Rounded.Tune, "Dismissal settings")
                        }
                    },
                )
            },
            bottomBar = {
                Surface(tonalElevation = 2.dp) {
                    Row(
                        Modifier.navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (armed && draft != null)
                            OutlinedButton(
                                onClick = { draft = null },
                                modifier = Modifier.height(58.dp),
                            ) {
                                Text("Discard")
                            }
                        val off = armed && draft == null
                        Button(
                            onClick = {
                                if (required != null && !off) required.second()
                                else sheet = if (off) Sheet.Off else Sheet.Arm
                            },
                            modifier = Modifier.weight(1f).height(58.dp),
                            colors =
                                if (off) ButtonDefaults.filledTonalButtonColors()
                                else ButtonDefaults.buttonColors(),
                        ) {
                            Icon(if (off) Icons.Rounded.AlarmOff else Icons.Rounded.AlarmOn, null)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                when {
                                    off -> "Turn off alarms"
                                    required != null -> required.first
                                    armed -> "Update alarms"
                                    else -> "Arm ${p.count} alarms"
                                },
                                style = type.titleMedium,
                            )
                        }
                    }
                }
            },
        ) { padding ->
            Column(
                Modifier.padding(padding)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier.widthIn(max = 600.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(36.dp))
                        .clickable { sheet = Sheet.Wake }
                ) {
                    Dawn(Modifier.matchParentSize())
                    Column(Modifier.padding(start = 24.dp, top = 22.dp, bottom = 78.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Wake by",
                                style = type.titleMedium,
                                color = colors.onPrimaryContainer,
                            )
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                Icons.Rounded.Edit,
                                null,
                                Modifier.size(16.dp),
                                tint = colors.onPrimaryContainer,
                            )
                        }
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                last.format(
                                    DateTimeFormatter.ofPattern(
                                        if (is24) "HH:mm" else "h:mm",
                                        Locale.US,
                                    )
                                ),
                                fontSize = if (is24 || last.hour % 12 !in 1..9) 62.sp else 76.sp,
                                letterSpacing = (-3).sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.onPrimaryContainer,
                            )
                            if (!is24)
                                Text(
                                    if (last.hour < 12) "AM" else "PM",
                                    Modifier.padding(start = 6.dp, bottom = 12.dp),
                                    style = type.titleLarge,
                                    color = colors.onPrimaryContainer,
                                )
                        }
                    }
                }
                Row(
                    Modifier.padding(vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Alarm, null, Modifier.size(19.dp), tint = colors.primary)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        (if (armed) "Next" else "First ring") +
                            "  ${clock(nextRing)}  ·  ${nextRing.day()}",
                        style = type.bodyMedium,
                    )
                }
                if (armed && draft != null)
                    Text(
                        "Current alarms stay on until you update.",
                        color = colors.primary,
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                if (
                    getSystemService(AudioManager::class.java)
                        .getStreamVolume(AudioManager.STREAM_ALARM) == 0
                )
                    TextButton(
                        onClick = { startActivity(Intent(Settings.ACTION_SOUND_SETTINGS)) }
                    ) {
                        Text("Alarm muted • Open sound settings", color = colors.error)
                    }
                Group {
                    fun go(s: Sheet) = { sheet = s }
                    val arrow: @Composable () -> Unit = { Icon(Icons.Rounded.ChevronRight, null) }
                    Setting(
                        Icons.Rounded.Timeline,
                        "Alarm spacing",
                        "${p.count} alarms in ${p.span} min  ·  ${modes[p.mode]}",
                        go(Sheet.Rhythm),
                        arrow,
                    )
                    Setting(
                        Icons.Rounded.EventRepeat,
                        "Repeat",
                        p.repeatLabel(),
                        go(Sheet.Days),
                        arrow,
                    )
                    Setting(
                        Icons.Rounded.Extension,
                        "Challenges",
                        "${tasks[p.type]}  ·  Levels ${p.level}–${p.difficulty(p.count-1)}",
                        go(Sheet.Tasks),
                        arrow,
                    )
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp, start = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Your morning", Modifier.weight(1f), style = type.titleLarge)
                    TextButton(onClick = { practice(p) }) { Text("Practice") }
                }
                times.forEachIndexed { i, t ->
                    val final = i == p.count - 1
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.width(24.dp).height(42.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            VerticalDivider(
                                Modifier.padding(
                                    top = if (i == 0) 21.dp else 0.dp,
                                    bottom = if (final) 21.dp else 0.dp,
                                ),
                                color = colors.outlineVariant,
                                thickness = 2.dp,
                            )
                            Surface(
                                Modifier.size(if (final) 18.dp else 12.dp),
                                shape = CircleShape,
                                color = if (final) colors.primary else colors.secondaryContainer,
                                border = BorderStroke(2.dp, colors.primary),
                            ) {}
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            clock(t),
                            style = type.titleMedium,
                            modifier = Modifier.weight(1f),
                            color =
                                if (t.toInstant().toEpochMilli() < next) colors.outline
                                else colors.onSurface,
                        )
                        Text(
                            if (p.math(i)) "Math" else "Tap order",
                            style = type.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            "Lv ${p.difficulty(i)}",
                            style = type.labelLarge,
                            color = colors.primary,
                        )
                    }
                }
                Spacer(Modifier.height(28.dp))
            }
        }
        when (sheet) {
            Sheet.None -> Unit
            Sheet.Wake,
            Sheet.Start -> {
                val wake = sheet == Sheet.Wake
                val initial = if (wake) p.end else (1440 + p.end - p.span) % 1440
                ClockDialog(initial, is24, wake, close) { value ->
                    val span = (p.end - value + 1440) % 1440
                    if (!wake && span !in p.count - 1..720)
                        message("Choose a start ${p.count-1} to 720 minutes before wake-up.")
                    else {
                        if (wake) edit { end = value }
                        else
                            edit {
                                if (mode == 2 && span != this.span) mode = 1
                                this.span = span
                            }
                        sheet = if (wake) Sheet.None else Sheet.Rhythm
                    }
                }
            }
            Sheet.Arm,
            Sheet.Off -> {
                val off = sheet == Sheet.Off
                AlertDialog(
                    onDismissRequest = close,
                    icon = { Icon(Icons.Rounded.Alarm, null) },
                    title = { Text(if (off) "Turn off alarms?" else "Start at ${clock(first)}?") },
                    text = {
                        Text(
                            if (off) "Your wake window and preferences will be saved."
                            else
                                "${first.day()} at ${clock(first)} → ${last.day()} at ${clock(last)}\n${p.count} alarms  ·  ${p.repeatLabel()}"
                        )
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                if (off) Scheduler.cancel(this)
                                else if (
                                    first.isAfter(ZonedDateTime.now()) && permission() == null
                                ) {
                                    Scheduler.save(this, p)
                                    Scheduler.schedule(this, p, last, 0)
                                } else {
                                    message("Check your start time and permissions.")
                                    close()
                                    return@TextButton
                                }
                                draft = null
                                close()
                            }
                        ) {
                            Text(if (off) "Turn off" else "Arm alarms")
                        }
                    },
                    dismissButton = { TextButton(onClick = close) { Text("Cancel") } },
                )
            }
            else ->
                ModalBottomSheet(
                    onDismissRequest = close,
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                ) {
                    Column(
                        Modifier.fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 22.dp)
                            .imePadding(),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        when (sheet) {
                            Sheet.Rhythm -> {
                                Text("Alarm spacing", style = type.headlineMedium)
                                Options(modes, p.mode) {
                                    edit {
                                        mode = it
                                        if (mode == 2) applyCustom()
                                    }
                                }
                                if (p.mode == 2) {
                                    GapEditor(p.custom) { value ->
                                        edit {
                                            custom = value
                                            applyCustom()
                                        }
                                    }
                                } else {
                                    Group {
                                        Setting(
                                            Icons.Rounded.AccessTime,
                                            "First ring",
                                            clock(first),
                                            { sheet = Sheet.Start },
                                        ) {
                                            Icon(Icons.Rounded.Edit, null)
                                        }
                                    }
                                    Text("${p.count} alarms", style = type.titleMedium)
                                    val max = minOf(12, p.span + 1)
                                    if (max > 2)
                                        Slider(
                                            p.count.toFloat(),
                                            { edit { count = it.toInt() } },
                                            valueRange = 2f..max.toFloat(),
                                            steps = max - 3,
                                        )
                                    Text("Gaps in minutes\n$gaps", color = colors.onSurfaceVariant)
                                }
                                Text(
                                    "${clock(first)} → ${clock(last)}   ·   ${p.span} min",
                                    style = type.titleMedium,
                                    color = colors.primary,
                                )
                            }
                            Sheet.Days -> {
                                Text("Repeat", style = type.headlineMedium)
                                Text(p.repeatLabel(), color = colors.primary)
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    "MTWTFSS"
                                        .forEachIndexed { i, ch ->
                                            val bit = 1 shl i
                                            val selected = p.days and bit != 0
                                            Surface(
                                                selected = selected,
                                                onClick = { edit { days = days xor bit } },
                                                shape = CircleShape,
                                                color =
                                                    if (selected) colors.primary
                                                    else colors.surfaceContainerHighest,
                                                modifier =
                                                    Modifier.weight(1f)
                                                        .padding(2.dp)
                                                        .aspectRatio(1f),
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Text(ch.toString())
                                                }
                                            }
                                        }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("Once" to 0, "Weekdays" to 31, "Daily" to 127).forEach {
                                        (name, mask) ->
                                        FilterChip(
                                            p.days == mask,
                                            { edit { days = mask } },
                                            { Text(name) },
                                        )
                                    }
                                }
                                Text("Days apply to the final wake time.", style = type.bodyMedium)
                            }
                            Sheet.Tasks -> {
                                Text("Challenges", style = type.headlineMedium)
                                Options(tasks, p.type) { edit { type = it } }
                                Text("Starting difficulty", style = type.titleMedium)
                                Options(listOf("Gentle", "Standard", "Hard"), p.level - 1) {
                                    edit { level = it + 1 }
                                }
                                Text(
                                    "Each ring raises the difficulty by one level, up to level 7. Mixed alternates math and ordered taps."
                                )
                                FilledTonalButton(onClick = { practice(p) }) {
                                    Text("Practice final challenge silently")
                                }
                            }
                            Sheet.Settings -> {
                                Text("Dismissal settings", style = type.headlineMedium)
                                Group {
                                    Setting(
                                        Icons.Rounded.Lock,
                                        "Block Back",
                                        "Stay on the challenge screen",
                                        { edit { guard = !guard } },
                                    ) {
                                        Switch(p.guard, null)
                                    }
                                    Setting(
                                        Icons.Rounded.PushPin,
                                        "Screen pinning",
                                        "Ask Android to pin each challenge",
                                        { edit { pin = !pin } },
                                    ) {
                                        Switch(p.pin, null)
                                    }
                                }
                                Text(
                                    "Enable app pinning in Android settings first. You can still use the system unpin gesture."
                                )
                                Text(
                                    "Each solution clears one ring. Hold the emergency exit for 5 seconds to silence it. Rings time out after 15 minutes."
                                )
                                TextButton(
                                    onClick = {
                                        startActivity(Intent(Settings.ACTION_SOUND_SETTINGS))
                                    }
                                ) {
                                    Text("System alarm sound and volume")
                                }
                            }
                            else -> Unit
                        }
                        Button(
                            onClick = close,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp).height(52.dp),
                        ) {
                            Text("Done")
                        }
                    }
                }
        }
    }
}

@Composable
private fun Options(labels: List<String>, selected: Int, choose: (Int) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        labels.forEachIndexed { i, label ->
            SegmentedButton(
                i == selected,
                { choose(i) },
                SegmentedButtonDefaults.itemShape(i, labels.size),
                icon = {},
            ) {
                Text(label)
            }
        }
    }
}

@Composable
private fun GapEditor(value: String, update: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf(value) }
    val valid =
        runCatching {
                Plan().apply {
                    custom = text
                    mode = 2
                    applyCustom()
                }
            }
            .isSuccess
    OutlinedTextField(
        text,
        { s ->
            text = s
            if (
                runCatching {
                        Plan().apply {
                            custom = s
                            mode = 2
                            applyCustom()
                        }
                    }
                    .isSuccess
            )
                update(s)
        },
        label = { Text("Minutes between alarms") },
        supportingText = {
            Text(
                if (valid) "Separate gaps with commas or spaces."
                else "Use 1–11 positive gaps up to 720 min total. Last valid list retained."
            )
        },
        isError = !valid,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
    )
}

@Composable
private fun ClockDialog(
    initial: Int,
    is24: Boolean,
    wake: Boolean,
    close: () -> Unit,
    save: (Int) -> Unit,
) {
    val state = rememberTimePickerState(initial / 60, initial % 60, is24)
    var dial by rememberSaveable { mutableStateOf(true) }
    BasicAlertDialog(onDismissRequest = close) {
        Surface(shape = RoundedCornerShape(28.dp), color = colors.surfaceContainerHigh) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Text(if (wake) "Wake by" else "First ring", style = type.titleMedium)
                if (dial) TimePicker(state) else TimeInput(state)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { dial = !dial }) {
                        Icon(
                            if (dial) Icons.Rounded.Keyboard else Icons.Rounded.Schedule,
                            "Switch time input",
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = close) { Text("Cancel") }
                    TextButton(onClick = { save(state.hour * 60 + state.minute) }) { Text("OK") }
                }
            }
        }
    }
}
