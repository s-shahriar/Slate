package com.syed.slate.ui.quiz

import com.syed.slate.ui.component.categoryEditable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.syed.slate.ui.component.Motion
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.syed.slate.backend.ModuleId
import com.syed.slate.content.Item
import com.syed.slate.content.correctAnswer
import com.syed.slate.content.explanation
import com.syed.slate.content.optionList
import com.syed.slate.progress.Flag
import com.syed.slate.progress.ProgressRepository
import com.syed.slate.ui.theme.LocalPalette
import com.syed.slate.ui.theme.Mono

/**
 * A question to read through: tap an option to see the answer. A wrong pick opens the explanation; a right one
 * keeps it folded away until asked for.
 */
@Composable
fun StudyCard(
    module: ModuleId,
    item: Item,
    flag: Flag,
    progress: ProgressRepository,
    modifier: Modifier = Modifier,
    topicLabel: String? = null,
    highlighted: Boolean = false,
    number: Int? = null,
    /** Owner-only, LiveMCQ-only: opens the per-card topic / sub-topic fix (the web's QuestionEditButton). */
    onLiveMcqEdit: ((Item) -> Unit)? = null,
    /** The list's "show all answers" mode: the correct option is marked without a pick; the explanation stays folded. */
    showAnswer: Boolean = false,
) {
    val p = LocalPalette.current
    var selected by rememberSaveable(item.id) { mutableStateOf<String?>(null) }
    var explOpen by rememberSaveable(item.id) { mutableStateOf(false) }
    val correct = item.correctAnswer
    val revealed = selected != null || showAnswer
    // Hiding first brings the question back into view, then folds the answer away below it. Folding a tall
    // explanation while scrolled past it used to drop the reader onto question N+1 or N+2.
    val questionTop = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    val hide: () -> Unit = {
        scope.launch {
            questionTop.bringIntoView()
            selected = null; explOpen = false
        }
    }

    Column(
        modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(p.surface)
            .border(BorderStroke(if (highlighted) 2.dp else 0.dp, if (highlighted) MaterialTheme.colorScheme.primary else p.surface), MaterialTheme.shapes.medium)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        topicLabel?.let {
            Text(it, Modifier.clip(MaterialTheme.shapes.small).background(p.primaryContainer).padding(horizontal = 10.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelMedium, color = p.onPrimaryContainer)
        }
        Column(Modifier.bringIntoViewRequester(questionTop), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            number?.let { n ->
                Text("Q$n", style = MaterialTheme.typography.labelMedium.copy(fontFamily = Mono), color = MaterialTheme.colorScheme.primary)
            }
            QuestionBody(module, item)
        }
        item.optionList().forEach { (letter, text) ->
            val state = when {
                !revealed -> OptState.IDLE
                letter == correct -> OptState.CORRECT
                letter == selected -> OptState.WRONG
                else -> OptState.DIM
            }
            OptionRow(module, letter, text, state, enabled = !revealed) {
                selected = letter
                explOpen = letter != correct
            }
        }
        val expl = item.explanation
        // The explanation opens and folds in place; its header carries a second লুকাও, so a long one can be closed
        // without scrolling to its end.
        AnimatedVisibility(revealed && expl != null && explOpen, enter = Motion.expand, exit = Motion.collapse) {
            ExplanationBox(module, expl.orEmpty(), selected == correct, uid = item.uid, headerEnd = {
                TextButton(onClick = hide, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp), modifier = Modifier.height(30.dp)) { Text("লুকাও") }
            })
        }
        if (revealed) {
            // One toggle at a time: "show" while the explanation is folded, "hide" once it is open (hide also
            // clears the pick, as the web's Hide does). Cards without an explanation only offer hide.
            // On the thumb's side, in line with the action buttons below it (mirrors with the hand setting).
            com.syed.slate.ui.component.HandMirror {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    if (expl != null && !explOpen) TextButton(onClick = { explOpen = true }) { Text("ব্যাখ্যা দেখাও") }
                    // In show-all mode the answer itself stays; লুকাও only folds an open explanation.
                    else if (!showAnswer || explOpen) TextButton(onClick = hide) { Text("লুকাও") }
                }
            }
        }
        item.uid?.let { uid ->
            // LiveMCQ: topic / sub-topic; ICT MCQ: category (owner only, see CategoryEdit).
            val catEdit = com.syed.slate.ui.component.LocalCategoryEdit.current?.takeIf { item.categoryEditable() }
            FlagBar(
                flag, uid, progress, itemId = item.id,
                onTopicEdit = onLiveMcqEdit?.let { edit -> { edit(item) } } ?: catEdit?.let { edit -> { edit(item) } },
                topicLabel = if (onLiveMcqEdit != null) "Topic" else "Category",
            )
        }
    }
}
