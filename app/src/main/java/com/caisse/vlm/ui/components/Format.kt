package com.caisse.vlm.ui.components

import com.caisse.vlm.i18n.L10n
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

/** "1 234 500 Ar": whole Ariary, grouped by thousands with a narrow space. */
fun formatAriary(amount: Long, signed: Boolean = false): String {
    val digits = groupThousands(kotlin.math.abs(amount))
    val sign = when {
        amount < 0 -> "−"
        signed && amount > 0 -> "+"
        else -> ""
    }
    return "$sign$digits Ar"
}

fun groupThousands(value: Long): String {
    val s = value.toString()
    val sb = StringBuilder()
    s.forEachIndexed { i, c ->
        if (i > 0 && (s.length - i) % 3 == 0) sb.append(' ')
        sb.append(c)
    }
    return sb.toString()
}

/** Masked amount (privacy). */
const val HIDDEN_AMOUNT = "••••• Ar"

/** Digits typed in an amount field -> Ariary (null when empty or not a number). */
fun parseAriary(text: String): Long? = text.filter(Char::isDigit).takeIf { it.isNotEmpty() && it.length <= 15 }?.toLongOrNull()

fun formatDate(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("d MMM yyyy", L10n.locale))

fun formatDayMonth(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("d MMM", L10n.locale))

fun formatMonth(m: YearMonth): String =
    m.format(DateTimeFormatter.ofPattern("LLLL yyyy", L10n.locale)).replaceFirstChar { it.titlecase(L10n.locale) }

fun formatPercent(share: Float): String = NumberFormat.getPercentInstance(L10n.locale).format(share.toDouble())
