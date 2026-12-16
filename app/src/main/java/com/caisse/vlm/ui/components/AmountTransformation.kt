package com.caisse.vlm.ui.components

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

/** Shows the digits typed in an amount field grouped by thousands ("1250000" -> "1 250 000"). */
object ThousandsTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val out = if (raw.isEmpty() || raw.any { !it.isDigit() }) raw else groupDigits(raw)
        if (out == raw) return TransformedText(text, OffsetMapping.Identity)
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                // Separators placed before the digit at [offset].
                val separators = (1..offset).count { i -> i < raw.length && (raw.length - i) % 3 == 0 }
                return offset + separators
            }

            override fun transformedToOriginal(offset: Int): Int =
                out.take(offset).count { it.isDigit() }
        }
        return TransformedText(AnnotatedString(out), mapping)
    }

    private fun groupDigits(s: String): String = buildString {
        s.forEachIndexed { i, c ->
            if (i > 0 && (s.length - i) % 3 == 0) append(' ')
            append(c)
        }
    }
}
