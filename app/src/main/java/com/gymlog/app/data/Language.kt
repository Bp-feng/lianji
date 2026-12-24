package com.gymlog.app.data

import com.gymlog.app.data.library.ENGLISH_EXERCISES
import com.gymlog.app.data.library.ITALIAN_EXERCISES
import java.util.Locale

// The app in Chinese, English or Italian. Android keeps the choice made in Settings (LanguageSetting) and
// gives the whole app that language: strings.xml, Locale.getDefault(), and through it the text written in
// the code with tr(). The phone's own language counts until one is picked; a phone in any other language
// gets English.

enum class Lang { ZH, EN, IT }

private val forcedLang = ThreadLocal<Lang?>()

/** The app's language, as strings.xml has it (or the one [inLanguage] sets for a moment). */
val appLang: Lang
    get() = forcedLang.get() ?: when (Locale.getDefault().language) {
        "zh" -> Lang.ZH
        "it" -> Lang.IT
        else -> Lang.EN
    }

/**
 * Runs [block] as if the app were in [lang], on this thread only. The AI's prompts are built in Chinese,
 * the language of the web page's prompts, whatever the screen shows (CorePrompts).
 */
fun <T> inLanguage(lang: Lang, block: () -> T): T {
    val before = forcedLang.get()
    forcedLang.set(lang)
    try {
        return block()
    } finally {
        forcedLang.set(before)
    }
}

/** Chinese: stored words are shown as they are, and labels can be narrower than for English or Italian. */
val inChinese: Boolean get() = appLang == Lang.ZH

/** Text written in the code. The Chinese is the web page's wording (CoreGoldenTest). */
fun tr(zh: String, en: String, it: String): String = when (appLang) {
    Lang.ZH -> zh
    Lang.EN -> en
    Lang.IT -> it
}

/** "1 set", "3 sets", for the English. */
fun plural(n: Int, one: String): String = if (n == 1) "1 $one" else "$n ${one}s"

/** The same for the Italian, whose plurals take no -s: "1 giorno", "3 giorni". */
fun pluralIt(n: Int, one: String, many: String): String = if (n == 1) "1 $one" else "$n $many"

/**
 * [stored] in the app's language. Meals, goals, muscle groups, kinds of cardio and the foods the app
 * offers are kept in Chinese whatever the language: the rules, the sync and the web page know them by
 * those words. Anything the user made up stays as it is.
 */
fun term(stored: String): String = when (appLang) {
    Lang.ZH -> stored
    Lang.EN -> ENGLISH_TERMS[stored] ?: foodTerms[stored] ?: servingTerm(stored, MEASURES_EN) ?: stored
    Lang.IT -> ITALIAN_TERMS[stored] ?: foodTermsIt[stored] ?: servingTerm(stored, MEASURES_IT) ?: stored
}

/** The food library's English and Italian names (FoodDb.load), by its Chinese ones. */
@Volatile private var foodTerms: Map<String, String> = emptyMap()
@Volatile private var foodTermsIt: Map<String, String> = emptyMap()

fun registerFoodTerms(english: Map<String, String>, italian: Map<String, String> = emptyMap()) {
    foodTerms = english
    foodTermsIt = italian
}

/** A serving the app wrote: "2 个（100 g）" → "2 pieces (100 g)" / "2 pezzi (100 g)", "半根" → "½ piece". */
private fun servingTerm(stored: String, measures: Map<String, Pair<String, String>>): String? {
    val m = SERVING.find(stored) ?: return null
    val (n, measure, grams) = m.destructured
    val (one, many) = measures[measure] ?: return null
    // Stored with a decimal point; Italian shows a comma.
    fun shown(x: String) = if (appLang == Lang.IT) x.replace('.', ',') else x
    val count = if (n == "半") "½" else shown(n)
    val word = if (n == "半" || n == "1") one else many
    return "$count $word" + if (grams.isNotEmpty()) " (${shown(grams)} g)" else ""
}

private val SERVING = Regex("""^(\d+(?:\.\d+)?|半)\s*([一-鿿]+)(?:（(\d+(?:\.\d+)?) g）)?$""")

private val MEASURES_EN = mapOf(
    "个" to ("piece" to "pieces"), "只" to ("piece" to "pieces"), "颗" to ("piece" to "pieces"), "粒" to ("piece" to "pieces"),
    "枚" to ("piece" to "pieces"), "块" to ("piece" to "pieces"), "条" to ("piece" to "pieces"), "根" to ("piece" to "pieces"),
    "段" to ("piece" to "pieces"), "节" to ("piece" to "pieces"), "片" to ("slice" to "slices"), "张" to ("sheet" to "sheets"),
    "瓣" to ("clove" to "cloves"), "把" to ("handful" to "handfuls"), "碗" to ("bowl" to "bowls"), "大碗" to ("large bowl" to "large bowls"),
    "小碗" to ("small bowl" to "small bowls"), "杯" to ("cup" to "cups"), "大杯" to ("large cup" to "large cups"), "小杯" to ("small cup" to "small cups"),
    "勺" to ("scoop" to "scoops"), "球" to ("scoop" to "scoops"), "汤勺" to ("tbsp" to "tbsp"), "大勺" to ("tbsp" to "tbsp"), "汤匙" to ("tbsp" to "tbsp"),
    "匙" to ("tbsp" to "tbsp"), "小勺" to ("tsp" to "tsp"), "茶匙" to ("tsp" to "tsp"), "盒" to ("box" to "boxes"), "罐" to ("can" to "cans"),
    "听" to ("can" to "cans"), "瓶" to ("bottle" to "bottles"), "包" to ("pack" to "packs"), "袋" to ("bag" to "bags"),
    "份" to ("serving" to "servings"), "盘" to ("plate" to "plates"), "串" to ("skewer" to "skewers"),
)

private val MEASURES_IT = mapOf(
    "个" to ("pezzo" to "pezzi"), "只" to ("pezzo" to "pezzi"), "颗" to ("pezzo" to "pezzi"), "粒" to ("pezzo" to "pezzi"),
    "枚" to ("pezzo" to "pezzi"), "块" to ("pezzo" to "pezzi"), "条" to ("pezzo" to "pezzi"), "根" to ("pezzo" to "pezzi"),
    "段" to ("pezzo" to "pezzi"), "节" to ("pezzo" to "pezzi"), "片" to ("fetta" to "fette"), "张" to ("foglio" to "fogli"),
    "瓣" to ("spicchio" to "spicchi"), "把" to ("manciata" to "manciate"), "碗" to ("ciotola" to "ciotole"), "大碗" to ("ciotola grande" to "ciotole grandi"),
    "小碗" to ("ciotola piccola" to "ciotole piccole"), "杯" to ("tazza" to "tazze"), "大杯" to ("tazza grande" to "tazze grandi"), "小杯" to ("tazza piccola" to "tazze piccole"),
    "勺" to ("misurino" to "misurini"), "球" to ("pallina" to "palline"), "汤勺" to ("cucchiaio" to "cucchiai"), "大勺" to ("cucchiaio" to "cucchiai"), "汤匙" to ("cucchiaio" to "cucchiai"),
    "匙" to ("cucchiaio" to "cucchiai"), "小勺" to ("cucchiaino" to "cucchiaini"), "茶匙" to ("cucchiaino" to "cucchiaini"), "盒" to ("confezione" to "confezioni"), "罐" to ("lattina" to "lattine"),
    "听" to ("lattina" to "lattine"), "瓶" to ("bottiglia" to "bottiglie"), "包" to ("pacchetto" to "pacchetti"), "袋" to ("busta" to "buste"),
    "份" to ("porzione" to "porzioni"), "盘" to ("piatto" to "piatti"), "串" to ("spiedino" to "spiedini"),
)

/** The same for an exercise's name. (Apart, because 跳箱 is both a box and the jump onto it.) */
fun exerciseTerm(stored: String): String = when (appLang) {
    Lang.ZH -> stored
    Lang.EN -> ENGLISH_NAMES[stored] ?: term(stored)
    Lang.IT -> ITALIAN_NAMES[stored] ?: term(stored)
}

private val ENGLISH_NAMES by lazy { parseTerms(ENGLISH_EXERCISES) }
private val ITALIAN_NAMES by lazy { parseTerms(ITALIAN_EXERCISES) }
private val ENGLISH_TERMS by lazy { parseTerms(TERMS) }
private val ITALIAN_TERMS by lazy { parseTerms(TERMS_IT) }

/** "中文、别名 = English" lines. */
private fun parseTerms(table: String): Map<String, String> = buildMap {
    table.trim().lines().forEach { line ->
        val (zh, en) = line.split(" = ")
        zh.split("、").forEach { put(it, en) }
    }
}

private const val TERMS = """
早餐 = Breakfast
午餐 = Lunch
晚餐 = Dinner
加餐 = Snack
男 = Male
女 = Female
增肌 = Muscle gain
减脂 = Fat loss
提升力量 = Strength
体能与健康 = General fitness
塑形 = Recomposition
新手（不到 6 个月） = Beginner (under 6 months)
入门（6 个月到 2 年） = Novice (6 months to 2 years)
进阶（2 年以上） = Advanced (over 2 years)
高水平（多年系统训练） = Expert (years of structured training)
久坐 = Sedentary
轻度活动 = Lightly active
中度活动 = Moderately active
重体力 = Very active
体重 = weight
年龄 = age
身高 = height
胸部 = Chest
背部 = Back
肩部 = Shoulders
手臂 = Arms
腿部 = Legs
臀部 = Glutes
核心 = Core
全身 = Full body
其他 = Other
有氧 = Cardio
拉伸热身 = Stretching
力量训练 = Strength training
跑步 = Running
跑步机 = Treadmill
越野跑 = Trail running
快走 = Brisk walking
徒步 = Hiking
登山 = Hill walking
爬坡 = Incline walking
骑行 = Cycling
动感单车 = Indoor cycling
游泳 = Swimming
自由泳 = Front crawl
蛙泳 = Breaststroke
仰泳 = Backstroke
蝶泳 = Butterfly
水中有氧 = Water aerobics
划船机 = Rowing machine
滑雪机 = Ski machine
椭圆机 = Elliptical
登山机 = Stair climber
爬楼梯 = Climbing stairs
跳绳 = Jump rope
战绳 = Battle ropes
有氧操 = Aerobics
搏击操 = Cardio kickboxing
拳击 = Boxing
跳舞 = Dancing
篮球 = Basketball
足球 = Football
羽毛球 = Badminton
乒乓球 = Table tennis
网球 = Tennis
匹克球 = Pickleball
排球 = Volleyball
飞盘 = Frisbee
攀岩 = Climbing
滑雪 = Skiing
滑冰 = Ice skating
轮滑 = Roller skating
瑜伽 = Yoga
普拉提 = Pilates
拉伸放松 = Stretching
负重引体向上 = Weighted Pull-Up
单臂高位下拉 = Single-Arm Lat Pulldown
古巴推举 = Cuban Press
直杆下压 = Straight-Bar Pushdown
倒蹬 = Lying Leg Press
行走箭步蹲 = Walking Lunge
直腿硬拉 = Stiff-Leg Deadlift
挺举 = Clean and Jerk
壶铃挺举 = Kettlebell Clean and Jerk
推雪橇 = Sled Push
拉雪橇 = Sled Pull
翻轮胎 = Tire Flip
哑铃 = Dumbbell
徒手 = Bodyweight
杠铃 = Barbell
固定器械 = Machine
平凳 = Bench
龙门架 = Cable
壶铃 = Kettlebell
史密斯机 = Smith machine
单杠 = Pull-up bar
有氧器械 = Cardio machine
上斜凳 = Incline bench
下斜凳 = Decline bench
地雷管 = Landmine
曲杆 = EZ bar
台阶 = Step
背包 = Backpack
泡沫轴 = Foam roller
髋内收肌群 = Hip adductors
雪橇 = Sled
自行车 = Bicycle
毛巾 = Towel
负重背心 = Weighted vest
泳池 = Pool
斜垫 = Wedge
瑜伽球 = Stability ball
悬挂训练带 = Suspension trainer
墙 = Wall
深蹲架 = Squat rack
杠铃片 = Weight plate
弹力带 = Resistance band
迷你弹力带 = Mini band
牧师凳 = Preacher bench
跳箱 = Plyo box
立柱 = Post
双杠 = Parallel bars
罗马椅 = Roman chair
腕力卷轴 = Wrist roller
六角杠 = Trap bar
固定点 = Anchor point
GHD 训练椅 = GHD machine
举腿架 = Captain's chair
健腹轮 = Ab wheel
俯卧撑架 = Parallettes
药球 = Medicine ball
腹肌 = Abs
腹斜肌 = Obliques
三角肌 = Delts
臀肌 = Glutes
腘绳肌 = Hamstrings
股四头肌 = Quads
小腿 = Calves
胫骨前肌 = Shins
胸大肌 = Chest
背阔肌 = Lats
斜方肌 = Traps
下背 = Lower back
肱二头肌 = Biceps
肱三头肌 = Triceps
前臂 = Forearms
米饭 = Rice
杂粮饭 = Mixed-grain rice
馒头 = Steamed bun
肉包子 = Pork bun
面条 = Noodles
全麦面包 = Wholemeal bread
燕麦片 = Oats
红薯 = Sweet potato
玉米 = Corn
土豆 = Potato
水煮蛋 = Boiled egg
蛋清 = Egg white
鸡胸肉 = Chicken breast
瘦牛肉 = Lean beef
猪里脊 = Pork loin
三文鱼 = Salmon
虾仁 = Shrimp
豆腐 = Tofu
牛奶 = Milk
脱脂牛奶 = Skimmed milk
无糖酸奶 = Unsweetened yogurt
希腊酸奶 = Greek yogurt
无糖豆浆 = Unsweetened soy milk
蛋白粉 = Protein powder
蛋白棒 = Protein bar
香蕉 = Banana
苹果 = Apple
橙子 = Orange
蓝莓 = Blueberries
西兰花 = Broccoli
炒青菜 = Stir-fried greens
番茄炒蛋 = Tomato and egg stir-fry
宫保鸡丁 = Kung pao chicken
坚果 = Nuts
牛油果 = Avocado
食用油 = Cooking oil
饺子 = Dumplings
牛肉面 = Beef noodle soup
炒饭 = Fried rice
牛肉汉堡 = Beef burger
美式咖啡 = Americano
拿铁 = Latte
可乐 = Cola
啤酒 = Beer
主食 = Staples
肉 = Meat
鱼虾 = Fish and seafood
蛋 = Eggs
奶 = Dairy
豆制品 = Beans and soy
蔬菜 = Vegetables
菌藻 = Mushrooms and seaweed
水果 = Fruit
油 = Oils and fats
面点 = Noodles and dumplings
熟食 = Ready to eat
点心 = Sweets and snacks
饮品 = Drinks
调味 = Seasonings
糖 = Sugar and honey
1 碗（约 150 g 熟） = 1 bowl (about 150 g cooked)
1 碗（约 200 g 熟） = 1 bowl (about 200 g cooked)
1 个（约 100 g） = 1 piece (about 100 g)
1 个（约 200 g） = 1 piece (about 200 g)
1 片（约 35 g） = 1 slice (about 35 g)
40 g（干） = 40 g (dry)
100 g（熟） = 100 g (cooked)
200 g（水煮） = 200 g (boiled)
1 根 = 1 piece
1 个 = 1 piece
半个 = Half
1 碗 = 1 bowl
1 大碗 = 1 large bowl
1 盘 = 1 plate
1 杯 = 1 cup
1 份 = 1 serving
1 盒（250 ml） = 1 carton (250 ml)
1 杯（150 g） = 1 cup (150 g)
1 杯（300 ml） = 1 glass (300 ml)
1 杯（350 ml） = 1 cup (350 ml)
1 罐（330 ml） = 1 can (330 ml)
1 勺（30 g） = 1 scoop (30 g)
1 根（60 g） = 1 bar (60 g)
1 盘（约 200 g） = 1 plate (about 200 g)
1 份（约 200 g） = 1 serving (about 200 g)
1 小把（25 g） = 1 small handful (25 g)
1 汤匙（10 g） = 1 tablespoon (10 g)
10 个（猪肉白菜） = 10 pieces (pork and cabbage)
"""

/** [TERMS] in Italian: the same words on the left. */
private const val TERMS_IT = """
早餐 = Colazione
午餐 = Pranzo
晚餐 = Cena
加餐 = Spuntino
男 = Uomo
女 = Donna
增肌 = Massa muscolare
减脂 = Perdita di grasso
提升力量 = Forza
体能与健康 = Forma fisica generale
塑形 = Ricomposizione corporea
新手（不到 6 个月） = Principiante (meno di 6 mesi)
入门（6 个月到 2 年） = Novizio (da 6 mesi a 2 anni)
进阶（2 年以上） = Avanzato (oltre 2 anni)
高水平（多年系统训练） = Esperto (anni di allenamento strutturato)
久坐 = Sedentario
轻度活动 = Leggermente attivo
中度活动 = Moderatamente attivo
重体力 = Molto attivo
体重 = peso
年龄 = età
身高 = altezza
胸部 = Petto
背部 = Schiena
肩部 = Spalle
手臂 = Braccia
腿部 = Gambe
臀部 = Glutei
核心 = Core
全身 = Total body
其他 = Altro
有氧 = Cardio
拉伸热身 = Stretching
力量训练 = Allenamento di forza
跑步 = Corsa
跑步机 = Tapis roulant
越野跑 = Trail running
快走 = Camminata veloce
徒步 = Escursionismo
登山 = Camminata in montagna
爬坡 = Camminata in salita
骑行 = Ciclismo
动感单车 = Spinning
游泳 = Nuoto
自由泳 = Stile libero
蛙泳 = Rana
仰泳 = Dorso
蝶泳 = Farfalla
水中有氧 = Acquagym
划船机 = Vogatore
滑雪机 = Ski erg
椭圆机 = Ellittica
登山机 = Stair climber
爬楼梯 = Salire le scale
跳绳 = Salto della corda
战绳 = Battle rope
有氧操 = Aerobica
搏击操 = Cardio kickboxing
拳击 = Pugilato
跳舞 = Ballo
篮球 = Basket
足球 = Calcio
羽毛球 = Badminton
乒乓球 = Ping pong
网球 = Tennis
匹克球 = Pickleball
排球 = Pallavolo
飞盘 = Frisbee
攀岩 = Arrampicata
滑雪 = Sci
滑冰 = Pattinaggio su ghiaccio
轮滑 = Pattinaggio a rotelle
瑜伽 = Yoga
普拉提 = Pilates
拉伸放松 = Stretching
负重引体向上 = Trazioni zavorrate
单臂高位下拉 = Lat machine a un braccio
古巴推举 = Cuban press
直杆下压 = Pushdown con barra dritta
倒蹬 = Leg press da sdraiato
行走箭步蹲 = Affondi in camminata
直腿硬拉 = Stacco a gambe tese
挺举 = Slancio
壶铃挺举 = Slancio con kettlebell
推雪橇 = Spinta della slitta
拉雪橇 = Traino della slitta
翻轮胎 = Ribaltamento dello pneumatico
哑铃 = Manubri
徒手 = Corpo libero
杠铃 = Bilanciere
固定器械 = Macchina
平凳 = Panca
龙门架 = Cavi
壶铃 = Kettlebell
史密斯机 = Multipower
单杠 = Sbarra
有氧器械 = Macchina cardio
上斜凳 = Panca inclinata
下斜凳 = Panca declinata
地雷管 = Landmine
曲杆 = Bilanciere EZ
台阶 = Step
背包 = Zaino
泡沫轴 = Foam roller
髋内收肌群 = Adduttori dell’anca
雪橇 = Slitta
自行车 = Bicicletta
毛巾 = Asciugamano
负重背心 = Giubbotto zavorrato
泳池 = Piscina
斜垫 = Cuneo
瑜伽球 = Fitball
悬挂训练带 = Cinghie di sospensione
墙 = Muro
深蹲架 = Rack
杠铃片 = Disco
弹力带 = Elastico
迷你弹力带 = Mini band
牧师凳 = Panca Scott
跳箱 = Box pliometrico
立柱 = Palo
双杠 = Parallele
罗马椅 = Panca per iperestensioni
腕力卷轴 = Wrist roller
六角杠 = Trap bar
固定点 = Punto di ancoraggio
GHD 训练椅 = Panca GHD
举腿架 = Sedia romana
健腹轮 = Ruota per addominali
俯卧撑架 = Parallette
药球 = Palla medica
腹肌 = Addominali
腹斜肌 = Obliqui
三角肌 = Deltoidi
臀肌 = Glutei
腘绳肌 = Femorali
股四头肌 = Quadricipiti
小腿 = Polpacci
胫骨前肌 = Tibiali
胸大肌 = Pettorali
背阔肌 = Dorsali
斜方肌 = Trapezi
下背 = Zona lombare
肱二头肌 = Bicipiti
肱三头肌 = Tricipiti
前臂 = Avambracci
米饭 = Riso
杂粮饭 = Riso ai cereali misti
馒头 = Panino cinese al vapore
肉包子 = Panino al vapore con maiale
面条 = Noodles
全麦面包 = Pane integrale
燕麦片 = Fiocchi d'avena
红薯 = Patata dolce
玉米 = Mais
土豆 = Patata
水煮蛋 = Uovo sodo
蛋清 = Albume
鸡胸肉 = Petto di pollo
瘦牛肉 = Manzo magro
猪里脊 = Lonza di maiale
三文鱼 = Salmone
虾仁 = Gamberi sgusciati
豆腐 = Tofu
牛奶 = Latte
脱脂牛奶 = Latte scremato
无糖酸奶 = Yogurt senza zucchero
希腊酸奶 = Yogurt greco
无糖豆浆 = Latte di soia senza zucchero
蛋白粉 = Proteine in polvere
蛋白棒 = Barretta proteica
香蕉 = Banana
苹果 = Mela
橙子 = Arancia
蓝莓 = Mirtilli
西兰花 = Broccoli
炒青菜 = Verdure saltate
番茄炒蛋 = Uova strapazzate al pomodoro
宫保鸡丁 = Pollo kung pao
坚果 = Frutta secca
牛油果 = Avocado
食用油 = Olio
饺子 = Ravioli cinesi
牛肉面 = Zuppa di noodles al manzo
炒饭 = Riso saltato
牛肉汉堡 = Hamburger di manzo
美式咖啡 = Caffè americano
拿铁 = Caffellatte
可乐 = Cola
啤酒 = Birra
主食 = Cereali e amidi
肉 = Carne
鱼虾 = Pesce e frutti di mare
蛋 = Uova
奶 = Latticini
豆制品 = Legumi e soia
蔬菜 = Verdure
菌藻 = Funghi e alghe
水果 = Frutta
油 = Oli e grassi
面点 = Noodles e ravioli
熟食 = Piatti pronti
点心 = Dolci e snack
饮品 = Bevande
调味 = Condimenti
糖 = Zucchero e miele
1 碗（约 150 g 熟） = 1 ciotola (circa 150 g cotto)
1 碗（约 200 g 熟） = 1 ciotola (circa 200 g cotto)
1 个（约 100 g） = 1 pezzo (circa 100 g)
1 个（约 200 g） = 1 pezzo (circa 200 g)
1 片（约 35 g） = 1 fetta (circa 35 g)
40 g（干） = 40 g (secco)
100 g（熟） = 100 g (cotto)
200 g（水煮） = 200 g (lessato)
1 根 = 1 pezzo
1 个 = 1 pezzo
半个 = Mezzo
1 碗 = 1 ciotola
1 大碗 = 1 ciotola grande
1 盘 = 1 piatto
1 杯 = 1 tazza
1 份 = 1 porzione
1 盒（250 ml） = 1 brick (250 ml)
1 杯（150 g） = 1 vasetto (150 g)
1 杯（300 ml） = 1 bicchiere (300 ml)
1 杯（350 ml） = 1 tazza (350 ml)
1 罐（330 ml） = 1 lattina (330 ml)
1 勺（30 g） = 1 misurino (30 g)
1 根（60 g） = 1 barretta (60 g)
1 盘（约 200 g） = 1 piatto (circa 200 g)
1 份（约 200 g） = 1 porzione (circa 200 g)
1 小把（25 g） = 1 manciata (25 g)
1 汤匙（10 g） = 1 cucchiaio (10 g)
10 个（猪肉白菜） = 10 pezzi (maiale e cavolo)
"""
