package com.gymlog.app.data.core

/** One food read from what was typed. [guessed]: no amount the app could weigh, so it is a guess to check. */
data class ParsedFood(val pick: FoodPick, val guessed: Boolean, val text: String)

/**
 * What a line such as "午饭：牛肉 150g，西兰花 200g，法棍半根" comes to, read on the phone with the library.
 * [unknown]: the bits no food matched, as typed, for the AI. [meal]: the meal the line names, if any.
 * [askAi]: leave the whole line to the AI: it names another day, or more than one meal.
 */
data class ParsedMeal(val foods: List<ParsedFood>, val unknown: List<String>, val meal: String?, val askAi: Boolean)

/**
 * Reads "what I ate" without the AI. The line is split at punctuation, spaces and words like 和、加、吃了;
 * each piece must be made only of library words and amounts ("150g", "两个", "半根"), or it is left
 * for the AI whole (so 红烧牛肉 isn't taken for 牛肉). An amount goes with the food it touches, or across
 * a space with the food before it ("牛肉 150g"), or the one after when that one has none yet ("150g 牛肉").
 */
object FoodParse {
    fun parse(text: String, db: FoodDb): ParsedMeal {
        val s = FoodDb.norm(text)
        val scan = Scanner(s, keysFor(db))
        scan.run()

        val entries = mutableListOf<Entry>()
        var pending: AmountTok? = null // an amount on its own, waiting for the next food
        var pendingCooked: Boolean? = null
        for ((k, phrase) in scan.phrases.withIndex()) {
            // After a comma or "and", an amount on its own goes with the next food ("milk, 2 bananas").
            val hard = scan.hard[k]
            if (phrase.any { it is OtherTok }) {
                val last = entries.lastOrNull()
                if (last is Unknown && pending == null && !hard) {
                    // Words the library doesn't know, side by side ("zuppa di pesce"): one dish for the AI.
                    last.end = phrase.last().end
                } else {
                    entries += Unknown(pending?.start ?: phrase.first().start, phrase.last().end)
                }
                pending = null
                pendingCooked = null
                continue
            }
            val foods = phrase.filterIsInstance<FoodTok>()
            if (foods.isEmpty()) {
                // Amounts and 熟/生 on their own: the food before, if it is still without; else the next.
                for (t in phrase) {
                    val last = entries.lastOrNull()
                    when (t) {
                        is AmountTok -> when {
                            last is Item && last.amount == null && !hard -> last.amount = t
                            last is Unknown && pending == null && !hard -> last.end = t.end
                            pending == null -> pending = t
                        }
                        is ModTok -> if (last is Item && last.cooked == null) last.cooked = t.cooked else pendingCooked = t.cooked
                        else -> Unit
                    }
                }
                continue
            }
            val items = mutableListOf<Item>()
            val prefix = phrase.first { it !is ModTok } is AmountTok
            var before: AmountTok? = pending
            var cooked: Boolean? = pendingCooked
            pending = null
            pendingCooked = null
            for (t in phrase) {
                when (t) {
                    is FoodTok -> items += Item(t).also { item ->
                        if (before != null) { item.amount = before; before = null }
                        if (cooked != null) { item.cooked = cooked; cooked = null }
                    }
                    is AmountTok -> {
                        val last = items.lastOrNull()
                        if (!prefix && last != null && last.amount == null) last.amount = t else if (before == null) before = t
                    }
                    is ModTok -> {
                        val last = items.lastOrNull()
                        if (last != null && last.cooked == null) last.cooked = t.cooked else cooked = t.cooked
                    }
                    else -> Unit
                }
            }
            entries += items
        }
        // An amount left over ("牛肉，150g"): the last food, if it has none.
        pending?.let { a -> (entries.lastOrNull() as? Item)?.takeIf { it.amount == null }?.amount = a }

        val foods = entries.filterIsInstance<Item>().map { resolve(it, s, db) }
        val unknown = entries.filterIsInstance<Unknown>().map { s.substring(it.start, it.end).trim() }.filter { it.isNotEmpty() }
        return ParsedMeal(foods, unknown, scan.meals.firstOrNull(), scan.otherDay || scan.meals.distinct().size > 1)
    }

    /** The grams for an item: its amount, a serving of the food, or a guess of 100 g. */
    private fun resolve(item: Item, s: String, db: FoodDb): ParsedFood {
        val food = item.cooked?.let { swap(item.tok, it, db) } ?: item.tok.food
        val a = item.amount
        val text = s.substring(minOf(item.tok.start, a?.start ?: Int.MAX_VALUE), maxOf(item.tok.end, a?.end ?: 0))
        val first = food.portions.firstOrNull()
        fun portionPick(p: Portion, count: Double, guessed: Boolean): ParsedFood {
            val (n, measure) = splitServing(p.label) ?: (1.0 to p.label)
            // count × the serving: 2 × "1 个" is "2 个", 1 × "半根" is "半根".
            return ParsedFood(FoodPick(food, p.g * count, servingText(n * count, measure)), guessed, text)
        }
        val guess = ParsedFood(FoodPick(food, 100.0), true, text)
        if (a == null) return if (first != null) portionPick(first, 1.0, false) else guess
        val unit = a.unit
        MASS[unit]?.let { return ParsedFood(FoodPick(food, a.n * it), false, text) }
        if (unit == null) {
            // A bare number: grams, unless it is a few of something that has a sizeable serving (鸡蛋 2).
            return when {
                a.n <= 5 && first != null && first.g >= 20 -> portionPick(first, a.n, false)
                a.n < 10 -> if (first != null) portionPick(first, a.n, true) else guess
                else -> ParsedFood(FoodPick(food, a.n), false, text)
            }
        }
        val p = servingFor(food, unit)
        return when {
            p != null -> {
                val (n, _) = splitServing(p.label) ?: (1.0 to p.label)
                ParsedFood(FoodPick(food, p.g / n * a.n, servingText(a.n, unit)), false, text)
            }
            unit == "份" && first != null -> portionPick(first, a.n, false)
            first != null -> portionPick(first, a.n, true)
            else -> guess
        }
    }

    /** The food's serving that [unit] means: the same measure word, or one that counts the same way. */
    private fun servingFor(food: DbFood, unit: String): Portion? {
        val measures = food.portions.mapNotNull { p -> splitServing(p.label)?.let { p to it.second } }
        fun match(u: String) = measures.firstOrNull { (_, m) -> m == u || m.endsWith(u) || u.endsWith(m) }?.first
        return match(unit) ?: SAME[unit]?.firstNotNullOfOrNull { match(it) }
    }

    /** 熟牛肉 for 牛肉 marked 熟 (or 生): the library's word for it, when there is one. */
    private fun swap(tok: FoodTok, cooked: Boolean, db: FoodDb): DbFood? {
        val w = if (cooked) "熟" else "生"
        return listOf("$w${tok.key}", "${tok.key}($w)", FoodDb.norm(tok.food.name).replace(if (cooked) "生" else "熟", w))
            .firstNotNullOfOrNull { db.keys[it] }
            ?.takeIf { it != tok.food }
    }

    // ---- reading the line ----

    private sealed class Tok(val start: Int, val end: Int)
    private class FoodTok(start: Int, end: Int, val key: String, val food: DbFood) : Tok(start, end)
    private class AmountTok(start: Int, end: Int, val n: Double, val unit: String?) : Tok(start, end)
    private class ModTok(start: Int, end: Int, val cooked: Boolean) : Tok(start, end)
    private class OtherTok(start: Int, end: Int) : Tok(start, end)

    private sealed interface Entry
    private class Item(val tok: FoodTok) : Entry {
        var amount: AmountTok? = null
        var cooked: Boolean? = null
    }
    /** Text from [start] to [end] of the line that no food matched. */
    private class Unknown(val start: Int, var end: Int) : Entry

    /** The library's words by their first character, longest first. */
    private class Keys(val byFirst: Map<Char, List<Pair<String, DbFood>>>)

    @Volatile private var keysCache: Pair<FoodDb, Keys>? = null

    private fun keysFor(db: FoodDb): Keys = keysCache?.takeIf { it.first === db }?.second
        ?: Keys(db.keys.entries.groupBy({ it.key[0] }, { it.key to it.value }).mapValues { (_, v) -> v.sortedByDescending { it.first.length } })
            .also { keysCache = db to it }

    private class Scanner(val s: String, val keys: Keys) {
        val phrases = mutableListOf<List<Tok>>()
        /** For each phrase: whether punctuation, "and" or a meal word came before it, rather than a space. */
        val hard = mutableListOf<Boolean>()
        val meals = mutableListOf<String>()
        var otherDay = false
        private var current = mutableListOf<Tok>()
        private var currentHard = true
        private var broke = true
        private var i = 0

        fun run() {
            while (i < s.length) {
                food() ?: word() ?: amount() ?: mod() ?: filler() ?: separator() ?: other()
            }
            end()
        }

        private fun end(hardBreak: Boolean = false) {
            if (current.isNotEmpty()) {
                phrases += current
                hard += currentHard
            }
            current = mutableListOf()
            if (hardBreak) broke = true
        }

        private fun add(t: Tok) {
            if (current.isEmpty()) {
                currentHard = broke
                broke = false
            }
            current += t
        }

        private fun latin(c: Char) = c in 'a'..'z' || c in 'à'..'ÿ'

        /** [w] at i, standing alone if it is written in letters. */
        private fun at(w: String): Boolean {
            if (!s.startsWith(w, i)) return false
            if (latin(w.first()) && i > 0 && latin(s[i - 1])) return false
            if (latin(w.last()) && i + w.length < s.length && latin(s[i + w.length])) return false
            return true
        }

        private fun food(): Unit? {
            var len = 0
            val hit = keys.byFirst[s[i]]?.firstOrNull { (w, _) -> plural(w).also { len = it } > 0 || at(w).also { len = w.length } }
                ?: return null
            add(FoodTok(i, i + len, hit.first, hit.second))
            i += len
            return Unit
        }

        /** A word in letters with -s or -es after it ("eggs", "potatoes"): the length matched, or 0. */
        private fun plural(w: String): Int {
            if (!latin(w.last()) || !s.startsWith(w, i) || (i > 0 && latin(s[i - 1]))) return 0
            for (end in listOf("s", "es")) {
                val e = i + w.length + end.length
                if (s.startsWith(end, i + w.length) && (e >= s.length || !latin(s[e]))) return w.length + end.length
            }
            return 0
        }

        /** Meal and day words: noted, and they end a phrase. */
        private fun word(): Unit? {
            MEAL_WORDS.firstOrNull { at(it.first) }?.let { (w, meal) ->
                meals += meal
                end(true); i += w.length; return Unit
            }
            OTHER_DAY.firstOrNull { at(it) }?.let { w ->
                otherDay = true
                end(true); i += w.length; return Unit
            }
            return null
        }

        private fun amount(): Unit? {
            val m = AMOUNT.matchAt(s, i) ?: return null
            if (i > 0 && s[i - 1].isDigit()) return null
            val n = number(m.groupValues[1].ifEmpty { m.groupValues[3] }) ?: return null
            val unit = (m.groupValues[2].ifEmpty { m.groupValues[4] }).ifEmpty { null }
            add(AmountTok(i, i + m.value.length, n, unit))
            i += m.value.length
            return Unit
        }

        private fun mod(): Unit? {
            val w = MODS.firstOrNull { at(it.first) } ?: return null
            add(ModTok(i, i + w.first.length, w.second))
            i += w.first.length
            return Unit
        }

        private fun filler(): Unit? {
            val w = FILLERS.firstOrNull { at(it) } ?: return null
            end(w in CONNECTIVES); i += w.length
            return Unit
        }

        private fun separator(): Unit? {
            if (!s[i].isWhitespace() && s[i] !in SEPARATORS) return null
            end(!s[i].isWhitespace()); i++
            return Unit
        }

        private fun other(): Unit {
            val last = current.lastOrNull()
            if (last is OtherTok && last.end == i) current[current.size - 1] = OtherTok(last.start, i + 1) else add(OtherTok(i, i + 1))
            i++
        }
    }

    /** 150, 1.5, 1,5, 1/2, 两, 十二, 一百五, 三分之一, 半. */
    private fun number(t: String): Double? {
        val x = t.replace(" ", "")
        Regex("""^(\d+)[/⁄](\d+)$""").find(x)?.let { m ->
            val d = m.groupValues[2].toDouble()
            return if (d > 0) m.groupValues[1].toDouble() / d else null
        }
        x.replace(',', '.').toDoubleOrNull()?.let { return it }
        if (x == "半") return 0.5
        Regex("^(.+)分之(.+)$").find(x)?.let { m -> return chinese(m.groupValues[2])?.let { a -> chinese(m.groupValues[1])?.takeIf { it > 0 }?.let { a / it } } }
        return chinese(x)
    }

    private fun chinese(t: String): Double? {
        val d = mapOf('零' to 0, '一' to 1, '二' to 2, '两' to 2, '三' to 3, '四' to 4, '五' to 5, '六' to 6, '七' to 7, '八' to 8, '九' to 9)
        var total = 0
        var digit = -1
        var lastPlace = 1
        for (c in t) {
            when (c) {
                in d -> digit = d.getValue(c)
                '十' -> { total += (if (digit < 0) 1 else digit) * 10; digit = -1; lastPlace = 10 }
                '百' -> { total += (if (digit < 0) 1 else digit) * 100; digit = -1; lastPlace = 100 }
                else -> return null
            }
        }
        // 一百五: the last digit counts at the next place down.
        if (digit >= 0) total += if (lastPlace == 100 && t.length >= 3 && t[t.length - 2] == '百') digit * 10 else digit
        return total.toDouble().takeIf { it > 0 }
    }

    private val MASS = mapOf(
        "kg" to 1000.0, "千克" to 1000.0, "公斤" to 1000.0, "斤" to 500.0,
        "g" to 1.0, "gr" to 1.0, "grammi" to 1.0, "grams" to 1.0, "gram" to 1.0, "克" to 1.0, "公克" to 1.0,
        "ml" to 1.0, "毫升" to 1.0, "l" to 1000.0, "升" to 1000.0,
    )

    private val MEASURES = listOf(
        "个", "只", "颗", "粒", "枚", "块", "条", "根", "片", "张", "瓣", "把", "碗", "大碗", "小碗", "杯", "大杯", "小杯",
        "勺", "汤勺", "大勺", "小勺", "汤匙", "茶匙", "匙", "盒", "罐", "听", "瓶", "包", "袋", "份", "盘", "球", "串", "段", "节",
    )

    /** Measure words that count the same way as another a food's servings may use. */
    private val SAME = mapOf(
        "个" to listOf("只", "颗"), "只" to listOf("个"), "颗" to listOf("个"), "枚" to listOf("个"), "粒" to listOf("颗", "个"),
        "勺" to listOf("汤匙"), "汤勺" to listOf("汤匙"), "大勺" to listOf("汤匙"), "匙" to listOf("汤匙"), "小勺" to listOf("茶匙"),
        "听" to listOf("罐"), "袋" to listOf("包"), "小碗" to listOf("碗"), "大杯" to listOf("杯"), "小杯" to listOf("杯"),
    )

    private val AMOUNT: Regex = run {
        val latinUnits = MASS.keys.filter { it[0] in 'a'..'z' }.sortedByDescending { it.length }.joinToString("|") { "$it(?![a-zà-ÿ])" }
        val cjkUnits = (MASS.keys.filter { it[0] !in 'a'..'z' } + MEASURES).sortedByDescending { it.length }.joinToString("|")
        val units = "$latinUnits|$cjkUnits"
        val digits = """\d+(?:[.,]\d+)?(?:\s*[/⁄]\s*\d+)?"""
        val cjk = "[一二两三四五六七八九十]+分之[一二三四五六七八九十]+|[零一二两三四五六七八九十百]+|半"
        Regex("""($digits)(?:\s*($units))?|($cjk)\s*($cjkUnits)""")
    }

    private val MEAL_WORDS = listOf(
        "早餐" to "早餐", "早饭" to "早餐", "早上" to "早餐", "早晨" to "早餐", "breakfast" to "早餐", "colazione" to "早餐",
        "午餐" to "午餐", "午饭" to "午餐", "中饭" to "午餐", "中午" to "午餐", "lunch" to "午餐", "pranzo" to "午餐",
        "晚餐" to "晚餐", "晚饭" to "晚餐", "晚上" to "晚餐", "dinner" to "晚餐", "supper" to "晚餐", "cena" to "晚餐",
        "加餐" to "加餐", "零食" to "加餐", "宵夜" to "加餐", "夜宵" to "加餐", "下午茶" to "加餐", "snack" to "加餐", "merenda" to "加餐", "spuntino" to "加餐",
    )

    private val OTHER_DAY = listOf("大前天", "前天", "昨天", "昨晚", "昨日", "yesterday", "ieri")

    private val MODS = listOf("熟重" to true, "生重" to false, "熟的" to true, "生的" to false, "煮熟" to true, "做熟" to true, "熟" to true, "生" to false)

    private val FILLERS = listOf(
        "吃了", "喝了", "还有", "加上", "以及", "外加", "然后", "另外", "一共", "大概", "大约", "左右", "差不多", "今天", "今日", "刚才", "一些", "一点",
        "吃", "喝", "了", "的", "和", "跟", "与", "及", "加", "配", "再", "又", "共", "约", "我", "有",
        "and", "with", "plus", "about", "e", "con", "di", "ed", "circa",
    ).sortedByDescending { it.length }

    /** Fillers that join two foods, so an amount after them belongs to the next. */
    private val CONNECTIVES = setOf(
        "还有", "加上", "以及", "外加", "然后", "另外", "和", "跟", "与", "及", "加", "配", "再", "又",
        "and", "with", "plus", "e", "con", "ed",
    )

    private const val SEPARATORS = "，,、；;。.！!？?：:()[]【】“”\"'‘’/\\|~～—–-_+*&·•×"
}
