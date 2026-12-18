package com.gymlog.app.ui.overview

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gymlog.app.data.core.CoreFormat.fmt
import com.gymlog.app.data.core.fmtK
import com.gymlog.app.data.inChinese
import com.gymlog.app.data.plural
import com.gymlog.app.data.tr
import kotlin.math.abs

// The 总览's charts, drawn the way the web page draws its SVGs: the same scales and labels.

/** The three parts of the daily energy, light to strong: basal, everyday activity, training. */
@Composable
fun energyColors(): List<Color> {
    val p = MaterialTheme.colorScheme.primary
    return listOf(p.copy(alpha = 0.22f), p.copy(alpha = 0.5f), p)
}

/** The day's total as one bar of its three parts. */
@Composable
fun EnergySplitBar(bmr: Float, neat: Float, ex: Float, modifier: Modifier = Modifier) {
    val c = energyColors()
    Row(modifier.height(10.dp).clip(RoundedCornerShape(50))) {
        listOf(bmr, neat, ex).forEachIndexed { i, share ->
            if (share > 0f) Box(Modifier.weight(share).fillMaxHeight().background(c[i]))
        }
    }
}

/** The week's daily totals, each split in its parts, with what was eaten as a tick; tap a day. */
@Composable
fun EnergyWeekBars(bars: List<EnergyBar>, max: Double, selected: java.time.LocalDate, onPick: (java.time.LocalDate) -> Unit) {
    val c = energyColors()
    val tick = MaterialTheme.colorScheme.onSurface
    val dim = MaterialTheme.colorScheme.surfaceVariant
    Row(Modifier.fillMaxWidth().height(140.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        bars.forEach { b ->
            Column(
                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(6.dp))
                    .background(if (b.ds == selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                    .clickable(enabled = b.total != null) { onPick(b.ds) }
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Canvas(Modifier.weight(1f).fillMaxWidth()) {
                    val total = b.total
                    if (total == null || max <= 0) {
                        drawRoundRect(dim, topLeft = Offset(0f, size.height * 0.9f), size = Size(size.width, size.height * 0.1f))
                        return@Canvas
                    }
                    val h = size.height * (total / max * 0.92).toFloat()
                    var y = size.height
                    // Bottom up: basal, everyday activity, training.
                    listOf(b.bmr, b.neat, b.ex).forEachIndexed { i, v ->
                        val sh = (h * v / total).toFloat()
                        if (sh > 0f) drawRect(c[i], topLeft = Offset(0f, y - sh), size = Size(size.width, sh))
                        y -= sh
                    }
                    if (b.intake > 0) {
                        val ty = size.height - size.height * (b.intake / max * 0.92).toFloat()
                        drawLine(tick, Offset(-4f, ty), Offset(size.width + 4f, ty), strokeWidth = 5f)
                    }
                }
                Text(b.label, style = MaterialTheme.typography.labelSmall, fontWeight = if (b.ds == selected) FontWeight.Bold else null)
            }
        }
    }
}

/** Weekly volume bars on a 0–nice-top axis; a tap shows that week underneath. */
@Composable
fun VolumeChart(bars: List<VolumeBar>) {
    var picked by remember(bars) { mutableStateOf(bars.lastIndex) }
    val measurer = rememberTextMeasurer()
    val axis = MaterialTheme.colorScheme.onSurfaceVariant
    val grid = MaterialTheme.colorScheme.outlineVariant
    val bar = MaterialTheme.colorScheme.primary
    val dim = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    val ticks = niceTicks(bars.maxOf { it.vol }.takeIf { it > 0 } ?: 1000.0, 4)
    val top = ticks.last()
    val labelStyle = TextStyle(fontSize = 10.sp, color = axis)
    Column {
        Canvas(
            Modifier.fillMaxWidth().height(190.dp).pointerInput(bars) {
                detectTapGestures { o ->
                    val left = 40.dp.toPx()
                    val band = (size.width - left) / bars.size
                    picked = ((o.x - left) / band).toInt().coerceIn(0, bars.lastIndex)
                }
            },
        ) {
            val left = 40.dp.toPx()
            val bottom = 22.dp.toPx()
            val ih = size.height - bottom - 8.dp.toPx()
            val iw = size.width - left
            fun y(v: Double) = (8.dp.toPx() + ih - (v / top) * ih).toFloat()
            ticks.forEach { t ->
                drawLine(grid, Offset(left, y(t)), Offset(size.width, y(t)), strokeWidth = 1f)
                val tl = measurer.measure(fmtK(t), labelStyle)
                drawText(tl, topLeft = Offset(left - 6.dp.toPx() - tl.size.width, y(t) - tl.size.height / 2))
            }
            val band = iw / bars.size
            val bw = (band * 0.6f).coerceIn(6.dp.toPx(), 30.dp.toPx())
            val every = if (band < 36.dp.toPx()) 2 else 1
            bars.forEachIndexed { i, d ->
                val cx = left + band * i + band / 2
                if (d.vol > 0) {
                    drawRoundRect(
                        if (d.current || i == picked) bar else dim,
                        topLeft = Offset(cx - bw / 2, y(d.vol)), size = Size(bw, y(0.0) - y(d.vol)), cornerRadius = CornerRadius(4.dp.toPx()),
                    )
                }
                if ((bars.size - 1 - i) % every == 0) {
                    val tl = measurer.measure(d.label, labelStyle)
                    drawText(tl, topLeft = Offset(cx - tl.size.width / 2, size.height - tl.size.height))
                }
            }
        }
        Text(bars[picked].tip, style = MaterialTheme.typography.bodySmall, color = axis)
    }
}

/** Weight dots and their 7-day mean line on the page's axis; a tap shows the nearest weigh-in. */
@Composable
fun WeightTrendChart(c: WeightChart) {
    var picked by remember(c) { mutableStateOf(c.points.lastIndex) }
    val measurer = rememberTextMeasurer()
    val axis = MaterialTheme.colorScheme.onSurfaceVariant
    val grid = MaterialTheme.colorScheme.outlineVariant
    val dot = MaterialTheme.colorScheme.primary
    val line = MaterialTheme.colorScheme.tertiary
    val labelStyle = TextStyle(fontSize = 10.sp, color = axis)
    val strong = TextStyle(fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
    Column {
        Canvas(
            Modifier.fillMaxWidth().height(190.dp).pointerInput(c) {
                detectTapGestures { o ->
                    val left = 40.dp.toPx()
                    val iw = size.width - left - 40.dp.toPx()
                    picked = c.points.indices.minBy { abs(left + c.points[it].x * iw - o.x) }
                }
            },
        ) {
            val left = 40.dp.toPx()
            val right = 40.dp.toPx()
            val bottom = 22.dp.toPx()
            val topPad = 8.dp.toPx()
            val ih = size.height - bottom - topPad
            val iw = size.width - left - right
            fun x(f: Float) = left + f * iw
            fun y(v: Double) = (topPad + ih - (v - c.ymin) / (c.ymax - c.ymin) * ih).toFloat()
            var v = c.ymin
            while (v <= c.ymax + c.step * 1e-6) {
                val vv = Math.round(v * 100) / 100.0
                drawLine(grid, Offset(left, y(vv)), Offset(size.width - right, y(vv)), strokeWidth = 1f)
                val tl = measurer.measure(fmt(vv), labelStyle)
                drawText(tl, topLeft = Offset(left - 6.dp.toPx() - tl.size.width, y(vv) - tl.size.height / 2))
                v += c.step
            }
            c.xLabels.forEachIndexed { k, s ->
                val tl = measurer.measure(s, labelStyle)
                val cx = left + iw * k / 3
                val lx = when (k) { 0 -> cx; 3 -> cx - tl.size.width; else -> cx - tl.size.width / 2 }
                drawText(tl, topLeft = Offset(lx, size.height - tl.size.height))
            }
            if (c.points.size > 1) {
                val p = Path()
                c.points.forEachIndexed { i, pt -> if (i == 0) p.moveTo(x(pt.x), y(pt.avg)) else p.lineTo(x(pt.x), y(pt.avg)) }
                // The area under the mean, fading down (openGym's charts).
                val area = Path().apply {
                    addPath(p)
                    lineTo(x(c.points.last().x), topPad + ih)
                    lineTo(x(c.points.first().x), topPad + ih)
                    close()
                }
                drawPath(area, androidx.compose.ui.graphics.Brush.verticalGradient(listOf(line.copy(alpha = 0.28f), line.copy(alpha = 0f)), startY = topPad, endY = topPad + ih))
                drawPath(p, line, style = Stroke(width = 2.5.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            }
            val px = x(c.points[picked].x)
            drawLine(grid, Offset(px, topPad), Offset(px, topPad + ih), strokeWidth = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))
            c.points.forEachIndexed { i, pt ->
                val last = i == c.points.lastIndex
                drawCircle(dot, radius = (if (last) 5 else 4).dp.toPx(), center = Offset(x(pt.x), y(pt.w)))
            }
            val lp = c.points.last()
            val tl = measurer.measure(fmt(lp.w), strong)
            drawText(tl, topLeft = Offset(x(lp.x) + 9.dp.toPx(), y(lp.w) - tl.size.height / 2))
        }
        Text(c.points[picked].tip.replace("\n", " · "), style = MaterialTheme.typography.bodySmall, color = axis)
    }
}

/** A lift's estimated 1RM over its workouts, the web's 110 × 34 sparkline. */
@Composable
fun Sparkline(vals: List<Double>, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.primary
    Canvas(modifier.size(110.dp, 34.dp)) {
        if (vals.isEmpty()) return@Canvas
        val w = size.width
        val h = size.height
        val lo = vals.min()
        val hi = vals.max()
        val rg = (hi - lo).takeIf { it != 0.0 } ?: 1.0
        fun px(i: Int) = if (vals.size == 1) w - 6.dp.toPx() else 4.dp.toPx() + i.toFloat() / (vals.size - 1) * (w - 10.dp.toPx())
        fun py(v: Double) = (h - 5.dp.toPx() - (v - lo) / rg * (h - 10.dp.toPx())).toFloat()
        if (vals.size > 1) {
            val line = Path()
            vals.forEachIndexed { i, v -> if (i == 0) line.moveTo(px(i), py(v)) else line.lineTo(px(i), py(v)) }
            val area = Path().apply { addPath(line); lineTo(px(vals.lastIndex), h); lineTo(px(0), h); close() }
            drawPath(area, color.copy(alpha = 0.12f))
            drawPath(line, color, style = Stroke(width = 2.dp.toPx()))
        }
        drawCircle(color, radius = 4.dp.toPx(), center = Offset(px(vals.lastIndex), py(vals.last())))
    }
}

/** The plates on one side of the bar, as the web page draws them (widest first). */
@Composable
fun PlatePicture(plates: List<Double>) {
    if (plates.isEmpty()) return
    // Width and height of each plate (as the page's PLATE), and a colour per weight.
    val spec = mapOf(25.0 to (10 to 46), 20.0 to (9 to 46), 15.0 to (8 to 46), 10.0 to (7 to 46), 5.0 to (6 to 30), 2.5 to (5 to 24), 1.25 to (4 to 18))
    val colors = mapOf(
        25.0 to Color(0xFFD32F2F), 20.0 to Color(0xFF1E5BD8), 15.0 to Color(0xFFF2B705), 10.0 to Color(0xFF2E9E4F),
        5.0 to Color(0xFF9E9E9E), 2.5 to Color(0xFFD32F2F), 1.25 to Color(0xFF9E9E9E),
    )
    val shaft = MaterialTheme.colorScheme.onSurfaceVariant
    val end = 29 + plates.sumOf { spec.getValue(it).first.toDouble() + 1.5 } + 12
    Canvas(Modifier.size(end.dp * 0.7f, 52.dp * 0.7f)) {
        val s = size.height / 52f
        val cy = 26f * s
        drawRoundRect(shaft, topLeft = Offset(0f, cy - 2f * s), size = Size(24f * s, 4f * s), cornerRadius = CornerRadius(1f * s))
        drawRoundRect(shaft, topLeft = Offset(26f * s, cy - 3.5f * s), size = Size(size.width - 26f * s, 7f * s), cornerRadius = CornerRadius(1.5f * s))
        drawRoundRect(shaft, topLeft = Offset(22f * s, cy - 9f * s), size = Size(5f * s, 18f * s), cornerRadius = CornerRadius(1f * s))
        var x = 29f
        plates.forEach { p ->
            val (pw, ph) = spec.getValue(p)
            drawRoundRect(colors.getValue(p), topLeft = Offset(x * s, cy - ph / 2f * s), size = Size(pw * s, ph * s), cornerRadius = CornerRadius(2f * s))
            x += pw + 1.5f
        }
    }
}

/** One muscle group's sets on a 0–scale track, the 10–20 band behind (renderGroups). */
@Composable
fun GroupBarRow(b: GroupBar, scale: Int) {
    val band = Color(0xFF30C158).copy(alpha = if (com.gymlog.app.ui.theme.LocalLianjiColors.current.dark) 0.28f else 0.22f)
    val fill = when (b.state) {
        1 -> MaterialTheme.colorScheme.error
        0 -> Color(0xFF2E9E4F)
        else -> MaterialTheme.colorScheme.primary
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(b.group, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(if (inChinese) 44.dp else 76.dp))
        BoxWithConstraints(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceVariant)) {
            Box(Modifier.offset(x = maxWidth * (10f / scale)).width(maxWidth * (10f / scale)).fillMaxHeight().background(band))
            Box(Modifier.width(maxWidth * b.share.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(50)).background(fill))
        }
        Text(tr("${b.sets} 组", plural(b.sets, "set"), "${b.sets} serie"), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End, modifier = Modifier.width(48.dp))
    }
}
