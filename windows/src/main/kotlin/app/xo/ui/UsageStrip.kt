package app.xo.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.xo.data.Usage

/**
 * 0.5.3: a sub's traffic and days left in one small line, and under it the
 * last 7 days as paired bars (download full colour, upload faint), about a
 * fingertip tall. Shown only when the server sends subscription-userinfo.
 */
@Composable
fun UsageStrip(u: Usage, accent: Color, modifier: Modifier = Modifier) {
    val today = Usage.today()
    val week = u.week(today)
    val left = u.daysLeft()
    val line = buildString {
        append(Usage.size(u.used))
        if (u.total > 0) append(" از ").append(Usage.size(u.total))
        append(if (left == null) "  ·  بدون تاریخ پایان" else if (left == 0) "  ·  تمام شده" else "  ·  $left روز مانده")
    }
    val low = (u.total > 0 && u.used >= u.total * 0.9) || (left != null && left <= 3)
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(line, color = if (low) Xo.Bad else Xo.Soft, fontSize = 11.sp, modifier = Modifier.weight(1f))
            week.last()?.let { (up, down) ->
                Text("امروز ↓${Usage.size(down)} ↑${Usage.size(up)}", color = Xo.Soft, fontSize = 10.sp)
            }
        }
        if (u.total > 0) {
            Spacer(Modifier.height(4.dp))
            val f = (u.used.toFloat() / u.total).coerceIn(0f, 1f)
            Canvas(Modifier.fillMaxWidth().height(3.dp)) {
                drawRoundRect(Xo.Line, cornerRadius = CornerRadius(2f, 2f))
                // right to left: the used part starts at the right edge
                drawRoundRect(if (low) Xo.Bad else accent, topLeft = Offset(size.width * (1 - f), 0f),
                    size = Size(size.width * f, size.height), cornerRadius = CornerRadius(2f, 2f))
            }
        }
        if (week.any { it != null }) {
            Spacer(Modifier.height(5.dp))
            val max = week.filterNotNull().maxOfOrNull { maxOf(it.first, it.second) }?.coerceAtLeast(1) ?: 1
            Canvas(Modifier.fillMaxWidth().height(22.dp)) {
                val slot = size.width / 7f
                val bar = (slot * 0.28f).coerceAtMost(7.dp.toPx())
                week.forEachIndexed { i, d ->
                    // oldest on the right, today on the left (reads right to left)
                    val cx = size.width - slot * (i + 0.5f)
                    if (d == null) {
                        drawRoundRect(Xo.Line, Offset(cx - bar, size.height - 2f), Size(bar * 2 + 2f, 2f))
                        return@forEachIndexed
                    }
                    fun h(v: Long) = if (v <= 0) 2f else (size.height * v / max).coerceAtLeast(2f)
                    val hd = h(d.second); val hu = h(d.first)
                    drawRoundRect(accent, Offset(cx + 1f, size.height - hd), Size(bar, hd), CornerRadius(2f, 2f))
                    drawRoundRect(accent.copy(alpha = 0.4f), Offset(cx - bar - 1f, size.height - hu), Size(bar, hu), CornerRadius(2f, 2f))
                }
            }
        }
    }
}
