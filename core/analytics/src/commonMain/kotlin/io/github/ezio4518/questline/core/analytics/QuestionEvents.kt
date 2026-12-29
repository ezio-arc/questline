package io.github.ezio4518.questline.core.analytics

private enum class OfferAction { TURN_ON, NOT_NOW }

/** The user answered the card on Today that offers what needs [permission]. */
suspend fun AnalyticsTracker.offerAnswered(permission: Permission, isWanted: Boolean) = track(
    listOf(
        AnalyticsEvent(EventName.OFFER_ANSWERED) {
            put(Property.PERMISSION, permission)
            put(Property.ACTION, if (isWanted) OfferAction.TURN_ON else OfferAction.NOT_NOW)
        }
    )
)

internal suspend fun AnalyticsTracker.permissionAsked(permission: Permission) = track(
    listOf(AnalyticsEvent(EventName.PERMISSION_ASKED) { put(Property.PERMISSION, permission) })
)

internal suspend fun AnalyticsTracker.permissionAnswered(
    permission: Permission,
    isGranted: Boolean
) = track(
    listOf(
        AnalyticsEvent(EventName.PERMISSION_RESULT) {
            put(Property.PERMISSION, permission)
            put(Property.GRANTED, isGranted)
        }
    )
)
