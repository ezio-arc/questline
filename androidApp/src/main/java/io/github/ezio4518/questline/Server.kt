package io.github.ezio4518.questline

import io.github.ezio4518.questline.core.sync.Backend

/** Public, as every copy of the app has it. The rules in the database protect the data. */
internal val server = Backend(
    url = "https://ziudmtvoyhtebmszqkgz.supabase.co",
    key = "sb_publishable_AO0USZy6kVUIqpd1HfHqYw_5XvZ_ncJ"
)

/** The web client of the Google project, as Google makes the token for the server. Also public. */
internal const val GOOGLE_WEB_CLIENT =
    "887040722071-1fqn5g5hn7atkdhrd4jksl4hjc6a9llk.apps.googleusercontent.com"

/** Lets the app send events to our PostHog project, and read nothing. Also public. */
internal const val POSTHOG_TOKEN = "phc_mnnBWUM2ZafL4tf2U8rkotH8qtbAyRH4euwXqCnTknwy"

/** Where the app gets its next version from. */
internal const val RELEASES = "https://github.com/ezio4518/questline/releases"

/** Lets the app send recordings to our Clarity project. Also public. */
internal const val CLARITY_PROJECT = "zzn1n2yprn"
