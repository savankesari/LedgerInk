package com.example.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object CurrencyFormatter {

    /**
     * Formats paise (Long) into standard Indian Rupee notation (e.g., ₹1,25,450 or ₹485.50).
     */
    fun formatPaise(paise: Long, includeDecimalsWhenZero: Boolean = false): String {
        val isNegative = paise < 0
        val absPaise = abs(paise)
        val rupees = absPaise / 100
        val cents = absPaise % 100

        val formattedRupees = formatIndianCommas(rupees)
        val decimalSuffix = when {
            cents > 0L -> String.format(Locale.US, ".%02d", cents)
            includeDecimalsWhenZero -> ".00"
            else -> ""
        }
        val sign = if (isNegative) "-" else ""
        return "${sign}₹$formattedRupees$decimalSuffix"
    }

    fun formatCompactPaise(paise: Long): String {
        val rupees = abs(paise) / 100.0
        return when {
            rupees >= 100_000 -> String.format(Locale.US, "₹%.1fL", rupees / 100_000.0)
            rupees >= 1_000 -> String.format(Locale.US, "₹%.1fk", rupees / 1_000.0)
            else -> "₹${rupees.toLong()}"
        }
    }

    private fun formatIndianCommas(number: Long): String {
        val s = number.toString()
        if (s.length <= 3) return s
        val lastThree = s.substring(s.length - 3)
        val remaining = s.substring(0, s.length - 3)
        val groups = mutableListOf<String>()
        var i = remaining.length
        while (i > 0) {
            val start = (i - 2).coerceAtLeast(0)
            groups.add(0, remaining.substring(start, i))
            i = start
        }
        return groups.joinToString(",") + "," + lastThree
    }

    fun formatDateTime(timestamp: Long): String {
        val sdf = SimpleDateFormat("dd MMM, hh:mm a", Locale.US)
        return sdf.format(Date(timestamp))
    }

    fun formatShortDate(timestamp: Long): String {
        val sdf = SimpleDateFormat("dd MMM", Locale.US)
        return sdf.format(Date(timestamp))
    }
}
