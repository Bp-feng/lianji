package com.gymlog.app.data.plates

import com.gymlog.app.data.tr
import com.gymlog.app.ui.common.formatKg

/*
 * Which plates go on the bar for a set's weight, after openGym's plate line on a set row
 * (frontend/src/lib/plates.ts and plate-text.js, AGPL-3.0; see NOTICE.md), for a gym that counts
 * in kilograms and has the usual plates.
 */

/** The plates of a gym in kilograms, heaviest first. */
val STANDARD_PLATES_KG = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25)

/** [perSide] on each end of a [barKg] bar, heaviest first; [leftOverKg] what those plates can't make. */
data class PlateLoad(val barKg: Double, val perSide: List<Double>, val leftOverKg: Double)

/** The fewest plates for [totalKg] on a [barKg] bar; null without a bar or for less than the bar. */
fun platesFor(totalKg: Double, barKg: Double, plates: List<Double> = STANDARD_PLATES_KG): PlateLoad? {
    if (!(barKg > 0) || !(totalKg >= barKg - EPS)) return null
    var side = (totalKg - barKg) / 2
    val list = mutableListOf<Double>()
    for (p in plates.sortedDescending()) {
        while (side >= p - EPS) {
            list += p
            side -= p
        }
    }
    return PlateLoad(barKg, list, if (side > EPS) side * 2 else 0.0)
}

/** 「每边 20 + 2.5」, 「空杆」; with 「还差 1 kg」 when the plates can't make it. */
fun plateText(load: PlateLoad): String {
    val main = if (load.perSide.isEmpty()) {
        tr("空杆 ${formatKg(load.barKg)} kg", "Empty bar, ${formatKg(load.barKg)} kg", "Bilanciere scarico, ${formatKg(load.barKg)} kg")
    } else {
        val each = load.perSide.joinToString(" + ") { formatKg(it) }
        tr("每边 $each", "$each a side", "$each per lato")
    }
    return if (load.leftOverKg > 0) main + tr("（还差 ${formatKg(load.leftOverKg)} kg）", " (${formatKg(load.leftOverKg)} kg short)", " (mancano ${formatKg(load.leftOverKg)} kg)") else main
}

private const val EPS = 1e-6
