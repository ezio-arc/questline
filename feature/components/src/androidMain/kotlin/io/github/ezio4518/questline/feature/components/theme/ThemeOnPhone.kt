package io.github.ezio4518.questline.feature.components.theme

import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.rules.TitleWriter
import io.github.ezio4518.questline.core.words.words
import io.github.ezio4518.questline.feature.components.LocalCopied
import io.github.ezio4518.questline.feature.components.LocalTitleWriter
import io.github.ezio4518.questline.feature.components.copiedOnPhone
import io.github.ezio4518.questline.feature.components.phoneHaptics

/** [QuestlineTheme] as the user set it. */
@Composable
fun QuestlineTheme(
    settings: AppSettings,
    titles: TitleWriter? = null,
    content: @Composable () -> Unit
) {
    val dark = settings.isDark(isSystemInDarkTheme())
    QuestlineTheme(
        dark = dark,
        colorScheme = LocalContext.current.colorScheme(settings, dark),
        words = settings.wording.words
    ) {
        CompositionLocalProvider(
            LocalHapticFeedback provides phoneHaptics(),
            LocalCopied provides copiedOnPhone(),
            LocalTitleWriter provides titles,
            content = content
        )
    }
}

fun Context.colorScheme(settings: AppSettings, dark: Boolean): ColorScheme = when {
    !settings.wallpaperColors || Build.VERSION.SDK_INT < Build.VERSION_CODES.S ->
        brandColorScheme(dark)

    dark -> dynamicDarkColorScheme(this)
    else -> dynamicLightColorScheme(this)
}
