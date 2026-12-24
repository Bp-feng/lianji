package com.gymlog.app.data.core

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Exercise names as 练迹 knows them, from the CORE block (written to assets/lianji-names.json by
 * 网页版/core-tests/golden.mjs): the library's name for each id, every name (and other name) it knows,
 * the muscle group of each, and the keyword rules for names it doesn't know.
 */
@Serializable
data class LianjiNames(
    /** Library id -> its name (the CORE block's LIB_NAME, also FIT2LJ). */
    val libName: Map<String, String> = emptyMap(),
    /** A name or another name for it -> library id (LIB_ID). */
    val libId: Map<String, String> = emptyMap(),
    /** A name -> its muscle group (LIBMAP). */
    val libMap: Map<String, String> = emptyMap(),
    /** [keyword, group], first match wins (GROUP_KEYS). */
    val groupKeys: List<List<String>> = emptyList(),
    val groups: List<String> = emptyList(),
    /** The main lifts, in this order (MAIN). */
    val main: List<String> = emptyList(),
    /** Lifts on a barbell (BARBELL): their weight is shown as plates. */
    val barbell: List<String> = emptyList(),
    /** Held for time instead of counted in reps (TIMED), in the order the plan prompt lists them. */
    val timed: List<String> = emptyList(),
    /** Hinge movements, by part of the name (HINGE). */
    val hinge: List<String> = emptyList(),
    /** The library's names by muscle group, in the order the plan prompt lists them (LIB). */
    val lib: List<String> = emptyList(),
    /** Cardio names (CARDIO). */
    val cardio: List<String> = emptyList(),
) {
    private val barbellSet by lazy { barbell.toSet() }

    /** The library's name for anything it knows by another name (卧推 -> 杠铃卧推); others stay (canonName). */
    fun canon(n: String?): String {
        val s = (n ?: "").trim()
        return libId[s]?.let { libName.getValue(it) } ?: s
    }

    /** The muscle group of a name: the library's, else by a keyword in it, else null (guessGroup). */
    fun guessGroup(n: String?): String? {
        val s = (n ?: "").trim()
        if (s.isEmpty()) return null
        libMap[s]?.let { return it }
        return groupKeys.firstOrNull { s.contains(it[0]) }?.get(1)
    }

    /** An exercise's group: the one it was logged with if it's one of 练迹's, else guessed, else 其他 (exGroup). */
    fun group(e: CoreExercise): String = e.group?.takeIf { it in groups } ?: guessGroup(e.name) ?: "其他"

    fun isBarbell(name: String) = name in barbellSet

    /**
     * Overlay the native catalogue in memory: rows of id|group|flags|name|other names, where b is on a
     * barbell and t held for time. Never rewrite saved exercises, sync rows or the web fixture.
     */
    internal fun withCatalog(index: String): LianjiNames {
        val byId = libName.toMutableMap()
        val byName = libId.toMutableMap()
        val group = libMap.toMutableMap()
        val choices = lib.toMutableSet()
        val onBar = barbell.toMutableSet()
        val holds = timed.toMutableSet()
        index.lineSequence().filter { it.isNotBlank() }.forEach { line ->
            val fields = line.split('|')
            val (id, category, flags, name) = fields
            byId[id] = name
            fields.drop(3).forEach {
                byName[it] = id
                group[it] = category
            }
            choices.add(name)
            if ('b' in flags) onBar.add(name)
            if ('t' in flags) holds.add(name)
        }
        return copy(
            libName = byId, libId = byName, libMap = group, lib = choices.toList(),
            barbell = onBar.toList(), timed = holds.toList(),
        )
    }

    companion object {
        /** No names: nothing is renamed or grouped. Only for rules that don't look at exercises. */
        val NONE = LianjiNames()

        private val json = Json { ignoreUnknownKeys = true }
        @Volatile private var cached: LianjiNames? = null

        fun parse(text: String): LianjiNames = json.decodeFromString(serializer(), text)

        fun load(context: Context): LianjiNames = cached ?: synchronized(this) {
            fun read(file: String) = context.assets.open(file).bufferedReader(Charsets.UTF_8).use { it.readText() }
            cached ?: parse(read("lianji-names.json")).withCatalog(read("library/names.txt")).also { cached = it }
        }
    }
}
