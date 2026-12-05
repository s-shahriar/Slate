package com.syed.slate.ui.screen

import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Visibility
import com.syed.slate.ui.component.SlateDropdown
import com.syed.slate.ui.component.DropOption
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.syed.slate.ui.component.HandMirror
import com.syed.slate.ui.component.BarTitle
import com.syed.slate.ui.component.SlateTopBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.syed.slate.backend.ModuleId
import com.syed.slate.content.ContentState
import com.syed.slate.content.Item
import com.syed.slate.content.LongForm
import com.syed.slate.ui.reader.LongCard
import com.syed.slate.content.PoolSet
import com.syed.slate.content.QuizPool
import com.syed.slate.content.segment
import com.syed.slate.content.subsegment
import com.syed.slate.progress.Flag
import com.syed.slate.progress.FlagRules
import com.syed.slate.ui.SlateViewModel
import com.syed.slate.ui.component.Pager
import com.syed.slate.ui.quiz.StudyCard
import kotlinx.coroutines.launch

private const val PAGE = 20

/**
 * Everything you have marked Nailed or Important in one section ([group] = "all" for the whole module), grouped
 * by topic chips. Important also has an "only Weak" switch.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedScreen(
    vm: SlateViewModel, id: ModuleId, kind: PoolSet, group: String, onBack: () -> Unit,
    onlyTopic: String? = null, onlySegment: String? = null,
) {
    val m = vm.module(id)
    val state by m.content.state.collectAsState()
    val flags by m.progress.flags.collectAsState()
    val content = (state as? ContentState.Ready)?.content
    var topic by rememberSaveable { mutableStateOf<String?>(null) } // group/slug
    var weakOnly by rememberSaveable { mutableStateOf(false) }
    var page by rememberSaveable { mutableIntStateOf(0) }
    var confirmClear by remember { mutableStateOf(false) }
    val list = rememberLazyListState()
    val uiScope = rememberCoroutineScope()
    var openCards by rememberSaveable { mutableStateOf(listOf<String>()) }
    // Eye (cover mode) when the list holds short-answer questions (Written » GK / Financial), like the reader.
    var cover by rememberSaveable { mutableStateOf(false) }

    val scope = remember(content, group) {
        content?.groups?.filter { group == "all" || it.key == group }.orEmpty()
    }
    val topicNames = remember(scope) { scope.flatMap { it.topics }.associate { it.key to it.name } }
    // One Extra category's list level (GK's groups, or a BB AD segment's topics): chips are its groups, not categories.
    fun keyOf(it: Item): String = if (onlyTopic == null) "${it.group}/${it.topic}"
        else (if (onlySegment != null) it.subsegment else it.segment) ?: "অন্যান্য"
    fun nameOf(key: String): String = topicNames[key] ?: key.replace(Regex("^[০-৯0-9]+\\.\\s*"), "")
    val set = if (kind == PoolSet.IMPORTANT && weakOnly) PoolSet.WEAK else kind
    val saved: List<Item> = remember(content, scope, flags, set) {
        scope.flatMap { g -> g.topics.flatMap { content!!.items(g.key, it.slug) } }
            .filter { (it.isQuizzable || LongForm.isLongForm(it)) && QuizPool.matches(set, it.uid?.let(flags::get)) }
            .filter { onlyTopic == null || (it.topic == onlyTopic && (onlySegment == null || it.segment == onlySegment)) }
    }
    val perTopic = remember(saved) { saved.groupingBy { keyOf(it) }.eachCount() }
    val shownItems = remember(saved, topic) { if (topic == null) saved else saved.filter { keyOf(it) == topic } }
    // Nailing / un-marking the card at the top of the screen drops it from this list: stay on the next one.
    com.syed.slate.ui.component.KeepPlaceOnRemoval(list, shownItems.map { it.id })
    val pages = maxOf(1, (shownItems.size + PAGE - 1) / PAGE)
    val title = if (kind == PoolSet.NAILED) "Nailed It" else "Important"

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            SlateTopBar(
                title = { BarTitle(listOfNotNull(title, onlySegment).joinToString(" — ") + " · ${saved.size}", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    if (saved.any { it.group in LongForm.shortAnswer }) IconButton(onClick = { cover = !cover }) {
                        Icon(if (cover) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                            if (cover) "Show answers" else "Cover answers",
                            tint = if (cover) MaterialTheme.colorScheme.primary else androidx.compose.material3.LocalContentColor.current)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad), state = list, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SlateDropdown(
                    listOf(DropOption<String?>(null, "All topics", saved.size)) + perTopic.entries.map { (key, n) -> DropOption<String?>(key, nameOf(key), n) },
                    topic, { topic = it; page = 0 },
                )
            }
            if (kind == PoolSet.IMPORTANT) item {
                // SpaceBetween is symmetric, so the mirror swaps the switch and the destructive button to opposite edges.
                HandMirror {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Switch(weakOnly, { weakOnly = it; page = 0 }); Text("Only Weak")
                        }
                        if (topic != null) TextButton(onClick = { confirmClear = true }) { Text("Remove all") }
                    }
                }
            }
            // Nailed has the same per-topic clear-out as Important (the web's "Un-nail all").
            // On "All topics" too (the view the list opens on), un-nailing everything shown in this section.
            if (kind == PoolSet.NAILED && shownItems.isNotEmpty()) item {
                HandMirror {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { confirmClear = true }) { Text("Un-nail all") }
                    }
                }
            }
            if (shownItems.isEmpty()) item { Text("Nothing here yet.", Modifier.padding(24.dp), style = MaterialTheme.typography.bodyLarge) }
            val first = page.coerceAtMost(pages - 1) * PAGE
            itemsIndexed(shownItems.drop(first).take(PAGE), key = { _, item -> item.id }) { i, item ->
                val label = nameOf(keyOf(item))
                // An Extra MCQ (BB AD IT Prep › MCQ / GK) is drawn as an MCQ card with its options, like the web's
                // ExtraSavedScreen; only a real long-form item (no options) gets the collapsible long card.
                if (LongForm.isLongForm(item) && !item.isQuizzable) {
                    val key = item.uid ?: item.id
                    LongCard(item, null, key in openCards, item.uid?.let(flags::get) ?: Flag(), m.progress,
                        onToggle = { openCards = if (key in openCards) openCards - key else openCards + key }, topicLabel = label, cover = cover)
                } else {
                    StudyCard(id, item, item.uid?.let(flags::get) ?: Flag(), m.progress, topicLabel = label, number = first + i + 1)
                }
            }
            item { Pager(page.coerceAtMost(pages - 1), pages) { page = it; uiScope.launch { list.scrollToItem(0) } } }
        }
    }

    if (confirmClear) {
        val clearing = shownItems
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(if (kind == PoolSet.NAILED) "Un-nail all ${clearing.size}?" else "Remove all ${clearing.size} from Important?") },
            text = {
                Text(if (kind == PoolSet.NAILED) "They go back into the topic's সব list; only the Nailed mark is removed."
                else "They stay in the topic; only the Important and Weak marks are removed.")
            },
            confirmButton = { com.syed.slate.ui.component.HandDialogButtons(dismiss = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } }, confirm = {
                Button(onClick = {
                    clearing.forEach { item ->
                        item.uid?.let { uid -> m.progress.update(uid) { f -> if (kind == PoolSet.NAILED) f.copy(nailed = false) else f.copy(important = false, weak = false) } }
                    }
                    confirmClear = false
                }) { Text(if (kind == PoolSet.NAILED) "Un-nail" else "Remove") }
            }) },
            dismissButton = {},
        )
    }
}
