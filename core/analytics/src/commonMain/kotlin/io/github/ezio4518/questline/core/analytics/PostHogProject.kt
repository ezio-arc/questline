package io.github.ezio4518.questline.core.analytics

import io.github.ezio4518.questline.core.data.Stoppable

/** Our project at PostHog. It is in the EU, and its events can't be moved to another region. */
object PostHogProject {
    const val HOST = "https://eu.i.posthog.com"

    /**
     * Lets the app send events and read its flags, but no events. Public, as every copy of the app
     * has it.
     */
    const val TOKEN = "phc_mnnBWUM2ZafL4tf2U8rkotH8qtbAyRH4euwXqCnTknwy"
}

/** @param build the version code. The flag `stop-panel-7` stops the panel in version 7 alone. */
fun stopsFor(build: Int, isOn: (String) -> Boolean): Set<Stoppable> =
    Stoppable.entries.filter { isOn(it.key) || isOn("${it.key}-$build") }.toSet()
