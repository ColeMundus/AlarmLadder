package dev.risesteps

import android.os.Build
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import kotlin.math.*

internal val colors
    @Composable get() = MaterialTheme.colorScheme
internal val type
    @Composable get() = MaterialTheme.typography

@Composable
internal fun RiseTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val scheme =
        when {
            Build.VERSION.SDK_INT >= 31 ->
                if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            dark -> darkColorScheme()
            else -> lightColorScheme()
        }
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
internal fun Dawn(modifier: Modifier) {
    val c = colors
    val dark = isSystemInDarkTheme()
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val sun = Offset(.78f * w, .69f * h)
        val r = min(.13f * w, .23f * h)
        drawRect(
            Brush.verticalGradient(
                listOf(c.primaryContainer, lerp(c.primaryContainer, c.tertiaryContainer, .68f))
            )
        )
        val light = if (dark) c.tertiary else c.surfaceContainerLowest
        drawCircle(light.copy(alpha = .10f), r * 1.82f, sun)
        drawCircle(light.copy(alpha = .19f), r * 1.42f, sun)
        drawCircle(light, r, sun)
        for (i in 0..12) {
            val a = PI * i / 12
            val dir = Offset(cos(a).toFloat(), -sin(a).toFloat())
            drawLine(
                light,
                sun + dir * r * 1.12f,
                sun + dir * r * (if (i % 2 == 0) 1.32f else 1.2f),
                2.dp.toPx(),
                StrokeCap.Round,
            )
        }
        fun star(x: Float, y: Float, s: Float) {
            val path = Path()
            for (i in 0..7) {
                val a = PI * i / 4
                val len = s.dp.toPx() * if (i % 2 == 0) 1f else .29f
                val px = x * w + len * cos(a).toFloat()
                val py = y * h + len * sin(a).toFloat()
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            path.close()
            drawPath(path, c.onPrimaryContainer.copy(.6f))
        }
        star(.89f, .19f, 8f)
        star(.74f, .26f, 4f)
        star(.94f, .32f, 3f)
        fun hill(color: Color, start: Float, vararg points: Float) {
            val path = Path()
            path.moveTo(0f, h * start)
            for (i in points.indices step 6) path.cubicTo(
                w * points[i],
                h * points[i + 1],
                w * points[i + 2],
                h * points[i + 3],
                w * points[i + 4],
                h * points[i + 5],
            )
            path.lineTo(w, h)
            path.lineTo(0f, h)
            path.close()
            drawPath(path, color)
        }
        hill(lerp(c.primaryContainer, c.primary, .48f), .72f, .33f, .58f, .57f, 1.07f, 1f, .61f)
        hill(if (dark) c.secondaryContainer else c.secondary, .9f, .34f, .91f, .49f, .54f, 1f, .87f)
        hill(
            if (dark) c.surfaceContainerLowest else c.primary,
            .77f,
            .45f,
            1.06f,
            .60f,
            .69f,
            1f,
            .76f,
        )
    }
}

@Composable
internal fun Setting(
    icon: ImageVector,
    title: String,
    detail: String,
    action: () -> Unit,
    trailing: @Composable () -> Unit = {},
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(detail) },
        leadingContent = { Icon(icon, null, tint = colors.primary) },
        trailingContent = trailing,
        colors = ListItemDefaults.colors(containerColor = colors.surfaceContainer),
        modifier = Modifier.clickable(onClick = action),
    )
}

@Composable
internal fun Group(content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(26.dp), color = colors.surface) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp), content = content)
    }
}
