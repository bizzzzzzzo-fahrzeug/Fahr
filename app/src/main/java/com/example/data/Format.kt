package com.example.data

import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

/** 24-hour clock time, as read in Germany: 22:57. */
fun formatClock(epochMillis: Long): String {
    val cal = Calendar.getInstance().apply { timeInMillis = epochMillis }
    val hh = cal.get(Calendar.HOUR_OF_DAY).toString().padStart(2, '0')
    val mm = cal.get(Calendar.MINUTE).toString().padStart(2, '0')
    return "$hh:$mm"
}

private fun startOfDay(epochMillis: Long): Long {
    val cal = Calendar.getInstance().apply {
        timeInMillis = epochMillis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return cal.timeInMillis
}

/** "Heute", "Gestern" or "12. Dez.", in the chosen language. */
fun dayLabel(epochMillis: Long, lang: Lang, nowMillis: Long = System.currentTimeMillis()): String {
    val strings = stringsFor(lang)
    val days = ((startOfDay(nowMillis) - startOfDay(epochMillis)) / 86_400_000.0).roundToInt()
    if (days == 0) return strings.today
    if (days == 1) return strings.yesterday
    val cal = Calendar.getInstance().apply { timeInMillis = epochMillis }
    return strings.formatDate(cal.get(Calendar.DAY_OF_MONTH), cal.get(Calendar.MONTH))
}

fun formatKm(value: Double): String {
    return "${String.format(Locale.US, "%.1f", value).replace('.', ',')} km"
}

fun isSameMonth(epochMillis: Long, nowMillis: Long = System.currentTimeMillis()): Boolean {
    val a = Calendar.getInstance().apply { timeInMillis = epochMillis }
    val b = Calendar.getInstance().apply { timeInMillis = nowMillis }
    return a.get(Calendar.MONTH) == b.get(Calendar.MONTH) && a.get(Calendar.YEAR) == b.get(Calendar.YEAR)
}

fun isTodayOrAfterStartOfDay(epochMillis: Long, nowMillis: Long = System.currentTimeMillis()): Boolean {
    return epochMillis >= startOfDay(nowMillis)
}

fun currentMonthIndex(nowMillis: Long = System.currentTimeMillis()): Int {
    return Calendar.getInstance().apply { timeInMillis = nowMillis }.get(Calendar.MONTH)
}
