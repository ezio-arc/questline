package io.github.ezio4518.questline.feature.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import io.github.ezio4518.questline.core.rules.linksIn

/**
 * [text] with links that open on a tap. A tap beside them goes to what is around the text.
 *
 * @param isCrossedOut the whole text is, and a link would lose that with a line of its own.
 */
@Composable
fun withLinks(text: String, isCrossedOut: Boolean = false): AnnotatedString {
    val color = MaterialTheme.colorScheme.primary
    return remember(text, color, isCrossedOut) {
        val lines = listOfNotNull(
            TextDecoration.Underline,
            TextDecoration.LineThrough.takeIf { isCrossedOut }
        )
        val style = SpanStyle(
            color = color.takeUnless { isCrossedOut } ?: SpanStyle().color,
            textDecoration = TextDecoration.combine(lines)
        )
        buildAnnotatedString {
            append(text)
            for (link in linksIn(text)) {
                addLink(
                    LinkAnnotation.Url(link.address, TextLinkStyles(style)),
                    start = link.range.first,
                    end = link.range.last + 1
                )
            }
        }
    }
}

/** A tap may reach nothing but a link here, so the text needs another way to be changed. */
@Composable
fun hasLinks(text: String): Boolean = remember(text) { linksIn(text).isNotEmpty() }

/** Every link inside [content] goes to [onOpen]. */
@Composable
fun LinkOpener(onOpen: (String) -> Unit, content: @Composable () -> Unit) {
    val handler = remember(onOpen) {
        object : UriHandler {
            override fun openUri(uri: String) = onOpen(uri)
        }
    }
    CompositionLocalProvider(LocalUriHandler provides handler, content = content)
}
