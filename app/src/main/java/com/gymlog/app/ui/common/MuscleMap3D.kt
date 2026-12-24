package com.gymlog.app.ui.common

import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.gymlog.app.data.muscles.MUSCLE_PARTS
import com.gymlog.app.data.muscles.musclePart
import com.gymlog.app.data.muscles.regionName
import com.gymlog.app.data.tr
import com.gymlog.app.ui.theme.LocalLianjiColors
import kotlinx.coroutines.delay
import org.json.JSONObject

/** The same local viewer for training history and exercise instructions. */
@Composable
fun MuscleMap3D(
    levels: Map<String, Int>,
    description: String,
    detail: (String) -> String,
    style: BodyMapStyle = BodyMapStyle.VOLUME,
    female: Boolean = false,
    initialBack: Boolean = false,
    height: Dp = 352.dp,
    initialPart: String? = null,
    selectedContent: (@Composable (String) -> Unit)? = null,
) {
    val c = LocalLianjiColors.current
    var selected by rememberSaveable(initialPart) { mutableStateOf(initialPart) }
    var choose by rememberSaveable { mutableStateOf(false) }
    var flat by rememberSaveable { mutableStateOf(false) }
    var ready by remember(flat) { mutableStateOf<Boolean?>(null) }
    var viewer by remember { mutableStateOf<AnatomyView?>(null) }
    val three = !flat && ready != false
    val current = selected
    val base = if (c.dark) Color(0xFF5D5D61) else bodyBase(c, false)
    fun color(slug: String) = bodyLevelColor(c, levels[slug] ?: 0, style, base)
    if (three) {
        val scene = remember(levels, style, c, current) {
            val palette = JSONObject()
            MUSCLE_PARTS.forEach { palette.put(it.slug, color(it.slug).toArgb()) }
            palette.put("context", (if (c.dark) Color(0xFF686971) else Color(0xFFB8BEC9)).toArgb())
            palette.put("bone", (if (c.dark) Color(0xFF87847D) else Color(0xFFE5DFD5)).toArgb())
            JSONObject().put("colors", palette).put("selected", current.orEmpty())
                .put("bg", c.card.toArgb()).put("base", base.toArgb()).toString()
        }
        LaunchedEffect(ready) {
            if (ready == null) {
                delay(12_000)
                if (ready == null) ready = false
            }
        }
        Box(Modifier.fillMaxWidth().height(height)) {
            AndroidView<View>(
                modifier = Modifier.fillMaxSize().clearAndSetSemantics { contentDescription = description },
                factory = { context ->
                    try {
                        AnatomyView(context, current?.let { musclePart(it)?.back } ?: initialBack, { ready = it }, { selected = it })
                            .also { viewer = it }
                    } catch (_: RuntimeException) {
                        // Disabled or updating system WebView. Keep the 2D map and the list usable.
                        ready = false
                        View(context)
                    }
                },
                update = { (it as? AnatomyView)?.scene(scene) },
                onRelease = {
                    if (viewer === it) viewer = null
                    (it as? AnatomyView)?.release()
                },
            )
            if (ready != true) {
                Box(Modifier.fillMaxSize().background(c.card), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(26.dp), color = c.accent, strokeWidth = 2.dp)
                }
            } else {
                Column(Modifier.align(Alignment.TopStart), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    CameraButton(tr("正面", "Front", "Fronte")) { viewer?.camera(false) }
                    CameraButton(tr("背面", "Back", "Retro")) { viewer?.camera(true) }
                }
                Column(Modifier.align(Alignment.BottomEnd)) {
                    IconButton(onClick = { viewer?.zoom(1.35) }) {
                        Icon(Icons.Default.Add, tr("放大", "Zoom in", "Ingrandisci"), tint = c.label)
                    }
                    IconButton(onClick = { viewer?.zoom(1 / 1.35) }) {
                        Icon(Icons.Default.Remove, tr("缩小", "Zoom out", "Riduci"), tint = c.label)
                    }
                }
            }
        }
    } else {
        // Original male/female silhouettes use the strongest visible level in each parent.
        val broad = MUSCLE_PARTS.groupBy { it.parent }.mapValues { (_, parts) -> parts.maxOf { levels[it.slug] ?: 0 } }
        BodyMap(broad, Modifier.fillMaxWidth(), style, female, description = description)
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            when {
                three && current != null -> tr("青色为选中肌肉 · 可透视查看", "Cyan shows the selected muscle through other layers", "Il muscolo selezionato è visibile in ciano")
                three -> tr("拖动旋转 · 双指缩放 · 点选肌肉", "Drag to turn · Pinch to zoom · Tap a muscle", "Ruota, pizzica per lo zoom o tocca un muscolo")
                flat -> tr("平面图按肌群显示最高等级", "2D shows each group’s highest level", "In 2D vedi il livello massimo del gruppo")
                else -> tr("3D 不可用，已显示平面图", "3D unavailable · Showing 2D", "3D non disponibile · Vista 2D")
            },
            color = c.label2, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.weight(1f),
        )
        CameraButton(if (three) "2D" else if (flat) "3D" else tr("重试", "Retry", "Riprova")) {
            if (ready == false && !flat) ready = null else flat = !flat
        }
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.fill)
            .clickable(role = Role.Button) { choose = true }.heightIn(min = 52.dp).padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (current != null) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(color(current)))
            Spacer(Modifier.width(9.dp))
        }
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(current?.let(::regionName) ?: tr("查看全部肌肉", "Browse muscles", "Tutti i muscoli"),
                color = c.label, fontWeight = FontWeight.Medium, fontSize = 14.sp)
            if (current != null) {
                Text(detail(current), color = c.label2, fontSize = 13.sp, lineHeight = 17.sp)
            }
        }
        Icon(Icons.Default.KeyboardArrowDown, null, tint = c.label2, modifier = Modifier.padding(horizontal = 10.dp))
        if (current != null) {
            IconButton(onClick = { selected = null }) {
                Icon(Icons.Default.Close, tr("取消选择", "Clear selection", "Deseleziona"), tint = c.label2)
            }
        }
    }
    if (three) {
        Text("Free Muscle · Z-Anatomy · BodyParts3D · CC BY-SA 4.0", color = c.label2,
            fontSize = 10.sp, lineHeight = 14.sp, modifier = Modifier.padding(top = 5.dp))
    }
    if (current != null) selectedContent?.invoke(current)
    if (choose) {
        LianjiSheet(onDismissRequest = { choose = false }, title = tr("选择肌肉", "Choose a muscle", "Scegli un muscolo")) {
            Section {
                MUSCLE_PARTS.forEachIndexed { index, part ->
                    MenuRow(
                        title = part.name, subtitle = detail(part.slug),
                        selected = part.slug == current, divider = index > 0,
                        onClick = {
                            selected = part.slug
                            viewer?.camera(part.back, part.slug)
                            choose = false
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun CameraButton(text: String, onClick: () -> Unit) {
    val c = LocalLianjiColors.current
    Box(
        Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 44.dp).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = c.accentInk, fontWeight = FontWeight.Medium, fontSize = 13.sp)
    }
}
