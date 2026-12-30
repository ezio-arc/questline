package io.github.ezio4518.questline.feature.components.theme

import android.content.Context
import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.rules.TitleWriter
import io.github.ezio4518.questline.core.words.ClockStyle
import io.github.ezio4518.questline.core.words.words
import io.github.ezio4518.questline.feature.components.LocalCopied
import io.github.ezio4518.questline.feature.components.LocalTitleWriter
import io.github.ezio4518.questline.feature.components.copiedOnPhone
import io.github.ezio4518.questline.feature.components.phoneHaptics

/** [QuestlineTheme] as the user set it, here and on the phone. */
@Composable
fun QuestlineTheme(
    settings: AppSettings,
    clock: ClockStyle,
    titles: TitleWriter,
    content: @Composable () -> Unit
) {
    val dark = settings.isDark(isSystemInDarkTheme())
    val context = LocalContext.current
    // The phone can change its colours while the app runs, and tells so with a new configuration.
    val colorScheme =
        remember(context, LocalConfiguration.current, dark, settings.wallpaperColors) {
            context.colorScheme(settings, dark)
        }
    QuestlineTheme(
        dark = dark,
        colorScheme = colorScheme,
        words = settings.wording.words,
        clock = clock
    ) {
        CompositionLocalProvider(
            LocalHapticFeedback provides phoneHaptics(),
            LocalCopied provides copiedOnPhone(),
            LocalTitleWriter provides titles,
            content = content
        )
    }
}

/** Android has colours from the wallpaper since version 12. */
@get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.S)
val hasWallpaperColors: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

fun Context.colorScheme(settings: AppSettings, dark: Boolean): ColorScheme = when {
    !settings.wallpaperColors || !hasWallpaperColors ->
        brandColorScheme(dark)

    dark -> dynamicDarkColorScheme(this)
    else -> dynamicLightColorScheme(this)
}
