package com.gymlog.app.data

import com.gymlog.app.data.library.ENGLISH_EXERCISES
import java.util.Locale

// The app in Chinese or English. Android keeps the choice made in Settings (LanguageSetting) and gives
// the whole app that language: strings.xml, Locale.getDefault(), and through it the text written in the
// code with tr(). The phone's own language counts until one is picked.

/** English for a phone in any language but Chinese, as strings.xml has it. */
val inEnglish: Boolean get() = Locale.getDefault().language != "zh"

/** Text written in the code. The Chinese is the web page's wording (CoreGoldenTest). */
fun tr(zh: String, en: String): String = if (inEnglish) en else zh

/** "1 set", "3 sets", for the English. */
fun plural(n: Int, one: String): String = if (n == 1) "1 $one" else "$n ${one}s"

/**
 * [stored] in the app's language. Meals, goals, muscle groups, kinds of cardio and the foods the app
 * offers are kept in Chinese whatever the language: the rules, the sync and the web page know them by
 * those words. Anything the user made up stays as it is.
 */
fun term(stored: String): String = if (inEnglish) ENGLISH_TERMS[stored] ?: foodTerms[stored] ?: servingTerm(stored) ?: stored else stored

/** The food library's English names (FoodDb.load), by its Chinese ones. */
@Volatile private var foodTerms: Map<String, String> = emptyMap()

fun registerFoodTerms(names: Map<String, String>) {
    foodTerms = names
}

/** A serving the app wrote, in English: "2 个（100 g）" → "2 pieces (100 g)", "半根" → "½ piece". */
private fun servingTerm(stored: String): String? {
    val m = SERVING.find(stored) ?: return null
    val (n, measure, grams) = m.destructured
    val (one, many) = MEASURES_EN[measure] ?: return null
    val count = if (n == "半") "½" else n
    val word = if (n == "半" || n == "1") one else many
    return "$count $word" + if (grams.isNotEmpty()) " ($grams g)" else ""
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

/** The same for an exercise's name. (Apart, because 跳箱 is both a box and the jump onto it.) */
fun exerciseTerm(stored: String): String = if (inEnglish) ENGLISH_NAMES[stored] ?: term(stored) else stored

private val ENGLISH_NAMES by lazy { parseTerms(ENGLISH_EXERCISES) }
private val ENGLISH_TERMS by lazy { parseTerms(TERMS) }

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
