package com.gymlog.app.ui.common

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gymlog.app.data.muscles.REGIONS
import com.gymlog.app.ui.theme.LianjiColors
import com.gymlog.app.ui.theme.LocalLianjiColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.float

/*
 * A body seen from the front and from the back, each muscle shaded by a level: openGym's BodyMap
 * (components/BodyMap.jsx, AGPL-3.0) drawn again in Compose, on MuscleMap's outlines (MIT, see
 * NOTICE.md). Levels run 0 (untouched) to 4; [BodyMapStyle] says what they mean in colour.
 */

/** One view of the body: its viewBox and the parsed outline of every part. */
class OutlineView(val x: Float, val y: Float, val w: Float, val h: Float, val parts: Map<String, List<Path>>)

class BodyOutlines(val maleFront: OutlineView, val maleBack: OutlineView, val femaleFront: OutlineView, val femaleBack: OutlineView) {
    companion object {
        @Volatile private var cache: BodyOutlines? = null

        val cached: BodyOutlines? get() = cache

        /** Read and parsed once (~94 KB of path data), off the main thread. */
        suspend fun load(context: Context): BodyOutlines = cache ?: withContext(Dispatchers.Default) {
            cache ?: parse(context.assets.open("body/body-paths.json").bufferedReader().use { it.readText() }).also { cache = it }
        }

        fun parse(text: String): BodyOutlines {
            val root = Json.parseToJsonElement(text).jsonObject
            fun view(sex: String, side: String): OutlineView {
                val v = root.getValue(sex).jsonObject.getValue(side).jsonObject
                val vb = v.getValue("vb").jsonArray.map { it.jsonPrimitive.float }
                val parts = v.getValue("p").jsonObject.mapValues { (_, list) ->
                    list.jsonArray.map { PathParser().parsePathString(it.jsonPrimitive.content).toPath() }
                }
                return OutlineView(vb[0], vb[1], vb[2], vb[3], parts)
            }
            return BodyOutlines(view("male", "front"), view("male", "back"), view("female", "front"), view("female", "back"))
        }
    }
}

private val MUSCLE_SLUGS = REGIONS.map { it.slug }.toSet()

/** What the levels mean: how much was trained (the accent), or how tired (yellow, orange, red). */
enum class BodyMapStyle { VOLUME, FATIGUE }

private val ACCENT_STEPS = listOf(0f, 0.32f, 0.56f, 0.78f, 1f)

/** The fill of a muscle at [level] (0–4). */
fun bodyLevelColor(c: LianjiColors, level: Int, style: BodyMapStyle, base: Color = bodyBase(c, false)): Color = when {
    level <= 0 -> base
    style == BodyMapStyle.FATIGUE -> when (level) {
        1, 2 -> Tints.Yellow
        3 -> Tints.Orange
        else -> Tints.Red
    }
    else -> lerp(base, c.accent, ACCENT_STEPS[level.coerceIn(0, 4)])
}

/** An untrained muscle, from the text colour so the body keeps its contrast in both looks. */
fun bodyBase(c: LianjiColors, mini: Boolean): Color = lerp(c.card, c.label, if (mini) 0.26f else if (c.dark) 0.16f else 0.11f)

private fun silhouette(c: LianjiColors, mini: Boolean): Color = lerp(c.card, c.label, if (mini) 0.34f else if (c.dark) 0.26f else 0.18f)

/**
 * Front and back side by side. [levels]: region slug -> 0..4. [height]: a fixed height (the small
 * map in a row); null fills the width. [description] is what a screen reader hears for the whole
 * picture; the shapes themselves are never announced.
 */
@Composable
fun BodyMap(
    levels: Map<String, Int>,
    modifier: Modifier = Modifier,
    style: BodyMapStyle = BodyMapStyle.VOLUME,
    female: Boolean = false,
    height: Dp? = null,
    description: String? = null,
) {
    val context = LocalContext.current
    val outlines by produceState(BodyOutlines.cached) { value = BodyOutlines.load(context) }
    val c = LocalLianjiColors.current
    val mini = height != null && height < 120.dp
    val o = outlines
    val front = o?.let { if (female) it.femaleFront else it.maleFront }
    val back = o?.let { if (female) it.femaleBack else it.maleBack }
    val ratio = front?.let { it.w / it.h } ?: (727f / 1280f)
    Row(
        modifier.clearAndSetSemantics { if (description != null) contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(if (mini) 2.dp else 10.dp, Alignment.CenterHorizontally),
    ) {
        for (v in listOf(front, back)) {
            val m = if (height != null) Modifier.height(height).aspectRatio(ratio) else Modifier.weight(1f).aspectRatio(ratio)
            if (v == null) {
                Spacer(m)
                continue
            }
            val base = bodyBase(c, mini)
            val sil = silhouette(c, mini)
            val stroke = c.card
            Canvas(m) {
                val s = size.height / v.h
                scale(s, s, pivot = Offset.Zero) {
                    translate(-v.x, -v.y) {
                        for ((slug, paths) in v.parts) {
                            val fill = if (slug in MUSCLE_SLUGS) bodyLevelColor(c, levels[slug] ?: 0, style, base) else sil
                            paths.forEach { p ->
                                drawPath(p, fill)
                                // A thin line in the card's colour between the muscles, in viewBox units.
                                drawPath(p, stroke, style = Stroke(width = if (mini) 8f else 4f))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A row of the swatches a map uses, with words: 「已恢复 ■ 恢复中 ■ …」. */
@Composable
fun BodyMapLegend(items: List<Pair<Int, String>>, style: BodyMapStyle, modifier: Modifier = Modifier) {
    val c = LocalLianjiColors.current
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        items.forEachIndexed { i, (level, text) ->
            if (i > 0) Spacer(Modifier.width(12.dp))
            Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(bodyLevelColor(c, level, style)))
            Spacer(Modifier.width(4.dp))
            Text(text, color = c.label2, fontSize = 12.sp)
        }
    }
}
