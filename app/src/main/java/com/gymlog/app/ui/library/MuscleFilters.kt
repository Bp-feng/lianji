package com.gymlog.app.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gymlog.app.data.exerciseTerm
import com.gymlog.app.data.library.ExerciseLibrary
import com.gymlog.app.data.library.LibraryFilter
import com.gymlog.app.data.library.MuscleRole
import com.gymlog.app.data.muscles.MUSCLE_PARTS
import com.gymlog.app.data.muscles.regionName
import com.gymlog.app.data.term
import com.gymlog.app.data.tr
import com.gymlog.app.ui.common.Chip
import com.gymlog.app.ui.common.LianjiSheet
import com.gymlog.app.ui.common.MenuRow
import com.gymlog.app.ui.common.MuscleMap3D
import com.gymlog.app.ui.common.PageDialog
import com.gymlog.app.ui.common.Section
import com.gymlog.app.ui.common.Segmented
import com.gymlog.app.ui.theme.LocalLianjiColors

private val filterSaver = listSaver<LibraryFilter, String>(
    save = { listOf(it.part.orEmpty(), it.role?.name.orEmpty(), it.gear.orEmpty()) },
    restore = { (part, role, gear) ->
        LibraryFilter(part.ifEmpty { null }, MuscleRole.entries.find { it.name == role }, gear.ifEmpty { null })
    }
)

@Composable
internal fun rememberLibraryFilter(initialPart: String? = null) =
    rememberSaveable(initialPart, stateSaver = filterSaver) { mutableStateOf(LibraryFilter(part = initialPart)) }

private fun summary(library: ExerciseLibrary, slug: String): String {
    val main = library.entries.count { it.roles[slug] == MuscleRole.PRIMARY }
    val other = library.entries.count { it.roles[slug] == MuscleRole.SECONDARY }
    return tr("主要 $main · 辅助 $other", "$main primary · $other assisting", "$main principali · $other secondari")
}

@Composable
internal fun MuscleFilters(library: ExerciseLibrary, filter: LibraryFilter, change: (LibraryFilter) -> Unit, count: Int) {
    val c = LocalLianjiColors.current
    var muscles by rememberSaveable { mutableStateOf(false) }
    var gear by rememberSaveable { mutableStateOf(false) }
    val muscleTitle = tr("按肌肉", "Muscles", "Muscoli")
    val gearTitle = tr("器械", "Equipment", "Attrezzi")
    val all = tr("全部", "All", "Tutti")
    val part = filter.part
    Row(Modifier.fillMaxWidth().padding(top = 9.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        LazyRow(
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
        ) {
            item {
                val name = part?.let(::regionName) ?: muscleTitle
                Chip("$name ▾", selected = part != null, onClick = { muscles = true })
            }
            item {
                val name = filter.gear?.let(::term) ?: gearTitle
                Chip("$name ▾", selected = filter.gear != null, onClick = { gear = true })
            }
            if (part != null || filter.gear != null) {
                item { Chip(tr("清除", "Clear", "Azzera"), false, { change(LibraryFilter()) }) }
            }
        }
        Text(tr("$count 个", "$count results", "$count risultati"), color = c.label2, fontSize = 13.sp)
    }
    if (part != null) {
        val options = listOf(null, MuscleRole.PRIMARY, MuscleRole.SECONDARY)
        Segmented(
            listOf(all, tr("主要发力", "Primary", "Principali"), tr("辅助发力", "Assisting", "Secondari")),
            options.indexOf(filter.role), { change(filter.copy(role = options[it])) },
            Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
        )
    }
    if (gear) {
        LianjiSheet(onDismissRequest = { gear = false }, title = gearTitle) {
            Section {
                MenuRow(all, { change(filter.copy(gear = null)); gear = false }, selected = filter.gear == null)
                library.equipment.forEach { item ->
                    MenuRow(term(item), { change(filter.copy(gear = item)); gear = false },
                        divider = true, selected = filter.gear == item)
                }
            }
        }
    }
    if (muscles) {
        fun select(slug: String?) {
            change(filter.copy(part = slug, role = null))
            muscles = false
        }
        val summaries = remember(library) { MUSCLE_PARTS.associate { it.slug to summary(library, it.slug) } }
        LianjiSheet(onDismissRequest = { muscles = false }, title = tr("按肌肉找动作", "Find by muscle", "Cerca per muscolo")) {
            Section {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    MuscleMap3D(emptyMap(), muscleTitle, detail = { summaries.getValue(it) },
                        height = 276.dp, initialPart = part, selectedContent = { slug ->
                            SearchLink(tr("查看相关动作", "Show exercises", "Vedi esercizi"), regionName(slug)) { select(slug) }
                        })
                }
            }
            Section {
                MenuRow(all, { select(null) }, selected = part == null)
                MUSCLE_PARTS.forEach { muscle ->
                    MenuRow(muscle.name, { select(muscle.slug) }, subtitle = summaries[muscle.slug],
                        divider = true, selected = part == muscle.slug)
                }
            }
        }
    }
}

@Composable
private fun SearchLink(title: String, preview: String, open: () -> Unit) {
    val c = LocalLianjiColors.current
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(12.dp))
            .background(c.accentSoft).clickable(role = Role.Button, onClick = open).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, color = c.accentInk, fontWeight = FontWeight.SemiBold)
            Text(preview, fontSize = 13.sp, color = c.label2, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text("›", fontSize = 23.sp, color = c.accentInk, modifier = Modifier.padding(start = 8.dp))
    }
}

// When following a second muscle from an open result, reuse the existing window.
private val LocalExplore = compositionLocalOf<((String) -> Unit)?> { null }

@Composable
internal fun RelatedExercises(slug: String) {
    val context = LocalContext.current
    val lib by produceState<ExerciseLibrary?>(null) { value = ExerciseLibrary.load(context) }
    val library = lib ?: return
    val parent = LocalExplore.current
    var listPart by rememberSaveable(slug) { mutableStateOf<String?>(null) }
    var entry by rememberSaveable(slug) { mutableStateOf<String?>(null) }
    val preview = remember(library, slug) {
        library.search("", filter = LibraryFilter(part = slug)).take(3).joinToString(" · ") { exerciseTerm(it.name) }
    }
    val title = tr("查看动作", "Exercises", "Esercizi")
    SearchLink("$title   ${summary(library, slug)}", preview) {
        if (parent != null) parent(slug) else listPart = slug
    }
    listPart?.let { active ->
        val close = { listPart = null; entry = null }
        PageDialog(onDismissRequest = close) {
            key(active) { LibraryScreen(onEntryClick = { entry = it }, onNavigateBack = close, initialPart = active) }
        }
        entry?.let { id ->
            val back = { entry = null }
            PageDialog(onDismissRequest = back) {
                CompositionLocalProvider(LocalExplore provides { next -> entry = null; listPart = next }) {
                    LibraryDetailScreen(id, back)
                }
            }
        }
    }
}
