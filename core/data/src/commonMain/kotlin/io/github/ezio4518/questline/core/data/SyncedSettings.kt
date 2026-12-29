package io.github.ezio4518.questline.core.data

import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.model.HandleColor
import io.github.ezio4518.questline.core.model.HandleSettings
import io.github.ezio4518.questline.core.model.NoticeKind
import io.github.ezio4518.questline.core.model.PanelSide
import io.github.ezio4518.questline.core.model.Settings
import io.github.ezio4518.questline.core.model.ThemeMode
import io.github.ezio4518.questline.core.model.WordingMode
import io.github.ezio4518.questline.core.sync.MergeRules
import kotlinx.datetime.LocalTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

internal const val SETTINGS = "settings"

/** Lists of notices. When two phones change one, both changes count. */
private val NOTICE_LISTS = setOf("mutedNotices", "wantedNotices")

private fun AppSettings.syncedBody(): JsonObject =
    rowJson.encodeToJsonElement(SyncedSettings.serializer(), toSynced()).jsonObject

/** What the server had, with what the user changed since these started again with the defaults. */
internal fun AppSettings.onTopOf(synced: JsonObject): AppSettings {
    val serializer = SyncedSettings.serializer()
    val old = rowJson.decodeFromJsonElement(serializer, synced)
    return with(serializer.replay(from = AppSettings().toSynced(), to = toSynced(), onto = old))
}

internal fun settingsTable(settings: SettingsRepository) = SyncedTable(
    SETTINGS,
    SyncedSettings.serializer(),
    SyncedTable.Rows(
        all = { listOf(settings.read().toSynced()) },
        id = { ONLY },
        save = { synced, seen ->
            // What the user changes at this moment comes after what was seen, so it stays.
            val isSaved = settings.update { now ->
                now.with(SyncedSettings.serializer().replay(seen, now.toSynced(), onto = synced))
            }
            check(isSaved) { "The settings were not saved" }
        },
        check = { AppSettings().with(it) }
    ),
    MergeRules(lists = NOTICE_LISTS),
    // Settings that nobody touched on a new phone must not count as an own change.
    firstBase = AppSettings().syncedBody()
)

/**
 * The settings that follow the user to another phone. Left out is what needs an answer on each
 * phone: the calendars, whether the panel is on, and whether usage is shared.
 *
 * A new field needs a default. An older app doesn't send it, and without a default this one could
 * not read any of its settings.
 */
@Serializable
internal data class SyncedSettings(
    val dayBoundary: LocalTime,
    val wake: LocalTime,
    val sleep: LocalTime,
    val mainQuestCap: Int,
    val escalation: Boolean,
    val autoRollover: Boolean,
    val theme: ThemeMode,
    val wallpaperColors: Boolean,
    val wording: WordingMode,
    val mutedNotices: List<NoticeKind>,
    /** Kinds that start turned off. A phone that doesn't know one yet can't turn it on for all. */
    val wantedNotices: List<NoticeKind>,
    val hideWithKeyboard: Boolean,
    val hideInFullScreen: Boolean,
    val handleSide: PanelSide,
    val handlePosition: Int,
    val handleLength: Int,
    val handleTouchWidth: Int,
    val handleVisibleWidth: Int,
    val handleOpacity: Int,
    val handleColor: HandleColor
)

internal fun AppSettings.toSynced() = SyncedSettings(
    dayBoundary = rules.dayBoundary,
    wake = rules.wake,
    sleep = rules.sleep,
    mainQuestCap = rules.mainQuestCap,
    escalation = rules.escalation,
    autoRollover = rules.autoRollover,
    theme = theme,
    wallpaperColors = wallpaperColors,
    wording = wording,
    mutedNotices = (mutedNotices - NoticeKind.OFF_AT_FIRST).sorted(),
    wantedNotices = (NoticeKind.OFF_AT_FIRST - mutedNotices).sorted(),
    hideWithKeyboard = panel.hideWithKeyboard,
    hideInFullScreen = panel.hideInFullScreen,
    handleSide = panel.handle.side,
    handlePosition = panel.handle.position,
    handleLength = panel.handle.length,
    handleTouchWidth = panel.handle.touchWidth,
    handleVisibleWidth = panel.handle.visibleWidth,
    handleOpacity = panel.handle.opacity,
    handleColor = panel.handle.color
)

internal fun AppSettings.with(synced: SyncedSettings): AppSettings = copy(
    rules = Settings(
        dayBoundary = minOf(synced.dayBoundary, Settings.LATEST_DAY_BOUNDARY),
        wake = synced.wake,
        sleep = synced.sleep,
        mainQuestCap = synced.mainQuestCap,
        escalation = synced.escalation,
        autoRollover = synced.autoRollover
    ),
    theme = synced.theme,
    wallpaperColors = synced.wallpaperColors,
    wording = synced.wording,
    mutedNotices = synced.mutedNotices.toSet() +
        (NoticeKind.OFF_AT_FIRST - synced.wantedNotices.toSet()),
    panel = panel.copy(
        hideWithKeyboard = synced.hideWithKeyboard,
        hideInFullScreen = synced.hideInFullScreen,
        handle = HandleSettings(
            side = synced.handleSide,
            position = synced.handlePosition,
            length = synced.handleLength,
            touchWidth = synced.handleTouchWidth,
            visibleWidth = synced.handleVisibleWidth,
            opacity = synced.handleOpacity,
            color = synced.handleColor
        )
    )
)
