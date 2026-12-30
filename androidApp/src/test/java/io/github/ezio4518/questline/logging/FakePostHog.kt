package io.github.ezio4518.questline.logging

import com.posthog.PostHogInterface
import java.lang.reflect.Proxy

/** @param answer gets the name of each function that is called, and what it was called with. */
internal fun fakePostHog(answer: (String, List<Any?>) -> Any?): PostHogInterface =
    Proxy.newProxyInstance(
        PostHogInterface::class.java.classLoader,
        arrayOf(PostHogInterface::class.java)
    ) { _, function, values ->
        answer(function.name, values.orEmpty().toList())
    } as PostHogInterface
