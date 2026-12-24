package dev.risesteps

import android.content.Intent
import android.os.Bundle
import android.text.format.DateFormat
import android.view.WindowManager
import androidx.activity.*
import androidx.activity.compose.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.*
import java.util.Date
import kotlinx.coroutines.delay

class CheckIn : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val id = intent.getIntExtra("preset", -1)
        val due = intent.getLongExtra("due", 0)
        val prefs = Scheduler.prefs(this, id)
        if (due == 0L || prefs.getLong("checkDue", 0) != due) {
            finish()
            return
        }
        val deadline = prefs.getLong("checkDeadline", 0)
        val initial = System.currentTimeMillis()
        val name = Scheduler.names(this).getString(id.toString(), "Alarm Ladder")
        val time = DateFormat.getTimeFormat(this).format(Date(due))
        if (initial >= due) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            RiseTheme {
                var now by remember { mutableLongStateOf(initial) }
                val pending = now < due
                LaunchedEffect(Unit) {
                    while (
                        prefs.getLong("checkDue", 0) == due && Ring.active < 0 && now < deadline
                    ) {
                        if (initial < due && now - initial > 15000) break
                        delay(250)
                        now = System.currentTimeMillis()
                    }
                    // The prompt can leave the display awake, suppressing full-screen notification
                    // launch.
                    if (System.currentTimeMillis() >= deadline && hasWindowFocus()) {
                        repeat(12) { if (Ring.active < 0) delay(100) }
                        if (Ring.active >= 0 && hasWindowFocus())
                            startActivity(Intent(this@CheckIn, Challenge::class.java))
                    }
                    finish()
                }
                Surface(Modifier.fillMaxSize()) {
                    Column(
                        Modifier.safeDrawingPadding()
                            .verticalScroll(rememberScrollState())
                            .padding(28.dp),
                        verticalArrangement =
                            Arrangement.spacedBy(22.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            Icons.Rounded.WbSunny,
                            null,
                            Modifier.size(72.dp),
                            tint = colors.primary,
                        )
                        Text(
                            "$name · Wake-up check",
                            style = type.titleMedium,
                            color = colors.primary,
                        )
                        Text(
                            if (pending) "Already up?" else "Are you awake?",
                            style = type.headlineLarge,
                        )
                        if (pending)
                            Text("We’ll check at $time. Confirm now to skip just this check.")
                        else {
                            Text(
                                "Alarm in ${((deadline-now+999)/1000).coerceAtLeast(0)} seconds",
                                style = type.titleLarge,
                            )
                            LinearProgressIndicator(
                                progress = {
                                    ((deadline - now).toFloat() / (deadline - due)).coerceIn(0f, 1f)
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Button(
                            onClick = {
                                Verification.confirm(this@CheckIn, id, due)
                                finish()
                            },
                            modifier = Modifier.fillMaxWidth().height(64.dp),
                        ) {
                            Icon(Icons.Rounded.Check, null)
                            Spacer(Modifier.width(10.dp))
                            Text("I’m awake", style = type.titleLarge)
                        }
                        if (pending)
                            TextButton(onClick = { finish() }) { Text("Keep check at $time") }
                    }
                }
            }
        }
    }
}
