package dev.risesteps

import android.os.Build
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*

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
