package dev.risesteps

import android.app.ActivityManager
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.*
import androidx.activity.compose.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

class Challenge : ComponentActivity() {
    private var offered = false

    private fun pin() {
        if (
            getSystemService(ActivityManager::class.java).lockTaskModeState ==
                ActivityManager.LOCK_TASK_MODE_NONE
        )
            runCatching { startLockTask() }
                .onFailure {
                    Toast.makeText(this, "Enable app pinning in settings", Toast.LENGTH_LONG).show()
                }
    }

    private fun close() {
        if (
            getSystemService(ActivityManager::class.java).lockTaskModeState ==
                ActivityManager.LOCK_TASK_MODE_PINNED
        )
            runCatching { stopLockTask() }
        finishAndRemoveTask()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            RiseTheme {
                var generation by remember { mutableLongStateOf(Ring.generation) }
                LaunchedEffect(Unit) {
                    while (isActive) {
                        generation = Ring.generation
                        if (Ring.active < 0 && !intent.getBooleanExtra("practice", false)) {
                            close()
                            break
                        }
                        delay(200)
                    }
                }
                key(generation) {
                    val demo = Ring.active < 0 && intent.getBooleanExtra("practice", false)
                    val plan = remember { Scheduler.read(this) }
                    val step = remember { Ring.active }
                    val level = if (demo) intent.getIntExtra("level", 1) else plan.difficulty(step)
                    val math = if (demo) intent.getBooleanExtra("math", true) else plan.math(step)
                    val token = generation
                    BackHandler { if (demo || !plan.guard) close() }
                    fun finishRing() {
                        if (token != Ring.generation) return
                        if (!demo) stopService(Intent(this, Ring::class.java))
                        close()
                    }
                    val total = if (math) 1 + (level - 1) / 2 else level + 3
                    var done by remember { mutableIntStateOf(0) }
                    var attempt by remember { mutableIntStateOf(0) }
                    fun advance() {
                        if (done + 1 >= total) finishRing() else done++
                    }
                    Surface(Modifier.fillMaxSize()) {
                        Column(
                            Modifier.safeDrawingPadding()
                                .verticalScroll(rememberScrollState())
                                .padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Text(
                                if (demo) "Silent practice  ·  Level $level"
                                else "Alarm ${step+1}  ·  Level $level",
                                style = type.titleMedium,
                                color = colors.primary,
                            )
                            Text(
                                if (math) "Solve to dismiss" else "Tap in order",
                                style = type.headlineLarge,
                            )
                            LinearProgressIndicator(
                                progress = { done.toFloat() / total },
                                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            )
                            if (math)
                                key(done) {
                                    val a = remember {
                                        if (level >= 4) (3..2 * level + 2).random()
                                        else (1..level * 8).random()
                                    }
                                    val b = remember {
                                        if (level >= 4) (3..2 * level + 2).random()
                                        else (1..level * 5).random()
                                    }
                                    val answer = if (level >= 4) a * b else a + b
                                    var input by remember { mutableStateOf("") }
                                    var wrong by remember { mutableStateOf(false) }
                                    Surface(
                                        shape = RoundedCornerShape(36.dp),
                                        color = colors.primaryContainer,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(
                                            Modifier.padding(22.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                        ) {
                                            Text(
                                                if (wrong) "Try again"
                                                else "Question ${done+1} of $total",
                                                style = type.labelLarge,
                                            )
                                            Text(
                                                "$a " + (if (level >= 4) "×" else "+") + " $b",
                                                style = type.displayLarge,
                                                fontWeight = FontWeight.Medium,
                                            )
                                            Text(input.ifEmpty { "?" }, style = type.headlineLarge)
                                        }
                                    }
                                    Grid(
                                        (1..9).map { it.toString() } + listOf("Erase", "0", "OK"),
                                        emptySet(),
                                    ) { key ->
                                        when (key) {
                                            "OK" ->
                                                if (input == answer.toString()) advance()
                                                else {
                                                    wrong = true
                                                    input = ""
                                                }
                                            "Erase" -> input = input.dropLast(1)
                                            else ->
                                                if (input.length < 4) {
                                                    input += key
                                                    wrong = false
                                                }
                                        }
                                    }
                                }
                            else {
                                Text(
                                    if (attempt > 0 && done == 0) "Try again from 1"
                                    else "Find ${done+1} of $total",
                                    style = type.headlineMedium,
                                    color = colors.primary,
                                )
                                Grid(
                                    remember(attempt) {
                                        (1..total).map { it.toString() }.shuffled()
                                    },
                                    (1..done).map { it.toString() }.toSet(),
                                ) {
                                    if (it.toInt() == done + 1) advance()
                                    else {
                                        done = 0
                                        attempt++
                                    }
                                }
                            }
                            if (demo) TextButton(onClick = { close() }) { Text("End practice") }
                            else {
                                if (plan.pin) {
                                    LaunchedEffect(Unit) {
                                        if (!offered) {
                                            offered = true
                                            pin()
                                        }
                                    }
                                    TextButton(onClick = { pin() }) { Text("Pin this screen") }
                                }
                                var held by remember { mutableFloatStateOf(0f) }
                                Box(
                                    Modifier.fillMaxWidth().height(60.dp).pointerInput(token) {
                                        detectTapGestures(
                                            onPress = {
                                                coroutineScope {
                                                    val job = launch {
                                                        repeat(100) {
                                                            delay(50)
                                                            held = (it + 1) / 100f
                                                        }
                                                        finishRing()
                                                    }
                                                    try {
                                                        tryAwaitRelease()
                                                    } finally {
                                                        job.cancel()
                                                        held = 0f
                                                    }
                                                }
                                            }
                                        )
                                    },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        "Emergency exit  ·  Hold 5 seconds",
                                        color = colors.onSurfaceVariant,
                                    )
                                    if (held > 0)
                                        LinearProgressIndicator(
                                            progress = { held },
                                            modifier = Modifier.align(Alignment.BottomCenter),
                                        )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Grid(keys: List<String>, used: Set<String>, tap: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        keys.chunked(3).forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                line.forEach { key ->
                    FilledTonalButton(
                        onClick = { tap(key) },
                        enabled = key !in used,
                        modifier = Modifier.weight(1f).height(68.dp),
                        shape = RoundedCornerShape(24.dp),
                        colors =
                            if (key == "OK") ButtonDefaults.buttonColors()
                            else ButtonDefaults.filledTonalButtonColors(),
                    ) {
                        when (key) {
                            "Erase" -> Icon(Icons.AutoMirrored.Rounded.Backspace, "Erase")
                            "OK" -> Icon(Icons.Rounded.Check, "Submit")
                            else -> Text(key, style = type.headlineMedium)
                        }
                    }
                }
            }
        }
    }
}
