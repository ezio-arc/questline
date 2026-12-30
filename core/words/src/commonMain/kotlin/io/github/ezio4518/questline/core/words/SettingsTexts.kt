package io.github.ezio4518.questline.core.words

import io.github.ezio4518.questline.core.model.ThemeMode
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.core.model.WordingMode
import io.github.ezio4518.questline.core.rules.Now

/** The texts of the Settings screen. They are plain in every wording mode. */
class SettingsTexts internal constructor(words: Words) {
    val day = "Day"
    val dayBoundary = "Day starts at"
    val dayBoundaryDetail = "Unfinished tasks move on at this time"
    val dayBoundaryLimit =
        "The latest time is when you wake up, or noon. A later one would leave your morning in " +
            "the day before."
    val anotherDay = "Change the day now?"
    val change = "Change"
    val wake = "Wake up"
    val sleep = "Sleep"
    val mainCap = "${words.tier(Tier.MAIN)} limit"
    val mainCapDetail = "More than this only shows a warning"
    val fewer = "Fewer"
    val more = "More"

    val behaviour = "Behaviour"
    val escalation = "Push escalation"
    val escalationDetail =
        "The second push moves a task to ${words.tier(Tier.MAIN)}, the third asks for a decision"
    val autoRollover = "Automatic rollover"
    val autoRolloverDetail = "Unfinished tasks move to the next day by themselves"

    val appearance = "Appearance"
    val theme = "Theme"
    val wallpaperColors = "Material You"
    val wallpaperColorsDetail = "Colours from your wallpaper"
    val wording = "Wording"

    val data = "Data"
    val shareUsage = "Share anonymous usage"
    val recordScreens = "Share recordings of the screens"
    val recordScreensDetail =
        "What you tap and how you move through the app, with every text and picture hidden. " +
            "Only while you share the usage."

    val about = "About"

    /** @param then has the new start of the day, which makes it another day at once. */
    fun anotherDay(now: Now, then: Now, clock: ClockStyle): String {
        val day = then.today.longText()
        return if (then.today > now.today) {
            "This ends the day now, and $day starts at once."
        } else {
            "This goes back to $day, and the next day starts at ${then.dayBoundary.text(clock)}."
        }
    }

    fun theme(mode: ThemeMode): String = when (mode) {
        ThemeMode.SYSTEM -> "System"
        ThemeMode.DARK -> "Dark"
        ThemeMode.LIGHT -> "Light"
    }

    fun wording(mode: WordingMode): String = when (mode) {
        WordingMode.GEN_Z -> "Gen Z"
        WordingMode.CLASSIC -> "Classic"
    }

    /** Also what the first start says. Only a phone reports crashes and needs it for the titles. */
    fun shareUsageDetail(isPhone: Boolean): String {
        val usage = "How you use the app, such as how many tasks you finish."
        val never = "Never what is in your tasks, notes or calendar."
        return if (isPhone) {
            "$usage Crash reports go along with it. $never When this is off, AI on this phone " +
                "writes no titles."
        } else {
            "$usage The Mac app sends no crash reports. $never"
        }
    }

    fun version(name: String): String = "Questline $name"

    companion object {
        const val TITLE = "Settings"
    }
}

val Words.settings: SettingsTexts get() = SettingsTexts(this)
