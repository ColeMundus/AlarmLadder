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
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

private const val CREATE = -1

private enum class Sheet {
    Presets,
    Clone,
    Rename,
    Delete,
    Wake,
    Start,
    Rhythm,
    Days,
    Tasks,
    Verify,
    Settings,
    None,
}

private val modes = listOf("Even", "Shrinking", "Custom")
private val tasks = listOf("Mixed", "Math", "Memory", "Pairs")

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
    private var targetPage by mutableStateOf<Int?>(null)

    private fun select(id: Int) {
        val names = Scheduler.names(this).all
        targetPage =
            if (id == CREATE || names.containsKey(id.toString())) id
            else names.keys.minOfOrNull { it.toInt() } ?: CREATE
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasExtra("preset")) select(intent.getIntExtra("preset", 0))
    }

    private var refresh by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Ring.channel(this)
        select(
            if (savedInstanceState == null && intent.hasExtra("preset"))
                intent.getIntExtra("preset", 0)
            else getPreferences(0).getInt("current", 0)
        )
        setContent { RiseTheme { PresetPager() } }
    }

    override fun onResume() {
        super.onResume()
        refresh++
        if (Ring.active >= 0) startActivity(Intent(this, Challenge::class.java))
    }

    private fun message(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    private fun clock(t: ZonedDateTime) =
        DateFormat.getTimeFormat(this).format(java.util.Date.from(t.toInstant()))

    private fun practice(p: Plan, index: Int = p.count - 1) {
        startActivity(
            Intent(this, Challenge::class.java)
                .putExtra("practice", true)
                .putExtra("level", p.difficulty(index))
                .putExtra("game", p.game(index))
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
    private fun PresetPager() {
        val request = targetPage
        val ids = Scheduler.names(this).all.keys.map(String::toInt).sorted() + CREATE
        val pager =
            rememberPagerState(initialPage = ids.indexOf(request).coerceAtLeast(0)) { ids.size }
        var now by remember { mutableStateOf(ZonedDateTime.now()) }
        LaunchedEffect(refresh) {
            while (true) {
                if (Ring.active >= 0 && hasWindowFocus())
                    startActivity(Intent(this@Main, Challenge::class.java))
                now = ZonedDateTime.now().withSecond(0).withNano(0)
                delay(1500)
            }
        }
        LaunchedEffect(request, ids) {
            if (request != null) {
                pager.scrollToPage(ids.indexOf(request).coerceAtLeast(0))
                targetPage = null
            } else {
                snapshotFlow { pager.settledPage }
                    .collect { page ->
                        ids.getOrNull(page)
                            ?.takeIf { it != CREATE }
                            ?.let { getPreferences(0).edit().putInt("current", it).apply() }
                    }
            }
        }
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), key = { ids[it] }) { page
            ->
            if (ids[page] == CREATE) CreatePage(ids.size - 1)
            else Home(ids[page], page, ids.size - 1, now)
        }
    }

    private fun createPreset(name: String, plan: Plan) {
        val names = Scheduler.names(this)
        val id =
            maxOf(
                getPreferences(0).getInt("nextPresetId", 1),
                (names.all.keys.maxOfOrNull { it.toInt() } ?: 0) + 1,
            )
        Scheduler.save(this, id, plan)
        getPreferences(0).edit().putInt("nextPresetId", id + 1).apply()
        names.edit().putString(id.toString(), name).commit()
        select(id)
    }

    @Composable
    private fun CreatePage(count: Int) {
        var value by rememberSaveable { mutableStateOf("") }
        var end by rememberSaveable { mutableIntStateOf(Plan().end) }
        var picking by rememberSaveable { mutableStateOf(false) }
        val name = value.trim()
        val used = Scheduler.names(this).all.values.any { it.toString().equals(name, true) }
        val is24 = DateFormat.is24HourFormat(this)
        val time =
            LocalTime.of(end / 60, end % 60)
                .format(DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm a", Locale.US))
        Scaffold(
            topBar = {
                CenterAlignedTopAppBar(
                    title = { Text("New preset") },
                    navigationIcon = {
                        if (count > 0)
                            IconButton(
                                onClick = {
                                    select(Scheduler.names(this@Main).all.keys.maxOf { it.toInt() })
                                }
                            ) {
                                Icon(Icons.Rounded.ChevronLeft, "Previous preset")
                            }
                    },
                )
            }
        ) { padding ->
            Column(
                Modifier.padding(padding)
                    .fillMaxSize()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = colors.primaryContainer,
                    onClick = { picking = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("Wake by", style = type.titleMedium)
                        Text(time, style = type.displayLarge, fontWeight = FontWeight.Medium)
                    }
                }
                OutlinedTextField(
                    value,
                    { if (it.length <= 24) value = it },
                    label = { Text("Preset name") },
                    placeholder = { Text("Weekend") },
                    isError = used,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    supportingText = {
                        Text(
                            if (used) "Name already in use"
                            else "New presets start with alarms off."
                        )
                    },
                )
                Button(
                    enabled = name.isNotEmpty() && !used,
                    onClick = {
                        createPreset(name, Plan().also { it.end = end })
                        value = ""
                        end = Plan().end
                    },
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                ) {
                    Icon(Icons.Rounded.Add, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Create preset")
                }
            }
        }
        if (picking)
            ClockDialog(end, is24, true, { picking = false }) {
                end = it
                picking = false
            }
    }

    @Composable
    private fun Home(id: Int, page: Int, pageCount: Int, now: ZonedDateTime) {
        var menu by remember { mutableStateOf(false) }
        var sheet by rememberSaveable { mutableStateOf(Sheet.None) }
        var draft by rememberSaveable { mutableStateOf<Plan?>(null) }
        val names = Scheduler.names(this)
        val presetName = names.getString(id.toString(), "Morning")!!
        val prefs = Scheduler.prefs(this, id)
        var due by remember(id) { mutableLongStateOf(prefs.getLong("checkDue", 0)) }
        DisposableEffect(id) {
            val listener =
                SharedPreferences.OnSharedPreferenceChangeListener { store, key ->
                    if (key == "checkDue") due = store.getLong("checkDue", 0)
                }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
        }
        val next = prefs.getLong("next", 0)
        val armed = next != 0L
        val p = draft ?: Scheduler.read(this, id)
        fun edit(change: Plan.() -> Unit) {
            draft = p.duplicate().apply(change)
            if (!armed) Scheduler.save(this, id, draft)
        }
        val last =
            if (armed && draft == null) Scheduler.date(prefs.getLong("last", 0))
            else p.next(now, false)
        val times = p.steps(last)
        val first = times.first()
        val required = remember(refresh) { permission() }
        val gaps = p.gaps().joinToString("  ·  ")

        val is24 = DateFormat.is24HourFormat(this)
        val close = { sheet = Sheet.None }
        fun countdown(at: Long): String {
            val minutes = ((at - System.currentTimeMillis() + 59999) / 60000).coerceAtLeast(0)
            val h = minutes / 60
            val m = minutes % 60
            return when {
                h > 0 -> "${h}h ${m}m"
                m > 0 -> "${m}m"
                else -> "under a minute"
            }
        }
        fun toggle(key: Int, on: Boolean) {
            val name = names.getString(key.toString(), "")!!
            if (on) {
                val missing = permission()
                if (missing != null) {
                    missing.second()
                    return
                }
                val plan = if (key == id) p else Scheduler.read(this, key)
                val wake = plan.next(ZonedDateTime.now(), false)
                val start = plan.steps(wake).first()
                Scheduler.save(this, key, plan)
                Scheduler.schedule(this, key, plan, wake, 0)
                message(
                    "$name · First alarm in ${countdown(start.toInstant().toEpochMilli())} at ${clock(start)}, ${start.day()}"
                )
            } else {
                Verification.cancel(this, key)
                Scheduler.cancel(this, key)
                message("$name turned off")
            }
            if (key == id) draft = null
            refresh++
        }
        val earliest =
            names.all.keys
                .map { it.toInt() to Scheduler.prefs(this, it.toInt()).getLong("next", 0) }
                .filter { it.second > 0 }
                .minByOrNull { it.second }
        Scaffold(
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                presetName,
                                style = type.titleLarge,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (pageCount > 9)
                                    Text(
                                        "${page+1} / $pageCount",
                                        style = type.labelSmall,
                                        color = colors.primary,
                                    )
                                else
                                    Row(
                                        Modifier.padding(top = 5.dp).semantics {
                                            contentDescription = "Preset ${page+1} of $pageCount"
                                        },
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        repeat(pageCount) { index ->
                                            Surface(
                                                Modifier.size(
                                                    if (index == page) 18.dp else 6.dp,
                                                    6.dp,
                                                ),
                                                shape = CircleShape,
                                                color =
                                                    if (index == page) colors.primary
                                                    else colors.outlineVariant,
                                            ) {}
                                        }
                                    }
                                Icon(
                                    Icons.Rounded.Add,
                                    "Swipe left after the last preset to create one",
                                    Modifier.padding(top = 5.dp).size(13.dp),
                                    tint = colors.primary,
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = { sheet = Sheet.Settings }) {
                            Icon(Icons.Rounded.Tune, "Preset and dismissal settings")
                        }
                    },
                    actions = {
                        Box {
                            IconButton(onClick = { menu = true }) {
                                Icon(Icons.Rounded.MoreVert, "Preset actions")
                            }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(
                                    text = { Text("New preset") },
                                    leadingIcon = { Icon(Icons.Rounded.Add, null) },
                                    onClick = {
                                        menu = false
                                        select(CREATE)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Clone") },
                                    leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) },
                                    onClick = {
                                        menu = false
                                        sheet = Sheet.Clone
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Rename") },
                                    leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                                    onClick = {
                                        menu = false
                                        sheet = Sheet.Rename
                                    },
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Delete", color = colors.error) },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Delete, null, tint = colors.error)
                                    },
                                    onClick = {
                                        menu = false
                                        sheet = Sheet.Delete
                                    },
                                )
                            }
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
                        if (armed && draft != null) {
                            OutlinedButton(
                                onClick = { draft = null },
                                modifier = Modifier.height(56.dp),
                            ) {
                                Text("Discard")
                            }
                            Button(
                                onClick = { toggle(id, true) },
                                modifier = Modifier.weight(1f).height(56.dp),
                            ) {
                                Text("Update alarms")
                            }
                        } else {
                            Column(Modifier.weight(1f).align(Alignment.CenterVertically)) {
                                Text(
                                    if (armed) "Next ring in ${countdown(next)}" else "Alarms off",
                                    style = type.titleMedium,
                                )
                                Text(
                                    if (armed)
                                        "${clock(Scheduler.date(next))}  ·  ${Scheduler.date(next).day()}"
                                    else
                                        "Would start in ${countdown(first.toInstant().toEpochMilli())}",
                                    style = type.bodyMedium,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = armed,
                                onCheckedChange = { toggle(id, it) },
                                modifier =
                                    Modifier.align(Alignment.CenterVertically).semantics {
                                        contentDescription = presetName
                                    },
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
                Surface(
                    onClick = { sheet = Sheet.Wake },
                    modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    color = colors.primaryContainer,
                ) {
                    Column(
                        Modifier.padding(horizontal = 12.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                last.format(
                                    DateTimeFormatter.ofPattern(
                                        if (is24) "HH:mm" else "h:mm",
                                        Locale.US,
                                    )
                                ),
                                fontSize = if (is24 || last.hour % 12 !in 1..9) 68.sp else 80.sp,
                                letterSpacing = (-3).sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.onPrimaryContainer,
                            )
                            if (!is24)
                                Text(
                                    if (last.hour < 12) "AM" else "PM",
                                    Modifier.padding(start = 8.dp),
                                    style = type.titleLarge,
                                    color = colors.onPrimaryContainer,
                                )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (armed && draft == null) "Armed  ·  ${last.day()}" else last.day(),
                            style = type.bodyLarge,
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                if (due != 0L) {
                    FilledTonalButton(
                        onClick = { Verification.confirm(this@Main, id, due) },
                        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    ) {
                        Text("I’m awake  ·  Skip check at ${clock(Scheduler.date(due))}")
                    }
                }
                if (earliest != null && earliest.first != id) {
                    TextButton(onClick = { select(earliest.first) }) {
                        Text(
                            "Next alarm: ${names.getString(earliest.first.toString(),"")} in ${countdown(earliest.second)}"
                        )
                    }
                }
                if (required != null)
                    TextButton(onClick = required.second) {
                        Text(required.first, color = colors.error)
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
                        if (armed && draft == null)
                            "Next at ${clock(Scheduler.date(next))}  ·  ${p.count} alarms"
                        else "${p.count} alarms  ·  ${clock(first)} – ${clock(last)}",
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
                    Setting(
                        Icons.Rounded.WbSunny,
                        "Wake-up check",
                        if (p.verifyMinutes == 0) "Off"
                        else
                            "${p.verifyMinutes} min after dismissal  ·  ${p.responseSeconds}s to reply",
                        go(Sheet.Verify),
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
                        Modifier.fillMaxWidth()
                            .clickable { practice(p, i) }
                            .padding(horizontal = 8.dp),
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
                            tasks[p.game(i)],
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
            Sheet.Clone,
            Sheet.Rename -> {
                val create = sheet == Sheet.Clone
                var value by
                    rememberSaveable(sheet) { mutableStateOf(if (create) "" else presetName) }
                val name = value.trim()
                val used =
                    names.all.any { (key, label) ->
                        (create || key != id.toString()) && label.toString().equals(name, true)
                    }
                AlertDialog(
                    onDismissRequest = close,
                    title = { Text(if (create) "Clone preset" else "Rename preset") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (create)
                                Text(
                                    "Copy the settings from $presetName. The new preset starts off."
                                )
                            OutlinedTextField(
                                value,
                                { if (it.length <= 24) value = it },
                                label = { Text("Preset name") },
                                placeholder = { Text("Weekend") },
                                isError = used,
                                singleLine = true,
                            )
                            if (used) Text("Name already in use", color = colors.error)
                        }
                    },
                    confirmButton = {
                        TextButton(
                            enabled = name.isNotEmpty() && !used,
                            onClick = {
                                if (create) createPreset(name, p)
                                else names.edit().putString(id.toString(), name).commit()
                                close()
                            },
                        ) {
                            Text(if (create) "Clone" else "Save")
                        }
                    },
                    dismissButton = { TextButton(onClick = close) { Text("Cancel") } },
                )
            }
            Sheet.Delete ->
                AlertDialog(
                    onDismissRequest = close,
                    title = { Text("Delete $presetName?") },
                    text = {
                        Text("This cancels only this preset’s alarms and removes its settings.")
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                Verification.cancel(this, id)
                                Scheduler.cancel(this, id)
                                prefs.edit().clear().commit()
                                names.edit().remove(id.toString()).commit()
                                close()
                                select(
                                    names.all.keys
                                        .map(String::toInt)
                                        .sorted()
                                        .getOrNull(minOf(page, pageCount - 2)) ?: CREATE
                                )
                            }
                        ) {
                            Text("Delete", color = colors.error)
                        }
                    },
                    dismissButton = { TextButton(onClick = close) { Text("Cancel") } },
                )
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
                            Sheet.Presets -> {
                                Text("Wake presets", style = type.headlineMedium)
                                Text(
                                    "Each preset has its own schedule. Switching keeps other alarms armed.",
                                    style = type.bodyMedium,
                                )
                                Group {
                                    names.all.keys
                                        .map { it.toInt() }
                                        .sorted()
                                        .forEach { key ->
                                            val plan = Scheduler.read(this@Main, key)
                                            val store = Scheduler.prefs(this@Main, key)
                                            val on = store.getLong("next", 0L) != 0L
                                            val wake =
                                                if (on) Scheduler.date(store.getLong("last", 0))
                                                else plan.next(now, false)
                                            Setting(
                                                if (on) Icons.Rounded.AlarmOn
                                                else Icons.Rounded.AlarmOff,
                                                names.getString(key.toString(), "")!!,
                                                "${if(on)"On" else "Off"}  ·  ${clock(wake)}  ·  ${plan.repeatLabel()}",
                                                {
                                                    close()
                                                    select(key)
                                                },
                                            ) {
                                                Switch(
                                                    on,
                                                    { toggle(key, it) },
                                                    modifier =
                                                        Modifier.semantics {
                                                            contentDescription =
                                                                names.getString(
                                                                    key.toString(),
                                                                    "",
                                                                )!!
                                                        },
                                                )
                                            }
                                        }
                                }
                                FilledTonalButton(
                                    onClick = {
                                        close()
                                        select(CREATE)
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Icon(Icons.Rounded.Add, null)
                                    Text("New preset")
                                }
                            }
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
                            Sheet.Verify -> {
                                Text("Wake-up check", style = type.headlineMedium)
                                fun configure(minutes: Int, seconds: Int = p.responseSeconds) {
                                    val updated =
                                        p.duplicate().apply {
                                            verifyMinutes = minutes
                                            responseSeconds = seconds
                                        }
                                    if (draft != null) draft = updated
                                    prefs
                                        .edit()
                                        .putInt("verifyMinutes", minutes)
                                        .putInt("responseSeconds", seconds)
                                        .commit()
                                    if (minutes == 0) Verification.cancel(this@Main, id)
                                    refresh++
                                }
                                val enabled = p.verifyMinutes > 0
                                Group {
                                    Setting(
                                        Icons.Rounded.WbSunny,
                                        "Check that I’m awake",
                                        "After the final challenge",
                                        { configure(if (enabled) 0 else 5) },
                                    ) {
                                        Switch(enabled, null)
                                    }
                                }
                                if (enabled) {
                                    Text(
                                        "Check after ${p.verifyMinutes} min",
                                        style = type.titleMedium,
                                    )
                                    Slider(
                                        p.verifyMinutes.toFloat(),
                                        { configure(it.toInt()) },
                                        valueRange = 1f..30f,
                                        steps = 28,
                                    )
                                    Text("Time to respond", style = type.titleMedium)
                                    val options = listOf(30, 60, 120)
                                    Options(
                                        listOf("30 sec", "1 min", "2 min"),
                                        options.indexOf(p.responseSeconds),
                                    ) {
                                        configure(p.verifyMinutes, options[it])
                                    }
                                }
                                Text(
                                    "Tap “I’m awake” after solving the last challenge or from the notification to skip that check. If you miss it, the alarm rings once more."
                                )
                                if (due != 0L)
                                    FilledTonalButton(
                                        onClick = {
                                            Verification.confirm(this@Main, id, due)
                                            close()
                                        }
                                    ) {
                                        Text("I’m awake · Skip this check")
                                    }
                            }
                            Sheet.Tasks -> {
                                Text("Challenges", style = type.headlineMedium)
                                Group {
                                    tasks.forEachIndexed { i, name ->
                                        Setting(
                                            listOf(
                                                Icons.Rounded.Shuffle,
                                                Icons.Rounded.Calculate,
                                                Icons.Rounded.GridView,
                                                Icons.Rounded.Style,
                                            )[i],
                                            name,
                                            listOf(
                                                "Rotate pairs, memory and math",
                                                "Solve arithmetic questions",
                                                "Watch and repeat a pattern",
                                                "Flip cards to find matching icons",
                                            )[i],
                                            { edit { type = i } },
                                        ) {
                                            RadioButton(p.type == i, null)
                                        }
                                    }
                                }
                                Text("Starting difficulty", style = type.titleMedium)
                                Options(listOf("Gentle", "Standard", "Hard"), p.level - 1) {
                                    edit { level = it + 1 }
                                }
                                Text(
                                    "Each ring adds a level up to 7. Tap any time in your morning timeline to practice that game."
                                )
                                FilledTonalButton(onClick = { practice(p) }) {
                                    Text("Practice final challenge silently")
                                }
                            }
                            Sheet.Settings -> {
                                Text("Settings", style = type.headlineMedium)
                                FilledTonalButton(
                                    onClick = { sheet = Sheet.Presets },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text("Manage presets")
                                }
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
