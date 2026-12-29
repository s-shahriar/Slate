package com.syed.slate.ui.screen

import androidx.compose.ui.layout.onSizeChanged
import com.syed.slate.ui.component.SlateDropdown
import com.syed.slate.ui.component.DropOption
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import com.syed.slate.ui.practice.accentBar
import com.syed.slate.ui.practice.practiceCard
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import com.syed.slate.ui.component.BarTitle
import com.syed.slate.ui.component.SlateTopBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.syed.slate.SlateApp
import com.syed.slate.backend.ModuleId
import com.syed.slate.content.PoolSet
import com.syed.slate.content.QuizPool
import com.syed.slate.practice.Category
import com.syed.slate.practice.Practice
import com.syed.slate.practice.Topic
import com.syed.slate.progress.Flag
import com.syed.slate.ui.SlateViewModel
import com.syed.slate.ui.practice.CommandPractice
import com.syed.slate.ui.practice.DrillFilter
import com.syed.slate.ui.practice.FilterBar
import com.syed.slate.ui.practice.ImpWeakButtons
import com.syed.slate.ui.practice.SampleTableBlocks
import com.syed.slate.ui.practice.monoStyle
import com.syed.slate.ui.practice.noteStyle
import com.syed.slate.ui.reader.DataTable
import com.syed.slate.ui.theme.LocalPalette
import com.syed.slate.ui.theme.Mono

private val tabs = listOf("Info", "Commands", "Practice")

/** One category (Linux or SQL): pick a topic, then read Info, browse Commands, or drill. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PracticeScreen(vm: SlateViewModel, categoryId: String, onBack: () -> Unit) {
    val app = LocalContext.current.applicationContext as SlateApp
    val blobVer by app.module(ModuleId.ICT).blobs.version.collectAsState()
    val cat = remember(blobVer) { app.practice }.firstOrNull { it.id == categoryId } ?: return
    val m = vm.module(ModuleId.ICT)
    val flags by m.progress.flags.collectAsState()
    var topicId by rememberSaveable { mutableStateOf(cat.topics.first().id) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val topic = cat.topics.firstOrNull { it.id == topicId } ?: cat.topics.first()
    val sample = cat.sampleFor(topic)
    val drills = remember(cat, topic) { Practice.drillsFor(cat, topic) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            SlateTopBar(
                title = { BarTitle("${cat.name} Practice", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { pad ->
        // Edge-to-edge: the Scaffold padding has no keyboard inset, so without imePadding the answer field sits under the
        // keyboard. With it the scroll area shrinks and keeps the focused field in view.
        Column(Modifier.fillMaxSize().padding(pad).consumeWindowInsets(pad).imePadding()) {
            TopicDropdown(cat, topic, Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { topicId = it; tab = 0 }
            PracticeTabs(tab) { tab = it }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                when (tab) {
                    0 -> InfoPanel(topic)
                    1 -> {
                        sample?.let { SampleSection(it) }
                        CommandsPanel(cat, topic, flags, m.progress)
                    }
                    else -> CommandPractice(drills, flags, m.progress)
                }
            }
        }
    }
}

/** The web's `.practice-tab` pills: the active one is tinted with the accent and ringed in it. */
@Composable
private fun PracticeTabs(current: Int, onSelect: (Int) -> Unit) {
    val p = LocalPalette.current
    val accent = MaterialTheme.colorScheme.primary
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        tabs.forEachIndexed { i, t ->
            val on = current == i
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (on) accent.copy(alpha = .14f) else p.surface)
                    .border(BorderStroke(if (on) 1.5.dp else 1.dp, if (on) accent else p.outline), RoundedCornerShape(10.dp))
                    .clickable { onSelect(i) }.padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) { Text(t, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = if (on) accent else p.text2) }
        }
    }
}

/** Topics grouped under "SET A" / "SET B" headers when the category has sets (SQL); one flat list otherwise (Linux). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TopicDropdown(cat: Category, current: Topic, modifier: Modifier, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var width by remember { mutableStateOf(0) }
    val groups = cat.topics.groupBy { it.set.orEmpty() }
    Box(modifier.onSizeChanged { width = it.width }) {
        com.syed.slate.ui.component.SlateDropTrigger((current.set?.let { "SET $it · " }.orEmpty()) + current.name, { open = true })
        com.syed.slate.ui.component.SlateMenu(open, { open = false }, minWidthPx = width) {
            groups.forEach { (set, topics) ->
                if (set.isNotEmpty()) com.syed.slate.ui.component.SlateMenuHeader("SET $set")
                // Mark where you are: web parity with `.practice-dd-item.active` — accent, bold, a tick.
                topics.forEach { t -> com.syed.slate.ui.component.SlateMenuItem(t.name, t.id == current.id, { onSelect(t.id); open = false }) }
            }
        }
    }
}

@Composable
private fun InfoPanel(topic: Topic) {
    val info = topic.info ?: return
    Column(Modifier.practiceCard().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(topic.name, Modifier.accentBar(MaterialTheme.colorScheme.primary).padding(start = 10.dp), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        info.summary.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = LocalPalette.current.text2) }
        info.table?.let { DataTable(it.headers, it.rows) }
    }
}

@Composable
private fun SampleSection(data: com.syed.slate.practice.SampleTables) {
    var open by rememberSaveable { mutableStateOf(true) }
    val p = LocalPalette.current
    Column(Modifier.practiceCard().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.TextButton(onClick = { open = !open }) { Text(if (open) "▾ Sample Data" else "▸ Sample Data", style = MaterialTheme.typography.titleSmall) }
            Text("— query গুলো এই rows-এর উপর চলে", style = MaterialTheme.typography.labelMedium, color = p.text3)
        }
        if (open) SampleTableBlocks(data)
    }
}

@Composable
private fun CommandsPanel(cat: Category, topic: Topic, flags: Map<String, Flag>, progress: com.syed.slate.progress.ProgressRepository) {
    val p = LocalPalette.current
    val list = remember(topic) { Practice.buildCommandList(topic.commands, topic.practice) }
    var filter by rememberSaveable { mutableStateOf(DrillFilter.ALL) }
    if (list.isEmpty()) return
    fun id(key: String) = Practice.cmdId(cat.id, topic.id, key)
    val important = list.count { QuizPool.matches(PoolSet.IMPORTANT, flags[id(it.key)]) }
    val weak = list.count { QuizPool.matches(PoolSet.WEAK, flags[id(it.key)]) }
    val visible = list.filter {
        when (filter) {
            DrillFilter.ALL -> true
            DrillFilter.IMPORTANT -> QuizPool.matches(PoolSet.IMPORTANT, flags[id(it.key)])
            DrillFilter.WEAK -> QuizPool.matches(PoolSet.WEAK, flags[id(it.key)])
        }
    }
    FilterBar(filter, { filter = it }, list.size, important, weak)
    if (visible.isEmpty()) Text(if (filter == DrillFilter.WEAK) "কোনো Weak command নেই।" else "কোনো important command নেই — 🔖 চিহ্নে ট্যাপ করে যোগ করো।", style = MaterialTheme.typography.bodyMedium, color = p.text3)
    visible.forEach { c ->
        Column(Modifier.practiceCard().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (c.prompt.isNotEmpty()) Text(c.prompt, Modifier.accentBar(MaterialTheme.colorScheme.primary).padding(start = 10.dp), style = MaterialTheme.typography.titleSmall)
            c.cmds.forEach {
                Text(
                    it, Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = .08f))
                        .border(BorderStroke(1.dp, p.outline.copy(alpha = .6f)), RoundedCornerShape(8.dp)).padding(10.dp),
                    style = monoStyle, color = MaterialTheme.colorScheme.primary,
                )
            }
            if (c.desc.isNotEmpty()) Text(c.desc, style = noteStyle, color = p.text2)
            ImpWeakButtons(flags[id(c.key)] ?: Flag(), id(c.key), progress)
        }
    }
}

/** Something on Practice that is read, not typed: a lesson (SQL, ER & UML, Template) or a program ([lesson] null). */
class PracticeRead(val part: String, val partName: String, val uid: String, val title: String, val sub: String, val lesson: String?)

/** Every readable item on Practice, in the order of its cards. Web parity: src/data/practice/lessons.js plus the programs. */
fun practiceReads(topics: List<SqlTopic>, content: com.syed.slate.content.ModuleContent?): List<PracticeRead> =
    topics.flatMap { t ->
        val name = when (t.id) { SqlLabIndex.ER -> t.name; SqlLabIndex.TEMPLATE -> "Programming · Template"; else -> "SQL · ${t.name}" }
        t.lessons.mapNotNull { l -> SqlLabIndex.uid(t, l)?.let { PracticeRead(t.id, name, it, l.title, l.concept, l.id) } }
    } + content?.items("written", com.syed.slate.content.LongForm.PROGRAMMING).orEmpty().mapNotNull { q ->
        q.uid?.let { PracticeRead("codes", "Programming · Codes", it, q.question.substringBefore(':'), q.question.substringAfter(':', "").trim(), null) }
    }

/**
 * Every practice item you marked Important (or only the Weak ones), of every part of Practice or just one of them. Lessons
 * and programs are a list that opens each one; Linux commands run as one drill under it. Web parity with
 * PracticeImportantScreen/Run. Changing the switch or the part restarts the drill on the new selection.
 */
@Composable
fun PracticeImportantScreen(vm: SlateViewModel, onBack: () -> Unit, onLesson: (String) -> Unit, onProgram: (String) -> Unit) {
    val app = LocalContext.current.applicationContext as SlateApp
    val m = vm.module(ModuleId.ICT)
    val p = LocalPalette.current
    val flags by m.progress.flags.collectAsState()
    val blobVer by app.module(ModuleId.ICT).blobs.version.collectAsState()
    val categories = remember(blobVer) { app.practice }
    // Each drill with its category id, so the run can be limited to one category.
    val all = remember(blobVer) { categories.flatMap { c -> c.topics.flatMap { t -> Practice.drillableFor(c, t, tag = true).map { c.id to it } } } }
    var weakOnly by rememberSaveable { mutableStateOf(false) }
    var scope by rememberSaveable { mutableStateOf("all") }
    val content = (m.content.state.collectAsState().value as? com.syed.slate.content.ContentState.Ready)?.content
    val reads = remember(blobVer, content) { practiceReads(SqlLabIndex.topics(m.blobs), content) }
    val set = if (weakOnly) PoolSet.WEAK else PoolSet.IMPORTANT
    fun count(s: PoolSet, part: String?) = all.count { (cid, d) -> (part == null || cid == part) && QuizPool.matches(s, flags[d.id]) } +
        reads.count { (part == null || it.part == part) && QuizPool.matches(s, flags[it.uid]) }
    // Only parts with marked items in the current set are offered; a scope that empties falls back to all.
    val scopes = (categories.map { it.id to it.name } + reads.map { it.part to it.partName }.distinct()).filter { count(set, it.first) > 0 }
    val runScope = if (scopes.any { it.first == scope }) scope else "all"
    val shownReads = reads.filter { (runScope == "all" || it.part == runScope) && QuizPool.matches(set, flags[it.uid]) }
    // Items un-marked mid-drill drop out of the list, as on the web.
    val drills = all.filter { (cid, d) -> (runScope == "all" || cid == runScope) && QuizPool.matches(set, flags[d.id]) }.map { it.second }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            Text("Important · Practice", style = MaterialTheme.typography.titleLarge)
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ScopeChip("সব Important (${count(PoolSet.IMPORTANT, null)})", !weakOnly, p.imp) { weakOnly = false }
                ScopeChip("শুধু Weak (${count(PoolSet.WEAK, null)})", weakOnly, p.warn) { weakOnly = true }
            }
            Text("কোন অংশ দেখবে", style = MaterialTheme.typography.labelMedium, color = p.text3)
            SlateDropdown(
                listOf(DropOption("all", "সব", count(set, null))) + scopes.map { (id, name) -> DropOption(id, name, count(set, id)) },
                runScope, { scope = it },
            )
            shownReads.groupBy { it.partName }.forEach { (name, items) ->
                Text("$name (${items.size})", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelLarge, color = p.text3)
                items.forEach { r ->
                    Column(
                        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(p.surface).border(1.dp, p.outline, MaterialTheme.shapes.large)
                            .clickable { if (r.lesson != null) onLesson(r.lesson) else onProgram(r.uid) }.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(r.title, style = MaterialTheme.typography.titleMedium)
                        if (r.sub.isNotEmpty()) Text(r.sub, style = MaterialTheme.typography.bodySmall, color = p.text2)
                        ImpWeakButtons(flags[r.uid] ?: Flag(), r.uid, m.progress)
                    }
                }
            }
            if (drills.isNotEmpty() && shownReads.isNotEmpty()) Text("লিখে practice (${drills.size})", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelLarge, color = p.text3)
            if (drills.isEmpty() && shownReads.isEmpty()) {
                Text(
                    if (weakOnly) "এখনো কোনো Weak practice নেই।" else "এখনো কিছু Important করা হয়নি। Practice-এর যেকোনো জায়গায় 🔖 চাপলে সেটা এখানে আসবে।",
                    Modifier.padding(top = 24.dp), style = MaterialTheme.typography.bodyMedium, color = p.text2,
                )
            } else if (drills.isNotEmpty()) key(runScope, weakOnly) {
                CommandPractice(drills, flags, m.progress, showFilter = false)
            }
        }
    }
}

/** A selectable pill for the Important/Weak switch and the category scope. */
@Composable
private fun ScopeChip(label: String, selected: Boolean, color: Color, onClick: () -> Unit) {
    val p = LocalPalette.current
    Text(
        label,
        Modifier.clip(RoundedCornerShape(50)).background(if (selected) color.copy(alpha = .16f) else Color.Transparent)
            .border(BorderStroke(1.dp, if (selected) color else p.outline), RoundedCornerShape(50))
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp),
        style = MaterialTheme.typography.labelLarge, color = if (selected) color else p.text2,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
    )
}
