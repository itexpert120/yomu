package com.itexpert120.yomu.core.designsystem

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Whether the device shows the time as 21:30 rather than 9:30 PM; every time in the app follows it. */
@Composable
fun yomuUses24HourClock(): Boolean = DateFormat.is24HourFormat(LocalContext.current)

/** "21:30" or "9:30 PM". */
fun yomuClockTime(time: LocalTime, hours24: Boolean): String = time.format(DateTimeFormatter.ofPattern(if (hours24) "HH:mm" else "h:mm a", Locale.getDefault()))

/** "8:12 – 8:44 PM", "11:50 AM – 12:10 PM", "20:12 – 20:44"; one time when both fall in the same minute. */
fun yomuClockRange(from: LocalTime, to: LocalTime, hours24: Boolean): String {
    val end = yomuClockTime(to, hours24)
    val start = yomuClockTime(from, hours24)
    return when {
        start == end -> end
        !hours24 && (from.hour < 12) == (to.hour < 12) && from <= to -> "${from.format(DateTimeFormatter.ofPattern("h:mm", Locale.getDefault()))} – $end"
        else -> "$start – $end"
    }
}

/** "21:00" or "9 PM". */
fun yomuClockHour(hour: Int, hours24: Boolean): String = LocalTime.of(hour, 0).format(DateTimeFormatter.ofPattern(if (hours24) "HH:mm" else "h a", Locale.getDefault()))
