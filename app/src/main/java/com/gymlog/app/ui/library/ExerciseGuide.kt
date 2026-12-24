package com.gymlog.app.ui.library

import com.gymlog.app.ui.common.PageDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.sp
import com.gymlog.app.ui.common.CardShape
import com.gymlog.app.ui.common.Section
import com.gymlog.app.ui.common.hairlineTop
import com.gymlog.app.ui.theme.LocalLianjiColors
import com.gymlog.app.ui.common.LianjiTopBar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.runtime.remember
import com.gymlog.app.data.muscles.musclePart
import com.gymlog.app.data.library.MuscleRole
import com.gymlog.app.data.muscles.regionName
import com.gymlog.app.ui.common.MuscleMap3D
import androidx.compose.runtime.key
import com.gymlog.app.ui.common.BodyMapLegend
import com.gymlog.app.ui.common.BodyMapStyle
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gymlog.app.R
import com.gymlog.app.data.exerciseTerm
import com.gymlog.app.data.Lang
import com.gymlog.app.data.appLang
import com.gymlog.app.data.inChinese
import com.gymlog.app.data.library.ExerciseLibrary
import com.gymlog.app.data.library.LibraryEntry
import com.gymlog.app.data.library.LibraryKind
import com.gymlog.app.data.term
import com.gymlog.app.data.tr

/**
 * Frames, facts, steps and tips for one library entry, on cards. Scrolls on its own. [showName]:
 * false where the page's title already is the name.
 */
@Composable
fun ExerciseGuideContent(entry: LibraryEntry, library: ExerciseLibrary, modifier: Modifier = Modifier, showName: Boolean = true) {
    val c = LocalLianjiColors.current
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        LibraryFrames(
            entry,
            Modifier
                .fillMaxWidth()
                .clip(CardShape)
                .aspectRatio(4f / 3f)
        )
        library[entry.imageOf]?.let { base ->
            val name = exerciseTerm(base.name)
            Text(tr("图示沿用「$name」，变式做法见下方步骤。", "Illustration shows $name. Follow the steps below for this variation.",
                "L’immagine mostra $name. Segui i passaggi sotto per la variante."),
                color = c.label2, fontSize = 13.sp, lineHeight = 18.sp)
        }
        if (showName || inChinese) {
            Column(Modifier.padding(horizontal = 4.dp)) {
                if (showName) Text(exerciseTerm(entry.name), color = c.label, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                if (inChinese) Text(entry.nameEn, color = c.label2, fontSize = 14.sp)
            }
        }

        val kind = stringResource(
            when (entry.kind) {
                LibraryKind.STRENGTH -> R.string.guide_kind_strength
                LibraryKind.TIMED -> R.string.guide_kind_timed
                LibraryKind.CARDIO -> R.string.guide_kind_cardio
            }
        )
        fun list(words: List<String>) = words.joinToString(tr("、", ", ", ", ")) { term(it) }
        val levels = entry.roles.mapValues { if (it.value == MuscleRole.PRIMARY) 4 else 2 }
        fun targets(level: Int) = levels.filterValues { it == level }.keys.joinToString(tr("、", ", ", ", "), transform = ::regionName)
        Section {
            Fact(stringResource(R.string.guide_category), "${term(library.categoryName(entry.category))} · $kind", divider = false)
            Fact(stringResource(R.string.guide_equipment), list(entry.equipment))
            Fact(stringResource(R.string.guide_primary_muscles), targets(4).ifEmpty { list(entry.primaryMuscles) })
            if (2 in levels.values) {
                Fact(stringResource(R.string.guide_secondary_muscles), targets(2))
            }
        }

        if (levels.isNotEmpty()) {
            val major = tr("主要", "Prime mover", "Principale")
            val minor = tr("辅助", "Helper", "Secondario")
            val first = levels.entries.firstOrNull { it.value == 4 }?.key
            Section {
                Column(Modifier.fillMaxWidth().padding(14.dp)) {
                    key(entry.id) {
                        MuscleMap3D(
                            selectedContent = { RelatedExercises(it) },
                            levels = levels, initialBack = first?.let { musclePart(it)?.back } == true, height = 300.dp,
                            description = tr("主要发力 ${targets(4)}", "Prime movers ${targets(4)}", "Muscoli principali ${targets(4)}"),
                            detail = { slug ->
                                when (levels[slug]) {
                                    4 -> major
                                    2 -> minor
                                    else -> tr("未列为目标肌肉", "Not a target", "Non coinvolto direttamente")
                                }
                            },
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    BodyMapLegend(listOf(4 to major, 2 to minor), BodyMapStyle.VOLUME)
                }
            }
        }

        Section(title = stringResource(R.string.guide_steps)) {
            entry.steps.forEachIndexed { i, step ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .then(if (i > 0) Modifier.hairlineTop(c.sep, 52.dp) else Modifier)
                        .padding(horizontal = 16.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        Modifier.size(24.dp).clip(CircleShape).background(c.accentSoft),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("${i + 1}", color = c.accentInk, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Text(step, color = c.label, fontSize = 16.sp, lineHeight = 23.sp)
                }
            }
        }

        if (entry.tips.isNotEmpty()) {
            Section(title = stringResource(R.string.guide_tips)) {
                entry.tips.forEachIndexed { i, tip ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .then(if (i > 0) Modifier.hairlineTop(c.sep, 52.dp) else Modifier)
                            .padding(horizontal = 16.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Outlined.Lightbulb, contentDescription = null, tint = c.gold, modifier = Modifier.size(24.dp))
                        Text(tip, color = c.label, fontSize = 15.sp, lineHeight = 21.sp)
                    }
                }
            }
        }

        val credit = if (entry.diagram) tr("练迹动作示意图，动作说明仅供参考。", "Lianji illustration. Instructions are for reference only.",
            "Illustrazione di Lianji. Indicazioni a solo scopo informativo.") else stringResource(R.string.guide_credit)
        Text(credit, color = c.label2, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(horizontal = 4.dp))
    }
}

@Composable
private fun Fact(label: String, value: String, divider: Boolean = true) {
    val c = LocalLianjiColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (divider) Modifier.hairlineTop(c.sep, 16.dp) else Modifier)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // "Attrezzatura" needs more room than "Equipment".
        Text(label, color = c.label2, fontSize = 15.sp, modifier = Modifier.width(if (appLang == Lang.IT) 104.dp else 76.dp))
        Text(value, color = c.label, fontSize = 15.sp)
    }
}

/** Full-screen guide over the current screen, e.g. mid-workout without leaving the workout. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseGuideDialog(entry: LibraryEntry, library: ExerciseLibrary, onDismiss: () -> Unit) {
    PageDialog(onDismissRequest = onDismiss) {
        Scaffold(
            topBar = {
                LianjiTopBar(
                    title = { Text(stringResource(R.string.guide_title)) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                        }
                    }
                )
            }
        ) { padding ->
            ExerciseGuideContent(entry, library, Modifier.padding(padding).fillMaxSize())
        }
    }
}
