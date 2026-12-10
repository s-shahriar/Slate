package com.syed.slate.ui.component

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable

/** Pref key of the MCQ lists' "show all answers" mode, shared by every list so it is one switch app-wide. */
const val SHOW_ANSWERS_PREF = "mcq-show-answers"

/** Top-bar toggle for an MCQ list: on marks every card's correct option without a tap. */
@Composable
fun ShowAnswersButton(on: Boolean, onToggle: () -> Unit) {
    IconButton(onClick = onToggle) {
        Icon(
            if (on) Icons.Filled.TaskAlt else Icons.Outlined.TaskAlt,
            if (on) "Hide all answers" else "Show all answers",
            tint = if (on) MaterialTheme.colorScheme.primary else LocalContentColor.current,
        )
    }
}
