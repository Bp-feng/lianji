package com.gymlog.app.ui.common

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** A set's RPE, as 练迹 offers it: 10 = nothing left in the tank, 8 = two more reps were there. */
val SET_RPE_VALUES = listOf(6.0, 7.0, 7.5, 8.0, 8.5, 9.0, 9.5, 10.0)

/** How hard a whole session felt. */
val SESSION_RPE_VALUES = listOf(5.0, 6.0, 7.0, 8.0, 9.0, 10.0)

fun formatRpe(v: Double): String = if (v % 1.0 == 0.0) v.toInt().toString() else v.toString()

/** One chip per value; tapping the selected one clears it (RPE is optional). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RpeChips(values: List<Double>, selected: Double?, onSelect: (Double?) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        values.forEach { v ->
            FilterChip(
                selected = selected == v,
                onClick = { onSelect(if (selected == v) null else v) },
                label = { Text(formatRpe(v)) },
            )
        }
    }
}
