package com.ogesture.ui.theme

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.toArgb
import com.ogesture.data.GestureSettings

/**
 * The accent the app's own theme uses, for drawing outside Compose. Follows the wallpaper and
 * light/dark mode. Android 11 and older have no system accent and get the dark preset.
 */
fun systemAccent(context: Context): Int {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return GestureSettings.DARK_COLOR
    val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
    val scheme = if (night == Configuration.UI_MODE_NIGHT_YES) {
        dynamicDarkColorScheme(context)
    } else {
        dynamicLightColorScheme(context)
    }
    return scheme.primary.toArgb()
}
