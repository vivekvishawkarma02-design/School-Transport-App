package com.example.domain

fun interface TimeProvider {
    fun nowMs(): Long
}

object SystemTimeProvider : TimeProvider {
    override fun nowMs(): Long = System.currentTimeMillis()
}

data class IstDate(
    val year: Int,
    val month: Int,
    val day: Int
) : Comparable<IstDate> {
    override fun compareTo(other: IstDate): Int {
        if (year != other.year) return year.compareTo(other.year)
        if (month != other.month) return month.compareTo(other.month)
        return day.compareTo(other.day)
    }

    fun toIsoString(): String {
        val y = year.toString().padStart(4, '0')
        val m = month.toString().padStart(2, '0')
        val d = day.toString().padStart(2, '0')
        return "$y-$m-$d"
    }

    fun toCompactString(): String {
        val y = year.toString().padStart(4, '0')
        val m = month.toString().padStart(2, '0')
        val d = day.toString().padStart(2, '0')
        return "$y$m$d"
    }
}

data class LastUpdatedDisplay(
    val formattedTextEn: String,
    val formattedTextHi: String,
    val isStale48h: Boolean
)

object IstDateClassifier {
    const val IST_OFFSET_MS: Long = (5L * 3600L + 30L * 60L) * 1000L
    const val MS_PER_DAY: Long = 86_400_000L
    const val STALE_THRESHOLD_MS: Long = 48L * 3600L * 1000L

    private val MONTH_NAMES_EN = arrayOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
    )

    private val ISO_DATE_REGEX = Regex("""^(\d{4})-(\d{2})-(\d{2})(?:[T\s].*)?$""")

    fun todayIst(nowMs: Long): IstDate = epochMsToIstDate(nowMs)

    fun epochMsToIstDate(epochMs: Long): IstDate {
        val istMs = epochMs + IST_OFFSET_MS
        val daysSinceEpoch = Math.floorDiv(istMs, MS_PER_DAY)
        return civilFromDays(daysSinceEpoch)
    }

    fun parseIsoDateOrNull(raw: String?): IstDate? {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val match = ISO_DATE_REGEX.matchEntire(trimmed) ?: return null
        val year = match.groupValues[1].toIntOrNull() ?: return null
        val month = match.groupValues[2].toIntOrNull() ?: return null
        val day = match.groupValues[3].toIntOrNull() ?: return null
        if (year !in 1970..2199 || month !in 1..12) return null
        val maxDay = daysInMonth(year, month)
        if (day !in 1..maxDay) return null
        return IstDate(year, month, day)
    }

    fun daysBetween(from: IstDate, to: IstDate): Int {
        val fromDays = daysFromCivil(from.year, from.month, from.day)
        val toDays = daysFromCivil(to.year, to.month, to.day)
        return (toDays - fromDays).toInt()
    }

    fun formatIstDate(date: IstDate): String {
        val monthLabel = MONTH_NAMES_EN[date.month - 1]
        val dayLabel = date.day.toString().padStart(2, '0')
        return "$dayLabel $monthLabel ${date.year}"
    }

    fun addDays(date: IstDate, days: Int): IstDate {
        val epochDays = daysFromCivil(date.year, date.month, date.day) + days.toLong()
        return civilFromDays(epochDays)
    }

    fun istEndOfDayEpochMs(date: IstDate): Long {
        val nextDayEpochDays = daysFromCivil(date.year, date.month, date.day) + 1L
        return nextDayEpochDays * MS_PER_DAY - IST_OFFSET_MS - 1L
    }

    fun expireAtMsForDatePlusDays(date: IstDate, days: Int = 8): Long =
        istEndOfDayEpochMs(addDays(date, days))

    fun expireAtMsFromEpochPlusDays(epochMs: Long, days: Int = 8): Long =
        epochMs + days.toLong() * MS_PER_DAY

    fun formatIstTime(epochMs: Long?): String {
        if (epochMs == null || epochMs <= 0L) return "—"
        val istMs = epochMs + IST_OFFSET_MS
        val dayMs = Math.floorMod(istMs, MS_PER_DAY)
        val hour = (dayMs / 3_600_000L).toInt()
        val minute = ((dayMs % 3_600_000L) / 60_000L).toInt()
        return "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')} IST"
    }

    fun isStale48h(updatedAtMs: Long?, nowMs: Long): Boolean {
        if (updatedAtMs == null || updatedAtMs <= 0L) return false
        return (nowMs - updatedAtMs) > STALE_THRESHOLD_MS
    }

    fun formatLastUpdated(updatedAtMs: Long?, nowMs: Long): LastUpdatedDisplay {
        if (updatedAtMs == null || updatedAtMs <= 0L) {
            return LastUpdatedDisplay(
                formattedTextEn = "Update time unavailable",
                formattedTextHi = "अपडेट समय उपलब्ध नहीं",
                isStale48h = false
            )
        }
        val istMs = updatedAtMs + IST_OFFSET_MS
        val dayMs = Math.floorMod(istMs, MS_PER_DAY)
        val hour = (dayMs / 3_600_000L).toInt()
        val minute = ((dayMs % 3_600_000L) / 60_000L).toInt()
        val timeText = "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')} IST"

        val updatedDate = epochMsToIstDate(updatedAtMs)
        val today = todayIst(nowMs)
        val deltaDays = daysBetween(updatedDate, today)

        val (enDate, hiDate) = when (deltaDays) {
            0 -> "Today" to "आज"
            1 -> "Yesterday" to "कल"
            else -> {
                val formatted = formatIstDate(updatedDate)
                formatted to formatted
            }
        }
        return LastUpdatedDisplay(
            formattedTextEn = "$enDate, $timeText",
            formattedTextHi = "$hiDate, $timeText",
            isStale48h = isStale48h(updatedAtMs, nowMs)
        )
    }

    fun daysInMonth(year: Int, month: Int): Int = when (month) {
        1, 3, 5, 7, 8, 10, 12 -> 31
        4, 6, 9, 11 -> 30
        2 -> if (isLeapYear(year)) 29 else 28
        else -> 0
    }

    private fun isLeapYear(year: Int): Boolean =
        (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)

    // Howard Hinnant's civil-from-days / days-from-civil algorithms (1970-01-01 = day 0)
    private fun daysFromCivil(year: Int, month: Int, day: Int): Long {
        val y = year - if (month <= 2) 1 else 0
        val era = (if (y >= 0) y else y - 399) / 400
        val yoe = y - era * 400
        val doy = (153 * (month + if (month > 2) -3 else 9) + 2) / 5 + day - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146_097L + doe - 719_468L
    }

    private fun civilFromDays(daysSinceEpoch: Long): IstDate {
        val z = daysSinceEpoch + 719_468L
        val era = (if (z >= 0) z else z - 146_096L) / 146_097L
        val doe = z - era * 146_097L
        val yoe = (doe - doe / 1460 + doe / 36_524 - doe / 146_096) / 365
        val y = yoe + era * 400
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val d = (doy - (153 * mp + 2) / 5 + 1).toInt()
        val m = (mp + if (mp < 10) 3 else -9).toInt()
        val finalYear = (y + if (m <= 2) 1 else 0).toInt()
        return IstDate(finalYear, m, d)
    }
}
