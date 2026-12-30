package io.github.ezio4518.questline.core.data

internal enum class Event {
    CHANGE_NOT_SAVED,
    TASKS_NOT_READ,
    CHANGES_NOT_READ,
    SETTINGS_NOT_READ,
    SETTINGS_LOST,
    SETTINGS_NOT_SAVED,
    INBOX_NOT_READ,
    CONNECTION_NOT_CHANGED
}

internal enum class EventField { PROBLEM, SOURCE, SURFACE, CHANGE }
