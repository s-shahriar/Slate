package com.syed.slate.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.syed.slate.backend.ModuleId
import com.syed.slate.content.ContentState
import com.syed.slate.content.Item
import com.syed.slate.content.LongForm
import com.syed.slate.content.ModuleContent
import com.syed.slate.content.answer
import com.syed.slate.progress.Flag
import com.syed.slate.ui.SlateViewModel
import com.syed.slate.ui.component.BarTitle
import com.syed.slate.ui.component.SlateTopBar
import com.syed.slate.ui.reader.BodyPart
import com.syed.slate.ui.reader.LangToggle
import com.syed.slate.ui.reader.LongFlagBar
import com.syed.slate.ui.reader.QuestionTextBlocks
import com.syed.slate.ui.reader.WrittenBody
import com.syed.slate.ui.theme.LocalPalette
import com.syed.slate.ui.theme.isDark

/** One program of Practice » Programming » Codes: its group, short title and number in the whole list. */
class Program(val item: Item, val group: String, val n: Int) {
    val title get() = item.question.substringBefore(':')
    /** Colour of its group, as on the web (ProgrammingMode.jsx LEVEL). */
    val level get() = when (group) { "Notes", "Number" -> "easy"; "Matrix", "File" -> "hard"; else -> "medium" }
}

/** Every program, grouped as the web lists them: Notes first, then each group where its first program stands. */
fun programsOf(content: ModuleContent?): List<Program> =
    LongForm.subgroups(content?.items("written", LongForm.PROGRAMMING).orEmpty().filter { it.uid != null })
        .flatMap { g -> g.items.map { it to (g.name ?: "Others") } }.mapIndexed { i, (it, g) -> Program(it, g, i + 1) }

/** ICT » Practice » Programming » Codes » one program: the question, then Code / Dry run / mistakes as tabs, with C | Java beside them. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgramScreen(vm: SlateViewModel, uid: String, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val m = vm.module(ModuleId.ICT)
    val state by m.content.state.collectAsState()
    val flags by m.progress.flags.collectAsState()
    val content = (state as? ContentState.Ready)?.content
    val all = remember(content) { programsOf(content) }
    val i = all.indexOfFirst { it.item.uid == uid }
    if (i < 0) { NotDownloaded("Codes", onBack); return }
    val program = all[i]
    val p = LocalPalette.current
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            SlateTopBar(
                title = { BarTitle("Program %02d / %d".format(program.n, all.size), style = MaterialTheme.typography.titleLarge) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    IconButton(onClick = { onOpen(all[i - 1].item.uid!!) }, enabled = i > 0) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous program") }
                    IconButton(onClick = { onOpen(all[i + 1].item.uid!!) }, enabled = i < all.size - 1) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next program") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = if (p.isDark) p.bg else p.surface),
            )
        },
    ) { pad ->
        val a = program.item.answer
        val variants = a?.optJSONArray("variants")
        val parts = buildList {
            add(BodyPart.MAIN to "Code")
            if (a?.has("table") == true) add(BodyPart.TABLE to if ("dry run" in program.item.question.lowercase()) "Dry run" else "Table")
            if (a != null && (a.has("mistakes") || a.has("langDiff") || (0 until (variants?.length() ?: 0)).any { variants!!.getJSONObject(it).has("mistakes") })) add(BodyPart.EXTRA to "ভুল ও পার্থক্য")
        }
        var part by rememberSaveable(uid) { mutableStateOf(BodyPart.MAIN) }
        key(uid) {
            Column(
                Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(program.group, style = MaterialTheme.typography.labelLarge, color = sqlLevelColor(program.level))
                Text(program.title, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold))
                Column(
                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(p.surface).border(1.dp, p.outline, MaterialTheme.shapes.large).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("QUESTION", style = MaterialTheme.typography.labelSmall, color = p.text3)
                    QuestionTextBlocks(program.item.question, uid = uid)
                    LongFlagBar(program.item, flags[uid] ?: Flag(), uid, m.progress)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        Modifier.weight(1f).clip(MaterialTheme.shapes.medium).background(p.elevated).border(1.dp, p.outline, MaterialTheme.shapes.medium).padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        parts.forEach { (id, label) ->
                            val on = id == part
                            Box(
                                Modifier.weight(if (id == BodyPart.EXTRA) 1.5f else 1f).clip(MaterialTheme.shapes.small)
                                    .background(if (on) MaterialTheme.colorScheme.primary else Color.Transparent).clickable { part = id }.padding(vertical = 9.dp),
                                contentAlignment = Alignment.Center,
                            ) { Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (on) MaterialTheme.colorScheme.onPrimary else p.text2) }
                        }
                    }
                    if ((variants?.length() ?: 0) > 0) LangToggle()
                }
                if (a != null) Column(
                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(p.surface).border(1.dp, p.outline, MaterialTheme.shapes.large).padding(14.dp),
                ) { WrittenBody(a, uid = uid, animation = com.syed.slate.ui.web.rememberAnimation(program.item), part = part) }
            }
        }
    }
}
