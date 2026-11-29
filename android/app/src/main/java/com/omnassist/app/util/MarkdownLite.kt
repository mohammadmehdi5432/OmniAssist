package com.omnassist.app.util

import android.text.Html
import android.text.Spanned
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

/**
 * Tiny markdown subset used in Explain answers: **bold**, *italic*, `code`, line breaks.
 */
object MarkdownLite {

    fun toSpanned(raw: String): Spanned {
        val escaped = raw
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
        // Bold first, then protect tags, then italic on remaining *...*
        var withMarks = escaped
            .replace(Regex("""\*\*(.+?)\*\*"""), "<b>$1</b>")
            .replace(Regex("""__(.+?)__"""), "<b>$1</b>")
        withMarks = withMarks
            .replace(Regex("""\*([^*\n]+)\*"""), "<i>$1</i>")
            .replace(Regex("""`([^`]+)`"""), "<tt>$1</tt>")
            .replace("\n", "<br/>")
        return Html.fromHtml(withMarks, Html.FROM_HTML_MODE_LEGACY)
    }

    fun toAnnotated(raw: String): AnnotatedString = buildAnnotatedString {
        val pattern = Regex("""(\*\*[^*]+\*\*|__[^_]+__|\*[^*]+\*|`[^`]+`)""")
        var last = 0
        for (match in pattern.findAll(raw)) {
            append(raw.substring(last, match.range.first))
            val token = match.value
            when {
                token.startsWith("**") && token.endsWith("**") ->
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(token.removeSurrounding("**"))
                    }
                token.startsWith("__") && token.endsWith("__") ->
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(token.removeSurrounding("__"))
                    }
                token.startsWith("*") && token.endsWith("*") ->
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        append(token.removeSurrounding("*"))
                    }
                token.startsWith("`") && token.endsWith("`") ->
                    withStyle(SpanStyle(fontFamily = FontFamily.Monospace)) {
                        append(token.removeSurrounding("`"))
                    }
                else -> append(token)
            }
            last = match.range.last + 1
        }
        if (last < raw.length) append(raw.substring(last))
    }
}
