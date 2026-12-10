package com.bhorer.prostuti

import android.content.Context
import android.graphics.Color as AColor
import android.os.Bundle
import androidx.activity.*
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.random.Random

class Question(val text: String) { val options = mutableListOf<String>(); var answer = -1; var stars = 0 }
class Article(val title: String) { val body = StringBuilder() }
class Section(val name: String) { val articles = mutableListOf<Article>() }
class Issue(val sections: List<Section>, val questions: List<Question>, val bad: Int)

fun parse(text: String): Issue {
    val sections = mutableListOf<Section>()
    val all = mutableListOf<Question>()
    var q: Question? = null
    for (line in text.removePrefix("\uFEFF").lines().map { it.trim() }) {
        val rest = line.drop(2).trim()
        val current = q
        when {
            line.startsWith("//") -> {}
            line.startsWith("==") -> { sections += Section(rest); q = null }
            line.startsWith("# ") -> { sections.lastOrNull()?.articles?.add(Article(rest)); q = null }
            line.startsWith("? ") -> q = Question(rest).also { all += it }
            current != null && (line.startsWith("- ") || line.startsWith("* ")) -> {
                if (line[0] == '*') { current.answer = current.options.size; current.stars++ }
                current.options += rest
            }
            current == null && sections.isNotEmpty() -> {
                val s = sections.last()
                if (s.articles.isEmpty() && line.isNotEmpty()) s.articles += Article("")
                s.articles.lastOrNull()?.body?.appendLine(line)
            }
        }
    }
    val good = all.filter { it.stars == 1 && it.options.size >= 2 }
    return Issue(sections.filter { it.articles.isNotEmpty() }, good, all.size - good.size)
}

class Store(private val context: Context) {
    private val prefs = context.getSharedPreferences("reader", Context.MODE_PRIVATE)
    private val files = context.assets.list("").orEmpty().filter { it.matches(Regex("\\d{3}\\.txt")) }.sorted()
    val count get() = files.size

    /** অ্যাপ চালুর পর আজ কততম দিন। ফোনের তারিখ পেছালেও কমে না। */
    fun day(): Int {
        val now = LocalDate.now().toEpochDay()
        val start = prefs.getLong("start", now)
        val seen = maxOf(now, prefs.getLong("seen", now))
        prefs.edit().putLong("start", start).putLong("seen", seen).apply()
        return (seen - start + 1).toInt()
    }
    fun date(n: Int): LocalDate = LocalDate.ofEpochDay(prefs.getLong("start", 0) + n - 1)
    fun issue(n: Int) = parse(context.assets.open(files[n - 1]).bufferedReader().use { it.readText() })

    fun result(n: Int): List<Int>? = prefs.getString("result$n", null)?.split(",")?.map { it.toInt() }
    fun submit(n: Int, picks: List<Int>, questions: List<Question>, today: Int) {
        prefs.edit().putString("result$n", picks.joinToString(",")).apply()
        questions.forEachIndexed { i, q -> if (picks[i] != q.answer) mark(n, i, today) }
    }
    private fun wrong() = prefs.getStringSet("wrong", emptySet())!!.toSet()
    /** since = যেদিন শেষবার ভুল হয়েছে; null হলে তালিকা থেকে বাদ */
    fun mark(n: Int, i: Int, since: Int?) {
        val rest = wrong().filterNot { it.startsWith("$n:$i:") }.toSet()
        prefs.edit().putStringSet("wrong", if (since == null) rest else rest + "$n:$i:$since").apply()
    }
    /** আগের কোনো দিনের ভুল, প্রতিদিন নতুন এলোমেলো ক্রমে */
    fun due(today: Int) = wrong().sorted().map { e -> e.split(":").map { it.toInt() } }
        .filter { it[2] < today && it[0] <= count }.shuffled(Random(today))
}

class MainActivity : ComponentActivity() {
    private lateinit var store: Store
    private val day = mutableIntStateOf(1)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.light(AColor.TRANSPARENT, AColor.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        store = Store(this)
        day.intValue = store.day()
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Green)) {
                Surface(color = Paper, contentColor = Ink) {
                    Box(Modifier.fillMaxSize().safeDrawingPadding()) { Home(store, day.intValue) }
                }
            }
        }
    }
    override fun onResume() { super.onResume(); day.intValue = store.day() }
}

private val Paper = Color(0xFFF8F9F5)
private val Ink = Color(0xFF17211E)
private val Green = Color(0xFF0F5C4A)
private val Red = Color(0xFFC8372D)
private val Line = Color(0xFFD5DBD3)

private fun bn(s: Any) = s.toString().map { if (it in '0'..'9') '০' + (it - '0') else it }.joinToString("")
private fun dateText(d: LocalDate) = bn(d.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale("bn", "BD"))))
private fun serif(size: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = FontFamily.Serif, fontSize = size.sp, lineHeight = (size * 1.55).sp, fontWeight = weight)

@Composable
private fun Home(store: Store, today: Int) {
    val latest = minOf(today, store.count)
    var archive by remember { mutableStateOf(false) }
    var number by remember(today) { mutableIntStateOf(latest) }
    val drafts = remember { mutableStateMapOf<String, Int>() }

    Column {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (latest == 0) Text("কোনো পত্রিকার ফাইল পাওয়া যায়নি।", Modifier.padding(24.dp))
            else if (archive) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
                Text("আগের সংখ্যা", style = serif(27, FontWeight.Bold))
                for (n in latest downTo 1) {
                    Column(Modifier.fillMaxWidth().clickable { number = n; archive = false }.padding(vertical = 14.dp)) {
                        Text(dateText(store.date(n)), style = serif(18))
                        Text("সংখ্যা ${bn(n)}", color = Green, fontSize = 13.sp)
                    }
                    HorizontalDivider(color = Line)
                }
            } else key(number, today) { Newspaper(store, number, today, number == latest, drafts) }
        }
        HorizontalDivider(color = Line)
        Row(Modifier.background(Color.White)) {
            listOf("আজকের পত্রিকা", "আগের সংখ্যা").forEachIndexed { i, label ->
                val color = if (archive == (i == 1)) Green else Color.Gray
                Column(
                    Modifier.weight(1f).clickable { archive = i == 1; if (i == 0) number = latest }.padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    NavIcon(i, color)
                    Text(label, color = color, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun NavIcon(kind: Int, color: Color) = Canvas(Modifier.size(24.dp)) {
    val u = size.width / 24
    fun line(x1: Int, y1: Int, x2: Int, y2: Int) = drawLine(color, Offset(x1 * u, y1 * u), Offset(x2 * u, y2 * u), 2 * u)
    line(3, 4, 21, 4); line(3, 20, 21, 20); line(3, 4, 3, 20); line(21, 4, 21, 20)
    if (kind == 0) { line(7, 8, 17, 8); line(7, 12, 17, 12); line(7, 16, 13, 16) }
    else { line(3, 9, 21, 9); line(8, 2, 8, 6); line(16, 2, 16, 6); line(7, 14, 10, 14); line(14, 14, 17, 14) }
}

@Composable
private fun Newspaper(store: Store, number: Int, today: Int, latest: Boolean, drafts: MutableMap<String, Int>) {
    val issue = remember { store.issue(number) }
    val hasWrong = remember { latest && store.due(today).isNotEmpty() }
    val tabs = issue.sections.map { it.name } + "পরীক্ষা" + if (hasWrong) listOf("ভুলের পত্রিকা") else emptyList()
    var tab by remember { mutableIntStateOf(0) }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("ভোরের প্রস্তুতি", style = serif(32, FontWeight.Black), color = Green)
            Text("${dateText(store.date(number))}, সংখ্যা ${bn(number)}", fontSize = 13.sp)
        }
        HorizontalDivider(thickness = 2.dp, color = Ink)
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            tabs.forEachIndexed { i, name ->
                Text(name, Modifier.clickable { tab = i }.padding(horizontal = 14.dp, vertical = 11.dp),
                    color = if (i == tab) Red else Ink, maxLines = 1,
                    fontWeight = if (i == tab) FontWeight.Bold else FontWeight.Normal)
            }
        }
        HorizontalDivider(color = Line)
        key(tab) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val section = issue.sections.getOrNull(tab)
                when {
                    section != null -> section.articles.forEachIndexed { i, a ->
                        if (i > 0) HorizontalDivider(color = Line)
                        if (a.title.isNotEmpty()) Text(a.title, style = serif(if (i == 0) 28 else 21, FontWeight.Bold))
                        Text(a.body.toString().trim(), style = serif(17))
                    }
                    tab == issue.sections.size -> Exam(store, issue, number, today, drafts)
                    else -> Mistakes(store, today)
                }
            }
        }
    }
}

@Composable
private fun Exam(store: Store, issue: Issue, number: Int, today: Int, drafts: MutableMap<String, Int>) {
    var result by remember { mutableStateOf(store.result(number)) }
    var warned by remember { mutableStateOf(false) }
    val picks = result?.takeIf { it.size == issue.questions.size }
        ?: List(issue.questions.size) { drafts["$number:$it"] ?: -1 }
    val done = result != null

    if (issue.bad > 0) Text("ফাইলের ${bn(issue.bad)}টি প্রশ্নে সমস্যা আছে (* চিহ্ন বা অপশন দেখুন)।", color = Red)
    if (done) {
        val right = issue.questions.indices.count { picks[it] == issue.questions[it].answer }
        Text("ফলাফল: ${bn(picks.size)}-এ ${bn(right)} সঠিক", style = serif(26, FontWeight.Bold), color = Green)
        Text("ভুল বা বাদ পড়া প্রশ্নগুলো আগামীকাল থেকে ভুলের পত্রিকায় আসবে।")
    } else Text("মোট প্রশ্ন ${bn(picks.size)}টি। জমা একবারই দেওয়া যাবে।")

    issue.questions.forEachIndexed { i, q ->
        QuestionView("${bn(i + 1)}. ${q.text}", q.options, picks[i], if (done) picks[i] == q.answer else null) {
            if (!done) drafts["$number:$i"] = it
        }
    }
    if (!done && picks.isNotEmpty()) {
        val blank = picks.count { it < 0 }
        if (warned && blank > 0) Text("${bn(blank)}টি প্রশ্ন বাকি। তবু জমা দিতে আবার চাপুন।", color = Red)
        Button({
            if (blank > 0 && !warned) warned = true
            else { store.submit(number, picks, issue.questions, today); result = picks }
        }, Modifier.fillMaxWidth()) { Text("উত্তরপত্র জমা দিন") }
    }
}

@Composable
private fun Mistakes(store: Store, today: Int) {
    val list = remember {
        store.due(today).mapNotNull { (n, i) -> store.issue(n).questions.getOrNull(i)?.let { Triple(n, i, it) } }
    }
    val picked = remember { mutableStateMapOf<Int, Int>() }
    Text("ভুলের পত্রিকা", style = serif(28, FontWeight.Bold), color = Red)
    Text(if (list.isEmpty()) "আজ আর কোনো প্রশ্ন বাকি নেই।" else "সঠিক না হওয়া পর্যন্ত প্রশ্নগুলো প্রতিদিন ফিরবে।")
    list.forEachIndexed { k, (n, i, q) ->
        val chosen = picked[k]
        QuestionView("${bn(k + 1)}. ${q.text}", q.options, chosen ?: -1, chosen?.let { it == q.answer }) {
            if (chosen == null) {
                picked[k] = it
                store.mark(n, i, if (it == q.answer) null else today)
            }
        }
    }
}

/** ok == null হলে এখনো যাচাই হয়নি। সঠিক উত্তর আলাদা করে দেখানো হয় না। */
@Composable
private fun QuestionView(title: String, options: List<String>, chosen: Int, ok: Boolean?, pick: (Int) -> Unit) {
    HorizontalDivider(color = Line)
    Text(title, style = serif(18, FontWeight.Bold))
    options.forEachIndexed { i, option ->
        val fill = if (chosen != i) Color.White else when (ok) { true -> Green; false -> Red; else -> Ink }
        Row(Modifier.fillMaxWidth().clickable { pick(i) }.padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(28.dp).clip(CircleShape).background(fill).border(1.5.dp, Ink, CircleShape),
                contentAlignment = Alignment.Center) {
                Text(listOf("ক", "খ", "গ", "ঘ", "ঙ", "চ").getOrElse(i) { "•" },
                    color = if (chosen == i) Color.White else Ink, fontSize = 13.sp)
            }
            Text(option, Modifier.padding(start = 12.dp), style = serif(16))
        }
    }
    if (ok != null) Text(if (ok) "সঠিক" else if (chosen < 0) "উত্তর দেওয়া হয়নি" else "ভুল",
        color = if (ok) Green else Red, fontWeight = FontWeight.Bold)
}
