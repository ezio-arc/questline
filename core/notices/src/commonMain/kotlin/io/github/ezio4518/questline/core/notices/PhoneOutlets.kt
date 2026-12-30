package io.github.ezio4518.questline.core.notices

/** What the [NoticeEngine] moves on the phone, and what it has to know of it. */
class PhoneOutlets(
    internal val alarm: AlarmClock,
    internal val notifier: Notifier,
    internal val app: AppInFront,
    internal val clock: DeviceClock
)
