package com.migrainetracker.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val Light = lightColorScheme(
    primary = Color(0xFF5B4B8A),
    secondary = Color(0xFF7A5C96),
    tertiary = Color(0xFFB3541E),
)
private val Dark = darkColorScheme(
    primary = Color(0xFFC9BCFF),
    secondary = Color(0xFFDDBCF5),
    tertiary = Color(0xFFFFB68F),
)

val HeadacheColor = Color(0xFF3F88C5)
val MigraineColor = Color(0xFF8E44AD)

fun severityColor(severity: Int): Color = when (severity) {
    in 1..3 -> Color(0xFF43A047)
    in 4..6 -> Color(0xFFF9A825)
    in 7..8 -> Color(0xFFEF6C00)
    else -> Color(0xFFC62828)
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val scheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val ctx = LocalContext.current
            if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        }
        dark -> Dark
        else -> Light
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
