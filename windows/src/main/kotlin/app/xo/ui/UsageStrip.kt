package app.xo.ui

import app.xo.data.Lang
import app.xo.data.tl
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.xo.data.Usage

/** 0.6.1: download and upload colours of the usage chart (green and red, as most traffic charts use). */
val DownColor = Color(0xFF22D37E)
val UpColor = Color(0xFFFF5C7A)

/**
 * A sub's traffic: one line (used, of total, days left), the quota bar, and
 * the last 7 days as two columns a day, download and upload side by side,
 * with the day under them. 0.6.1: every part keeps its height even when this
 * sub has no figure for it ([u] null or unknown), so switching sub tabs never
 * moves the config list. The chart can be turned off in settings (0.5.5).
 */
@Composable
fun UsageStrip(u: Usage?, accent: Color, modifier: Modifier = Modifier, chart: Boolean = true, trailing: @Composable () -> Unit = {}) {
    val known = u != null && u.known
    val today = Usage.today()
    val week: List<Pair<Long, Long>?> = if (known) u!!.week(today) else List(7) { null }
    val left = if (known) u!!.daysLeft() else null
    val line = if (!known) "" else buildString {
        append(sz(u!!.used))
        if (u.total > 0) append(tl(" از ", " of ")).append(sz(u.total))
        append(if (left == null) tl("  ·  بدون تاریخ پایان", "  ·  no end date") else if (left == 0) tl("  ·  تمام شده", "  ·  expired") else tl("  ·  $left روز مانده", "  ·  $left days left"))
    }
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    val low = known && ((u!!.total > 0 && u.used >= u.total * 0.9) || (left != null && left <= 3))
    Column(modifier) {
        Row(Modifier.fillMaxWidth().height(28.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(line, color = if (low) Xo.Bad else Xo.Soft, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            trailing()
        }
        Spacer(Modifier.height(4.dp))
        // the quota bar's place is kept even when the sub has no total
        Canvas(Modifier.fillMaxWidth().height(3.dp)) {
            if (!known || u!!.total <= 0) return@Canvas
            val f = (u.used.toFloat() / u.total).coerceIn(0f, 1f)
            drawRoundRect(Xo.Line, cornerRadius = CornerRadius(2f, 2f))
            drawRoundRect(if (low) Xo.Bad else accent, topLeft = Offset(if (rtl) size.width * (1 - f) else 0f, 0f),
                size = Size(size.width * f, size.height), cornerRadius = CornerRadius(2f, 2f))
        }
        if (chart) {
            Spacer(Modifier.height(8.dp))
            val max = week.filterNotNull().maxOfOrNull { maxOf(it.first, it.second) }?.coerceAtLeast(1) ?: 1
            Canvas(Modifier.fillMaxWidth().height(40.dp)) {
                val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                for (k in 1..2) {
                    val y = size.height * k / 3f
                    drawLine(Xo.Line.copy(alpha = 0.6f), Offset(0f, y), Offset(size.width, y), 1f, pathEffect = dash)
                }
                drawLine(Xo.Line, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f)
                val slot = size.width / 7f
                val w = (slot * 0.2f).coerceIn(4f, 18.dp.toPx())
                val gap = 2.dp.toPx()
                val r = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                week.forEachIndexed { i, d ->
                    if (d == null) return@forEachIndexed
                    val cx = if (rtl) size.width - slot * (i + 0.5f) else slot * (i + 0.5f)
                    // download first in reading order, upload after it
                    val xd = if (rtl) cx + gap / 2 else cx - gap / 2 - w
                    val xu = if (rtl) cx - gap / 2 - w else cx + gap / 2
                    val a = 1f
                    fun bar(x: Float, v: Long, c: Color) {
                        if (v <= 0) return
                        val h = (size.height * v / max).coerceAtLeast(2f)
                        // rounded top, square foot
                        drawRoundRect(c.copy(alpha = a), Offset(x, size.height - h), Size(w, h), r)
                        if (h > r.y) drawRect(c.copy(alpha = a), Offset(x, size.height - r.y), Size(w, r.y))
                    }
                    bar(xd, d.second, DownColor)
                    bar(xu, d.first, UpColor)
                }
            }
            Spacer(Modifier.height(3.dp))
            Row(Modifier.fillMaxWidth()) {
                for (i in 0 until 7) {
                    val d = today - 6 + i
                    Text(if (i == 6) tl("امروز", "Today") else dayLabel(d), color = if (i == 6) Xo.Ink else Xo.Dim, fontSize = 9.sp,
                        maxLines = 1, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth().height(22.dp), verticalAlignment = Alignment.CenterVertically) {
                Legend(DownColor, tl("دانلود", "Download"))
                Spacer(Modifier.width(12.dp))
                Legend(UpColor, tl("آپلود", "Upload"))
                Spacer(Modifier.weight(1f))
                week.last()?.takeIf { it.first + it.second > 0 }?.let { (up, down) ->
                    Text(tl("امروز ↓${sz(down)} ↑${sz(up)}", "Today ↓${sz(down)} ↑${sz(up)}"), color = Xo.Soft, fontSize = 10.sp)
                }
            }
        }
    }
}

@Composable
private fun Legend(c: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(c))
        Spacer(Modifier.width(4.dp))
        Text(label, color = Xo.Soft, fontSize = 10.sp)
    }
}

private val JALALI_MONTHS = listOf("فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور", "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند")
private val EN_MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/** A day (days since 1970-01-01, local) as "Dec 28" in English, or "۷ دی" (Persian calendar) in Persian. */
fun dayLabel(epochDay: Long): String {
    val (y, m, d) = civil(epochDay)
    if (Lang.en) return "${EN_MONTHS[m - 1]} $d"
    val (_, jm, jd) = jalali(y, m, d)
    return "${faDigits(jd)} ${JALALI_MONTHS[jm - 1]}"
}

/** Gregorian year, month, day of a day number (H. Hinnant's civil_from_days). */
fun civil(z0: Long): Triple<Int, Int, Int> {
    val z = z0 + 719468
    val era = Math.floorDiv(z, 146097L)
    val doe = z - era * 146097
    val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
    val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
    val mp = (5 * doy + 2) / 153
    val d = (doy - (153 * mp + 2) / 5 + 1).toInt()
    val m = (if (mp < 10) mp + 3 else mp - 9).toInt()
    val y = (yoe + era * 400 + if (m <= 2) 1 else 0).toInt()
    return Triple(y, m, d)
}

/** Persian (Jalali) date of a Gregorian one. */
fun jalali(gy: Int, gm: Int, gd: Int): Triple<Int, Int, Int> {
    val gdm = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
    val gy2 = if (gm > 2) gy + 1 else gy
    var days = 355666 + 365 * gy + (gy2 + 3) / 4 - (gy2 + 99) / 100 + (gy2 + 399) / 400 + gd + gdm[gm - 1]
    var jy = -1595 + 33 * (days / 12053); days %= 12053
    jy += 4 * (days / 1461); days %= 1461
    if (days > 365) { jy += (days - 1) / 365; days = (days - 1) % 365 }
    val jm = if (days < 186) 1 + days / 31 else 7 + (days - 186) / 30
    val jd = 1 + if (days < 186) days % 31 else (days - 186) % 30
    return Triple(jy, jm, jd)
}

/** A size kept left to right inside a Persian line ("35.1 GB", not "GB 35.1"). */
private fun sz(b: Long) = "\u2066" + Usage.size(b) + "\u2069"

private fun faDigits(n: Int) = n.toString().map { if (it.isDigit()) '۰' + (it - '0') else it }.joinToString("")
