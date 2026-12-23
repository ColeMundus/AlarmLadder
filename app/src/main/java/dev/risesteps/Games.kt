package dev.risesteps

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay

@Composable
private fun Board(count: Int, columns: Int, cell: @Composable (Int) -> Unit) {
    Column(
        Modifier.widthIn(max = 380.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (start in 0 until count step columns) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(columns) { offset ->
                    Box(Modifier.weight(1f).aspectRatio(1f)) {
                        if (start + offset < count) cell(start + offset)
                    }
                }
            }
        }
    }
}

@Composable
internal fun Pattern(length: Int, done: Int, reset: () -> Unit, advance: () -> Unit) {
    val columns = if (length <= 6) 3 else 4
    val count = columns * columns
    val sequence = remember { (0 until count).shuffled().take(length) }
    var replay by remember { mutableIntStateOf(0) }
    var flash by remember { mutableIntStateOf(-1) }
    var ready by remember { mutableStateOf(false) }
    var error by remember { mutableIntStateOf(-1) }
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(replay) {
        delay(750)
        error = -1
        sequence.forEachIndexed { i, _ ->
            flash = i
            delay(600)
            flash = -1
            delay(160)
        }
        ready = true
    }
    Text(
        when {
            error >= 0 -> "Try again • Watch the replay"
            ready -> "Your turn  ·  ${done+1} of $length"
            else -> "Watch the $length steps"
        },
        style = type.titleMedium,
        color = colors.primary,
    )
    Board(count, columns) { i ->
        val showing = sequence.getOrNull(flash) == i
        val rank = sequence.take(done).indexOf(i)
        val tint by
            animateColorAsState(
                when {
                    error == i -> colors.errorContainer
                    showing -> colors.primary
                    rank >= 0 -> colors.tertiaryContainer
                    else -> colors.surfaceContainerHighest
                },
                tween(110),
            )
        val scale by animateFloatAsState(if (showing) .84f else 1f, tween(120))
        Surface(
            onClick = {
                if (ready && rank < 0) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (sequence[done] == i) advance()
                    else {
                        error = i
                        ready = false
                        reset()
                        replay++
                    }
                }
            },
            enabled = ready && rank < 0,
            modifier =
                Modifier.fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .semantics { contentDescription = "Cell ${i+1}" },
            shape = if (showing) CircleShape else RoundedCornerShape(24.dp),
            color = tint,
        ) {
            Box(contentAlignment = Alignment.Center) {
                when {
                    showing ->
                        Text("${flash+1}", style = type.headlineLarge, color = colors.onPrimary)
                    error == i ->
                        Icon(Icons.Rounded.Close, "Try again", tint = colors.onErrorContainer)
                    rank >= 0 ->
                        Text(
                            "${rank+1}",
                            style = type.headlineMedium,
                            color = colors.onTertiaryContainer,
                        )
                    else ->
                        Surface(
                            Modifier.size(9.dp),
                            shape = CircleShape,
                            color = colors.outlineVariant,
                        ) {}
                }
            }
        }
    }
    TextButton(
        enabled = ready,
        onClick = {
            ready = false
            reset()
            replay++
        },
    ) {
        Icon(Icons.Rounded.Replay, null)
        Spacer(Modifier.width(6.dp))
        Text("Replay pattern")
    }
}

@Composable
internal fun Pairs(total: Int, done: Int, advance: () -> Unit) {
    val faces = remember {
        listOf(
                Icons.Rounded.Star to "Star",
                Icons.Rounded.Favorite to "Heart",
                Icons.Rounded.Bolt to "Lightning",
                Icons.Rounded.Pets to "Paw",
                Icons.Rounded.LocalFlorist to "Flower",
                Icons.Rounded.DarkMode to "Moon",
                Icons.Rounded.MusicNote to "Note",
                Icons.Rounded.RocketLaunch to "Rocket",
            )
            .shuffled()
    }
    val deck = remember { List(total * 2) { it % total }.shuffled() }
    var first by remember { mutableIntStateOf(-1) }
    var second by remember { mutableIntStateOf(-1) }
    var found by remember { mutableStateOf(emptySet<Int>()) }
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(second) {
        if (second < 0) return@LaunchedEffect
        val match = deck[first] == deck[second]
        delay(if (match) 350 else 950)
        if (match) {
            found = found + first + second
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            advance()
        }
        first = -1
        second = -1
    }
    Text(
        when {
            second >= 0 && deck[first] == deck[second] -> "Match!"
            second >= 0 -> "Remember these two"
            first >= 0 -> "Find the other ${faces[deck[first]].second.lowercase()}"
            else -> "$done of $total pairs found"
        },
        style = type.titleMedium,
        color = colors.primary,
    )
    Board(deck.size, if (total == 3 || total == 5 || total == 6) 3 else 4) { i ->
        val matched = i in found
        val open = matched || first == i || second == i
        val flip by animateFloatAsState(if (open) 180f else 0f, tween(220))
        val visible = flip >= 90
        val face = faces[deck[i]]
        val tint =
            when {
                matched -> colors.tertiaryContainer
                visible -> colors.primary
                else -> colors.secondaryContainer
            }
        Surface(
            onClick = {
                if (second < 0 && i != first && i !in found) {
                    if (first < 0) first = i else second = i
                }
            },
            enabled = !open && second < 0,
            shape = RoundedCornerShape(20.dp),
            color = tint,
            modifier =
                Modifier.fillMaxSize().graphicsLayer {
                    rotationY = if (visible) flip - 180 else flip
                    cameraDistance = 12 * density
                },
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (visible)
                    Icon(
                        face.first,
                        face.second,
                        Modifier.fillMaxSize(.51f),
                        tint = if (matched) colors.onTertiaryContainer else colors.onPrimary,
                    )
                else
                    Icon(
                        Icons.Rounded.AutoAwesome,
                        "Hidden card ${i+1}",
                        Modifier.size(24.dp),
                        tint = colors.onSecondaryContainer.copy(.55f),
                    )
                if (matched)
                    Icon(
                        Icons.Rounded.Check,
                        "Matched",
                        Modifier.align(Alignment.TopEnd).padding(7.dp).size(16.dp),
                    )
            }
        }
    }
}
