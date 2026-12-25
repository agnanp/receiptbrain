package com.example.receiptbrain.ui.ask

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.receiptbrain.data.ai.EngineStatus

private val QUICK_QUESTIONS = listOf(
    "How much did I spend on Food & Drink?",
    "Summarize my spending by category",
    "What did I spend on Groceries?"
)

@Composable
fun AskExpensesScreen(
    uiState: AskUiState,
    availableMonths: List<String>,
    engineStatus: EngineStatus,
    useSimulated: Boolean,
    onQuestionChange: (String) -> Unit,
    onSelectMonth: (String?) -> Unit,
    onAskClick: (String?) -> Unit,
    onStopClick: () -> Unit,
    headerContent: @Composable () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showContext by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .testTag("ask_screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        headerContent()

        Text(
            text = "Ask Your Local Expenses",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Questions run 100% offline against compact CSV summaries from your local Room ledger.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (availableMonths.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = uiState.selectedMonth == null,
                        onClick = { onSelectMonth(null) },
                        label = { Text("All Months") }
                    )
                }
                items(availableMonths) { month ->
                    FilterChip(
                        selected = uiState.selectedMonth == month,
                        onClick = { onSelectMonth(month) },
                        label = { Text(month) }
                    )
                }
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(QUICK_QUESTIONS) { prompt ->
                AssistChip(
                    onClick = { onAskClick(prompt) },
                    label = { Text(prompt) }
                )
            }
        }

        OutlinedTextField(
            value = uiState.question,
            onValueChange = onQuestionChange,
            label = { Text("Ask a question about your spending…") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ask_question_input")
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (uiState.isStreaming) {
                Button(
                    onClick = onStopClick,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ask_stop_button")
                ) {
                    Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Stop Generating")
                }
            } else {
                Button(
                    onClick = { onAskClick(null) },
                    enabled = uiState.question.isNotBlank() && (engineStatus is EngineStatus.Ready || useSimulated),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ask_submit_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Ask Offline")
                }
            }
        }

        if (uiState.errorMessage != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
            ) {
                Text(
                    text = uiState.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        if (uiState.answer.isNotEmpty() || uiState.isStreaming) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ask_answer_card"),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "ReceiptBrain Answer",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (uiState.isStreaming) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp
                            )
                        } else if (uiState.wasCancelled) {
                            Text(
                                text = "(stopped)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = uiState.answer.ifEmpty { "Thinking locally…" },
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.testTag("ask_answer_text")
                    )
                }
            }
        }

        if (uiState.lastContextCsv.isNotBlank()) {
            TextButton(onClick = { showContext = !showContext }) {
                Text(if (showContext) "Hide Grounding Context (CSV)" else "Inspect Grounding Context (CSV)")
            }
            if (showContext) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Text(
                        text = uiState.lastContextCsv,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }
    }
}
