package io.github.ezio4518.questline.core.sync

/** Public, as every copy of the app has it. The rules in the database protect the data. */
private val realServer = Backend(
    url = "https://ziudmtvoyhtebmszqkgz.supabase.co",
    key = "sb_publishable_AO0USZy6kVUIqpd1HfHqYw_5XvZ_ncJ"
)

private val debugServer = Backend(
    url = "https://zuwtbbzjecfnimtuaxey.supabase.co",
    key = "sb_publishable_M9VUztTHFcrZ6qmH8_BHZA_12v3bral"
)

/** @param isPublished false for everything but a release, so that no try writes into a real account. */
fun questlineServer(isPublished: Boolean): Backend = if (isPublished) realServer else debugServer

/**
 * The name under which a device keeps the login. A debug app that is installed over the real one finds
 * its files, and would end that login by showing it to the other server.
 */
fun nameOfSession(isPublished: Boolean): String = if (isPublished) "session" else "debug_session"
