package com.syed.slate.ui.screen

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Factory
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.HowToVote
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import com.syed.slate.ui.quiz.StudyCard
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.syed.slate.ui.component.BarTitle
import com.syed.slate.ui.component.SlateTopBar
import com.syed.slate.ui.reader.QuestionPeekBar
import com.syed.slate.ui.quiz.FlagBar
import kotlinx.coroutines.launch
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.syed.slate.backend.ModuleId
import com.syed.slate.content.ContentState
import com.syed.slate.content.Item
import com.syed.slate.content.LongForm
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import com.syed.slate.content.PoolSet
import com.syed.slate.content.QuizPool
import com.syed.slate.content.SearchText
import com.syed.slate.content.TopicCatalog
import com.syed.slate.content.segment
import com.syed.slate.content.subsegment
import com.syed.slate.progress.Flag
import com.syed.slate.ui.SlateViewModel
import com.syed.slate.ui.reader.LongCard
import com.syed.slate.ui.theme.LocalPalette

private enum class ReaderFilter(val label: String) { ALL("সব"), IMPORTANT("Important"), WEAK("Weak") }

private sealed interface ListRow {
    data class SegmentCard(val name: String, val count: Int, val icon: String? = null, val key: String = name) : ListRow
    data class Label(val text: String, val key: String) : ListRow
    data class Card(val item: Item, val number: Int) : ListRow
}

/**
 * Written, Extra and Viva answers for one topic, every card shown. Questions tagged with a segment sit behind entry cards and open on a page of their own ([segment]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    vm: SlateViewModel, id: ModuleId, group: String, topic: String, segment: String?, focus: String?,
    onBack: () -> Unit, onSegment: (String) -> Unit, onFocusSegment: (String) -> Unit, onSwitchTopic: (String) -> Unit = {},
    onSaved: (kind: PoolSet, segment: String?) -> Unit = { _, _ -> },
    onExam: (segment: String?, pick: String?) -> Unit = { _, _ -> },
    onSwitchSegment: (String) -> Unit = {},
) {
    val m = vm.module(id)
    val state by m.content.state.collectAsState()
    val flags by m.progress.flags.collectAsState()
    val p = LocalPalette.current
    val content = (state as? ContentState.Ready)?.content
    val name = content?.groups?.firstOrNull { it.key == group }?.topics?.firstOrNull { it.slug == topic }?.name ?: TopicCatalog.prettify(topic)
    val all = remember(content, group, topic) { content?.items(group, topic).orEmpty() }
    var switcher by remember { mutableStateOf(false) }
    // Practice » Programming: every program on one page, under its sub-segment, whatever the segment says.
    val programs = group == "written" && topic == LongForm.PROGRAMMING

    var filter by rememberSaveable { mutableStateOf(ReaderFilter.ALL) }
    var query by rememberSaveable { mutableStateOf("") }
    var open by rememberSaveable { mutableStateOf(listOf<String>()) }
    // Eye (cover mode) on short-answer topics (Written » GK / Financial), like the web's.
    val short = group in LongForm.shortAnswer
    var cover by rememberSaveable { mutableStateOf(false) }
    val haystacks = remember(all) { all.associate { it.id to SearchText.haystack(it) } }
    val tokens = SearchText.tokens(query)

    // Extra with sub-groups (BB AD PREP › MCQ / Written › topic): a segment page lists its topics as entry cards and a
    // topic opens on a page of its own; [segment] is then "segment › topic" ([SUB_SEP]).
    val nested = group == "extra" && all.any { it.subsegment != null }
    val segName = segment?.substringBefore(SUB_SEP)
    val subName = segment?.takeIf { nested && SUB_SEP in it }?.substringAfter(SUB_SEP)
    val inScope: (Item) -> Boolean = { segment == null || (it.segment == segName && (subName == null || (it.subsegment ?: OTHER_TOPIC) == subName)) }

    // One topic of an MCQ list (a GK group, or a BB AD segment's topic): its switcher lists the sibling topics, not
    // the Extra categories, and it gets an Exam button (web parity: ExtraMcqGroups).
    val topicPage = if (nested) subName != null else group == "extra" && segment != null && all.isNotEmpty() && all.all { it.isQuizzable }
    if (switcher && content != null) {
        if (topicPage) {
            val siblings = extraTiles(all, topic, if (nested) segName else null)
            com.syed.slate.ui.component.TopicSwitcherSheet(
                "Topics", siblings.map { (n, its) -> com.syed.slate.ui.component.SwitchEntry(n, n, its.size) }, subName ?: segName ?: "",
                onTopic = { n -> switcher = false; onSwitchSegment(if (nested) "$segName$SUB_SEP$n" else n) }, onDismiss = { switcher = false },
            )
        } else {
            val g = content.groups.firstOrNull { it.key == group }
            com.syed.slate.ui.component.TopicSwitcherSheet(
                g?.title ?: "Categories", g?.topics.orEmpty().filter { it.slug != LongForm.PROGRAMMING }.map { com.syed.slate.ui.component.SwitchEntry(it.slug, it.name, it.count) }, topic,
                onTopic = { switcher = false; onSwitchTopic(it) }, onDismiss = { switcher = false },
            )
        }
    }
    val topicQuizzable = topicPage && all.any { inScope(it) && it.isQuizzable }

    // Counts and filters are scoped to the segment page when one is open.
    val inScopeItems = remember(all, segment) { all.filter(inScope) }
    val importantCount = inScopeItems.count { QuizPool.matches(PoolSet.IMPORTANT, flags[it.uid]) }
    val weakCount = inScopeItems.count { QuizPool.matches(PoolSet.WEAK, flags[it.uid]) }
    val visible = remember(inScopeItems, flags, filter, tokens, segment) {
        inScopeItems.filter { item ->
            val f = flags[item.uid]
            when (filter) {
                    ReaderFilter.ALL -> true
                    ReaderFilter.IMPORTANT -> QuizPool.matches(PoolSet.IMPORTANT, f)
                    ReaderFilter.WEAK -> QuizPool.matches(PoolSet.WEAK, f)
                } && (tokens.isEmpty() || SearchText.matches(haystacks.getValue(item.id), tokens))
        }
    }

    // The MCQ lists' "show all answers" switch (shared with the MCQ module), offered when this page lists MCQ cards.
    var showAnswers by remember { mutableStateOf(vm.boolPref(com.syed.slate.ui.component.SHOW_ANSWERS_PREF)) }
    val rows = remember(visible, segment, all, flags) {
        val layout = LongForm.layout(visible)
        buildList {
            if (programs) {
                LongForm.subgroups(visible).forEach { sub ->
                    add(ListRow.Label(sub.name ?: "অন্যান্য", "sub-${sub.name}"))
                    sub.items.forEachIndexed { i, it -> add(ListRow.Card(it, i + 1)) }
                }
            } else if (segment == null) {
                (if (nested) layout.segments.sortedBy { s -> EXTRA_SEGMENTS[topic]?.indexOfFirst { it.first == s.name }?.takeIf { it >= 0 } ?: 99 } else layout.segments).forEach { seg ->
                    val icon = seg.subgroups.firstOrNull()?.items?.firstOrNull()?.data?.optString("segmentIcon")?.takeIf { it.isNotEmpty() }
                    add(ListRow.SegmentCard(seg.name, seg.count, EXTRA_SEGMENTS[topic]?.firstOrNull { it.first == seg.name }?.second ?: icon))
                }
                if (layout.regular.isNotEmpty()) add(ListRow.Label("${layout.regular.size} টি প্রশ্ন", "regular"))
                layout.regular.forEachIndexed { i, it -> add(ListRow.Card(it, i + 1)) }
            } else if (nested && subName == null) {
                // The segment's topics: the fixed list first (shown even while empty), then any other topic.
                val inSeg = all.filter { it.segment == segName }
                val fixed = EXTRA_TOPICS[topic].orEmpty()
                val names = fixed.map { it.first } + inSeg.map { it.subsegment ?: OTHER_TOPIC }.distinct().filter { n -> fixed.none { it.first == n } }
                names.forEach { n ->
                    add(ListRow.SegmentCard(n, inSeg.count { (it.subsegment ?: OTHER_TOPIC) == n }, fixed.firstOrNull { it.first == n }?.second, "$segName$SUB_SEP$n"))
                }
            } else if (nested) {
                // One topic: written answers keep their importance headings (`priority`).
                visible.groupBy { it.data.optString("priority").takeIf { p -> p.isNotEmpty() } }.forEach { (pr, items) ->
                    pr?.let { add(ListRow.Label(it, "pr-$it")) }
                    items.forEachIndexed { i, it -> add(ListRow.Card(it, i + 1)) }
                }
            } else {
                layout.segments.forEach { seg -> seg.subgroups.forEach { sub ->
                    sub.name?.let { add(ListRow.Label(it, "sub-$it")) }
                    sub.items.forEachIndexed { i, it -> add(ListRow.Card(it, i + 1)) }
                } }
            }
        }
    }
    // Only a page that lists MCQ cards (not a folder of topics) offers the toggle.
    val hasMcq = rows.any { it is ListRow.Card && it.item.isQuizzable }

    // Deep link from search: a segmented question is not on the topic page, so go to its segment first;
    // then open the card and scroll to it.
    val list = rememberLazyListState()
    // Deleting (or un-marking, on a filtered list) the card at the top of the screen drops it from the list: stay on the next one.
    com.syed.slate.ui.component.KeepPlaceOnRemoval(list, rows.map { it.lazyKey() })
    val scope = rememberCoroutineScope()
    LaunchedEffect(focus, all) {
        val target = all.firstOrNull { it.uid == focus } ?: return@LaunchedEffect
        val home = target.segment?.let { if (nested) "$it$SUB_SEP${target.subsegment ?: OTHER_TOPIC}" else it }
        if (!programs && home != null && segment != home) { onFocusSegment(home); return@LaunchedEffect }
        if (focus !in open) open = open + focus!!
    }
    LaunchedEffect(focus, rows) {
        val i = rows.indexOfFirst { it is ListRow.Card && it.item.uid == focus }
        if (focus != null && i >= 0) list.scrollToItem(i + 1)
    }

    // QuestionPeek (see QuestionPeekBar): shown while an open card's header has scrolled off but its body is
    // still on screen (the web stops 140px before the card ends so the bar never covers the last lines).
    val density = androidx.compose.ui.platform.LocalDensity.current
    val peek = remember(rows, open) {
        val headerPx = with(density) { 64.dp.toPx() }; val tailPx = with(density) { 140.dp.toPx() }
        derivedStateOf {
            val vis = list.layoutInfo.visibleItemsInfo
            val top = vis.firstOrNull { it.offset < -headerPx && it.offset + it.size > tailPx } ?: return@derivedStateOf null
            (rows.getOrNull(top.index - 1) as? ListRow.Card)?.takeIf { it.item.uid in open || it.item.id in open }?.let { it to top.index }
        }
    }
    val peekState by peek
    // The card whose bar the user hid (✕). Cleared once that card's bar would go away anyway, so it returns next time.
    // The bar opens only from its tab (QuestionPeekTab); scrolling alone shows just the tab. Reset per card.
    var openPeek by remember { mutableStateOf<String?>(null) }
    val peekKey = peekState?.first?.item?.let { it.uid ?: it.id }
    LaunchedEffect(peekKey) { if (peekKey != openPeek) openPeek = null }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            SlateTopBar(
                title = { BarTitle(subName ?: segName ?: name, style = MaterialTheme.typography.titleLarge) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    if (hasMcq) com.syed.slate.ui.component.ShowAnswersButton(showAnswers) {
                        showAnswers = !showAnswers; vm.setBoolPref(com.syed.slate.ui.component.SHOW_ANSWERS_PREF, showAnswers)
                    }
                    if (short) IconButton(onClick = { cover = !cover }) {
                        Icon(if (cover) Icons.Filled.Visibility else Icons.Filled.VisibilityOff, if (cover) "Show answers" else "Cover answers",
                            tint = if (cover) MaterialTheme.colorScheme.primary else androidx.compose.material3.LocalContentColor.current)
                    }
                    if (!programs) com.syed.slate.ui.component.TopicSwitchButton { switcher = true }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            LazyColumn(
                Modifier.fillMaxSize(), state = list,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    com.syed.slate.ui.component.SlateSearchField(query, { query = it }, "Search in this topic")
                    // সব / Important / Weak as the app's dropdown (like Study), not a chip row.
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            com.syed.slate.ui.component.SlateDropdown(
                                listOf(
                                    com.syed.slate.ui.component.DropOption(ReaderFilter.ALL, ReaderFilter.ALL.label, inScopeItems.size),
                                    com.syed.slate.ui.component.DropOption(ReaderFilter.IMPORTANT, ReaderFilter.IMPORTANT.label, importantCount),
                                    com.syed.slate.ui.component.DropOption(ReaderFilter.WEAK, ReaderFilter.WEAK.label, weakCount),
                                ), filter, { filter = it },
                            )
                        }
                        // Exam over this list, this topic preselected.
                        if (topicQuizzable) androidx.compose.material3.OutlinedButton(
                            onClick = { onExam(if (nested) segName else null, subName ?: segName) },
                            shape = MaterialTheme.shapes.medium,
                        ) {
                            Icon(Icons.Filled.Timer, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Exam")
                        }
                    }
                }
            }
            // A list of groups (GK) or of a BB AD segment's topics: Exam / Important across all of them, like a
            // module home's tiles.
            val savedLevel = if (nested) segment != null && subName == null else segment == null && all.any { it.isQuizzable && it.segment != null }
            if (savedLevel) item(key = "saved-tiles") {
                val scoped = all.filter { !nested || it.segment == segName }
                val imp = scoped.filter { flags[it.uid]?.important == true }
                val weakN = imp.count { flags[it.uid]?.weak == true }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Exam over this list's MCQs only (GK groups, BB AD MCQ topics) — not on a written list.
                    if (scoped.any { it.isQuizzable }) SavedTile(Icons.Filled.Timer, "Exam", null, MaterialTheme.colorScheme.primary, Modifier.weight(1f), value = "Start") { onExam(if (nested) segName else null, null) }
                    SavedTile(Icons.Filled.Bookmark, if (weakN > 0) "Important · $weakN weak" else "Important", imp.size, p.imp, Modifier.weight(1f)) { onSaved(PoolSet.IMPORTANT, segName) }
                }
            }
            if (rows.isEmpty()) item {
                Text(
                    when {
                        filter == ReaderFilter.IMPORTANT -> "কোনো Important প্রশ্ন নেই।"
                        filter == ReaderFilter.WEAK -> "কোনো Weak প্রশ্ন নেই।"
                        tokens.isNotEmpty() -> "কিছু পাওয়া যায়নি।"
                        else -> "এই topic-এ এখনো কোনো প্রশ্ন নেই।"
                    },
                    Modifier.padding(24.dp), style = MaterialTheme.typography.bodyLarge,
                )
            }
            items(rows, key = { r -> r.lazyKey() }) { r ->
                when (r) {
                    // A segment: the card look of the topic rows, with a tinted folder coin to mark it as a group.
                    is ListRow.SegmentCard -> Row(
                        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(p.surface)
                            .border(1.dp, p.outline, MaterialTheme.shapes.large).clickable { onSegment(r.key) }.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(Modifier.size(38.dp).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.primary.copy(alpha = .14f)), contentAlignment = Alignment.Center) {
                            Icon(segmentIcon(r.icon), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                        }
                        Text(r.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Text("${r.count}", style = MaterialTheme.typography.labelLarge, color = p.text3)
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = p.text3)
                    }
                    is ListRow.Label -> Text(r.text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
                    // An MCQ-type Extra item (GK: options + correct_answer): the MCQ module's study card, so it is
                    // answered by tapping an option, with Important / Weak / Note / Delete as in MCQ.
                    is ListRow.Card -> if (r.item.isQuizzable) StudyCard(
                        module = id, item = r.item, flag = flags[r.item.uid] ?: Flag(), progress = m.progress,
                        number = r.number, highlighted = r.item.uid == focus, showAnswer = showAnswers,
                    ) else LongCard(
                        item = r.item, number = r.number, open = r.item.uid in open || r.item.id in open,
                        flag = flags[r.item.uid] ?: Flag(), progress = m.progress,
                        onToggle = {
                            val key = r.item.uid ?: r.item.id
                            open = if (key in open) open - key else open + key
                        },
                        focused = r.item.uid == focus,
                        cover = cover,
                    )
                }
            }
            // Written GK / Financial: previous / next topic at the foot (web parity: StudyMode's TopicPager).
            if (short && content != null) item(key = "topic-pager") {
                val ts = content.groups.firstOrNull { it.key == group }?.topics.orEmpty()
                val at = ts.indexOfFirst { it.slug == topic }
                com.syed.slate.ui.component.TopicPager(
                    ts.getOrNull(at - 1)?.let { it.slug to it.name }, ts.getOrNull(at + 1)?.let { it.slug to it.name }, onSwitchTopic,
                )
            }
        }
            com.syed.slate.ui.reader.QuestionPeekTab(
                visible = peekKey != null && peekState?.first?.item?.question != null && peekKey != openPeek,
                onOpen = { openPeek = peekKey },
                modifier = Modifier.align(Alignment.TopEnd),
            )
            QuestionPeekBar(
                question = peekState?.first?.item?.question?.takeIf { peekKey != null && peekKey == openPeek }, number = peekState?.first?.number,
                onHide = { openPeek = null },
                onJump = { peekState?.second?.let { i -> scope.launch { list.animateScrollToItem(i) } } },
                modifier = Modifier.align(Alignment.TopCenter),
                // The open card's own flag bar, so it is reachable mid-answer (it also sits at the card's end).
                actions = peekState?.first?.item?.let { item -> item.uid?.let { uid -> { com.syed.slate.ui.reader.LongFlagBar(item, flags[uid] ?: Flag(), uid, m.progress) } } },
            )
        }
    }
}

private fun ListRow.lazyKey(): Any = when (this) { is ListRow.SegmentCard -> "seg-$key"; is ListRow.Label -> "label-$key"; is ListRow.Card -> item.id }

/** A segment's coin icon: the payload's `segmentIcon` (the web's lucide name) mapped to Material, else a folder. */
private fun segmentIcon(name: String?) = when (name) {
    "TrendingUp" -> Icons.AutoMirrored.Filled.TrendingUp
    "Vote" -> Icons.Filled.HowToVote
    "Factory" -> Icons.Filled.Factory
    "Smartphone" -> Icons.Filled.Smartphone
    "BrainCircuit" -> Icons.Filled.Psychology
    "Rocket" -> Icons.Filled.RocketLaunch
    "Globe" -> Icons.Filled.Public
    "Handshake" -> Icons.Filled.Handshake
    "Trophy" -> Icons.Filled.EmojiEvents
    "CalendarDays" -> Icons.Filled.CalendarMonth
    "ListChecks" -> Icons.Filled.Checklist
    "PenLine" -> Icons.Filled.EditNote
    "Code" -> Icons.Filled.Code
    "Landmark" -> Icons.Filled.AccountBalance
    "CreditCard" -> Icons.Filled.CreditCard
    "Coins" -> Icons.Filled.MonetizationOn
    "ShieldCheck" -> Icons.Filled.Security
    "Database" -> Icons.Filled.Storage
    "Server" -> Icons.Filled.Dns
    "Network" -> Icons.Filled.Hub
    "Lock" -> Icons.Filled.Lock
    "Layers" -> Icons.Filled.Layers
    else -> Icons.Filled.Folder
}

internal const val SUB_SEP = " › "
internal const val OTHER_TOPIC = "অন্যান্য"

/**
 * Fixed tile order for Extra categories browsed by sub-group — mirrors the web's src/data/extra/layout.js. Names match
 * the payload's `segment` / `subsegment`; a listed topic shows even before it has questions. Icons are lucide names.
 */
private val EXTRA_SEGMENTS = mapOf("bb_ad" to listOf("MCQ" to "ListChecks", "Written" to "PenLine"))
internal val EXTRA_TOPICS = mapOf(
    "bb_ad" to listOf(
        "Client Server Architecture & Web Programming" to "Server", "Secure Programming" to "ShieldCheck",
        "Internet & Web Technology" to "Globe", "Emerging Technologies" to "Rocket", "Fintech" to "Landmark",
        "Payment Systems" to "CreditCard", "Big Data" to "Database", "Data Security" to "Lock", "CBDC" to "Coins",
        "Virtualization" to "Layers",
    ),
)

/**
 * The tiles of one Extra MCQ list level, each with its items: a flat category's groups (GK, by `segment`), or — when
 * [segment] is given — that segment's topics (BB AD, by `subsegment`, the fixed order first). Shared by the topic
 * switcher and the Extra exam, so both list the same topics in the same order as the list page.
 */
internal fun extraTiles(all: List<Item>, topic: String, segment: String?): List<Pair<String, List<Item>>> =
    if (segment == null) {
        LongForm.layout(all).segments.map { seg -> seg.name to all.filter { it.segment == seg.name } }
    } else {
        val inSeg = all.filter { it.segment == segment }
        val fixed = EXTRA_TOPICS[topic].orEmpty().map { it.first }
        val names = fixed + inSeg.map { it.subsegment ?: OTHER_TOPIC }.distinct().filter { it !in fixed }
        names.map { n -> n to inSeg.filter { (it.subsegment ?: OTHER_TOPIC) == n } }
    }
