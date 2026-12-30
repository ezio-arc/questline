package io.github.ezio4518.questline.core.notices

import io.github.ezio4518.questline.core.rules.Notice
import io.github.ezio4518.questline.core.words.ClockStyle
import kotlin.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow

internal val NoticeCard.line get() = "$title | $text"

internal class FakePhone :
    NoticeLogStore,
    AlarmClock,
    Notifier,
    AppInFront,
    DeviceClock {
    var log = NoticeLog()
    var alarm: Instant? = null
    var showsNotices = true
    var showsApp = false
    override val style = MutableStateFlow(ClockStyle.HOURS_12)

    /** By their keys. Nobody puts one away here. */
    val shown = mutableMapOf<String, NoticeCard>()
    val said = mutableListOf<String>()
    val silent = mutableListOf<Boolean>()

    override fun check() = Unit

    override suspend fun read() = log

    override suspend fun write(log: NoticeLog) {
        this.log = log
    }

    override fun wakeAt(instant: Instant) {
        alarm = instant
    }

    override fun show(card: NoticeCard, isSilent: Boolean): Boolean {
        if (!showsNotices) return false
        said += card.line
        silent += isSilent
        shown[card.notice.key] = card
        return true
    }

    override fun refresh(card: NoticeCard) {
        if (card.notice.key in shown) shown[card.notice.key] = card
    }

    override fun hide(notice: Notice) {
        shown -= notice.key
    }

    override fun keep(keys: Set<String>) {
        shown.keys.retainAll(keys)
    }

    override fun isSeen() = showsApp
}
