package com.gymlog.app.data.library

/*
 * Swap suggestions: the exercises that work the same main muscle as the one being swapped out,
 * those on the same equipment first, after openGym's similar-exercises.js (AGPL-3.0; see NOTICE.md).
 * The main muscle is the first of an entry's primary muscles, as the library lists the prime mover
 * first; the equipment is its first, the thing it is done with.
 */

/** The library entry for one of the user's exercises: by its link, else by its name or an alias. */
fun ExerciseLibrary.entryFor(name: String, libraryId: String?): LibraryEntry? =
    get(libraryId) ?: name.trim().let { n -> entries.firstOrNull { it.name == n || n in it.aliases } }

/** Entries for [from]'s main muscle, same equipment first, then as the library orders them; never [from]. */
fun ExerciseLibrary.sameMuscle(from: LibraryEntry): List<LibraryEntry> {
    val muscle = from.primaryMuscles.firstOrNull() ?: return emptyList()
    val gear = from.equipment.firstOrNull()
    return entries
        .filter { it.id != from.id && it.kind == from.kind && it.primaryMuscles.firstOrNull() == muscle }
        .sortedBy { if (gear != null && it.equipment.firstOrNull() == gear) 0 else 1 }
}
