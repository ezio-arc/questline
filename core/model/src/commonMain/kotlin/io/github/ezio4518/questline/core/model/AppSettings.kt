package io.github.ezio4518.questline.core.model

import kotlinx.datetime.LocalDate

/** Everything that the user can set. The defaults are the ones in the product spec. */
data class AppSettings(
    val rules: Settings = Settings(),
    val theme: ThemeMode = ThemeMode.DARK,
    /** The colours of the wallpaper in place of Questline's own. Only Android 12 and later. */
    val wallpaperColors: Boolean = true,
    val wording: WordingMode = WordingMode.GEN_Z,
    /** Whether the app may report which features are used. Nothing goes out before the user's yes. */
    val shareUsage: Boolean = false,
    /** What the user chose for the recordings. Only [mayRecord] tells whether one may run. */
    val recordScreens: Boolean = false,
    val panel: PanelSettings = PanelSettings(),
    val notch: NotchSettings = NotchSettings(),
    val calendar: CalendarSettings = CalendarSettings(),
    val mutedNotices: Set<NoticeKind> = NoticeKind.OFF_AT_FIRST,
    val intro: Intro = Intro.UNKNOWN,
    /** The last day on which the usage numbers heard that the user opened the app here. */
    val openingCountedOn: LocalDate? = null,
    /** When the user last wanted no model that writes titles on this device. */
    val titleModelRefusedOn: LocalDate? = null,
    /** The user closed the banner with it on this device, and it wasn't over since then. */
    val closedNoticeProblem: NoticeProblem? = null
) {
    /** The recordings are a part of the usage, so a no to that ends them too. */
    val mayRecord: Boolean get() = shareUsage && recordScreens

    /** Whether the user wants to hear of a meeting before it starts. */
    val saysEvents: Boolean
        get() = calendar.isOn && NoticeKind.EVENT_SOON !in mutedNotices
}

enum class ThemeMode { SYSTEM, DARK, LIGHT }

enum class WordingMode { GEN_Z, CLASSIC }
