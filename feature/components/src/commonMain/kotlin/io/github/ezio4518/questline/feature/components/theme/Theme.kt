package io.github.ezio4518.questline.feature.components.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.model.ThemeMode
import io.github.ezio4518.questline.core.words.ClockStyle
import io.github.ezio4518.questline.core.words.GenZWords
import io.github.ezio4518.questline.core.words.Words

private val LocalSignalColors = staticCompositionLocalOf { signalColors(dark = true) }
private val LocalWords = staticCompositionLocalOf<Words> { GenZWords }
private val LocalClock = staticCompositionLocalOf { ClockStyle.HOURS_12 }

/**
 * The look and the wording of everything inside [content].
 *
 * @param colorScheme the app passes the wallpaper's colours here on Android 12 and later.
 * @param clock the app passes the setting of the device here. The default is for tests, which must
 * not depend on it.
 */
@Composable
fun QuestlineTheme(
    dark: Boolean = true,
    colorScheme: ColorScheme = brandColorScheme(dark),
    words: Words = GenZWords,
    clock: ClockStyle = ClockStyle.HOURS_12,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(
        LocalSignalColors provides signalColors(dark),
        LocalWords provides words,
        LocalClock provides clock
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            shapes = QuestlineShapes,
            typography = QuestlineTypography,
            content = content
        )
    }
}

fun AppSettings.isDark(isSystemDark: Boolean): Boolean = when (theme) {
    ThemeMode.SYSTEM -> isSystemDark
    ThemeMode.DARK -> true
    ThemeMode.LIGHT -> false
}

/** What [MaterialTheme] doesn't have. */
object QuestlineTheme {
    val signals: SignalColors
        @Composable @ReadOnlyComposable
        get() = LocalSignalColors.current

    val words: Words
        @Composable @ReadOnlyComposable
        get() = LocalWords.current

    val clock: ClockStyle
        @Composable @ReadOnlyComposable
        get() = LocalClock.current
}
