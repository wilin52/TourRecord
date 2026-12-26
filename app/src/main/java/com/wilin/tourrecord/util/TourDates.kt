package com.wilin.tourrecord.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

/** 日期展示与“一周”规则相关的工具。 */
object TourDates {
    private const val DAY_MILLIS = 24L * 60L * 60L * 1000L

    private val dayFormat = SimpleDateFormat("yyyy年M月d日", Locale.CHINA)
    private val shortDayFormat = SimpleDateFormat("M月d日", Locale.CHINA)
    private val timeFormat = SimpleDateFormat("yyyy年M月d日 HH:mm", Locale.CHINA)
    private val monthDayFormat = SimpleDateFormat("M月d日", Locale.CHINA)

    fun formatDay(millis: Long): String = synchronized(dayFormat) {
        dayFormat.format(Date(millis))
    }

    fun formatDateTime(millis: Long): String = synchronized(timeFormat) {
        timeFormat.format(Date(millis))
    }

    fun formatShortDay(millis: Long): String = synchronized(shortDayFormat) {
        shortDayFormat.format(Date(millis))
    }

    fun formatMonthDay(millis: Long): String = synchronized(monthDayFormat) {
        monthDayFormat.format(Date(millis))
    }

    /**
     * 展示一个时间范围：
     * 同一天 -> 2024年11月1日
     * 同年   -> 2024年11月1日 – 11月19日
     * 跨年   -> 2024年12月30日 – 2025年1月5日
     */
    fun formatRange(startMillis: Long, endMillis: Long): String {
        if (startMillis <= 0L) return "未知日期"
        if (endMillis <= 0L || endMillis <= startMillis) return formatDay(startMillis)
        val start = Calendar.getInstance().apply { timeInMillis = startMillis }
        val end = Calendar.getInstance().apply { timeInMillis = endMillis }
        val sameDay = start.get(Calendar.YEAR) == end.get(Calendar.YEAR) &&
            start.get(Calendar.DAY_OF_YEAR) == end.get(Calendar.DAY_OF_YEAR)
        if (sameDay) return formatDay(startMillis)
        return if (start.get(Calendar.YEAR) == end.get(Calendar.YEAR)) {
            "${formatDay(startMillis)} – ${formatMonthDay(endMillis)}"
        } else {
            "${formatDay(startMillis)} – ${formatDay(endMillis)}"
        }
    }

    /** 含首尾的日历天数，例如 11.1 到 11.19 返回 19。 */
    fun inclusiveDayCount(startMillis: Long, endMillis: Long): Int {
        if (startMillis <= 0L || endMillis < startMillis) return 0
        val start = dayStart(startMillis)
        val end = dayStart(endMillis)
        return ((end - start).toDouble() / DAY_MILLIS).roundToLong().toInt() + 1
    }

    fun dayStart(millis: Long): Long {
        val calendar = Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return calendar.timeInMillis
    }

}
