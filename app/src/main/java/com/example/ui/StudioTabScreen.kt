package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CurrencyRupee
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeveloperMode
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.AppBlueprint
import com.example.model.FinanceEntry
import com.example.model.FinanceEntryType
import com.example.model.UiState
import com.example.viewmodel.SaarthiViewModel

@Composable
fun StudioTabScreen(viewModel: SaarthiViewModel) {
    val financeState by viewModel.financeState.collectAsStateWithLifecycle()
    val blueprintsState by viewModel.blueprintsState.collectAsStateWithLifecycle()
    val isGeneratingBlueprint by viewModel.isGeneratingBlueprint.collectAsStateWithLifecycle()
    val moneyAdvice by viewModel.moneyAdvice.collectAsStateWithLifecycle()
    val isAnalyzingMoney by viewModel.isAnalyzingMoney.collectAsStateWithLifecycle()

    var sectionIndex by remember { mutableIntStateOf(0) } // 0 = Money Mentor, 1 = App Builder

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(
                text = "A-to-Z Builder & Money Hub",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "पैसे की बचत/कमाई का प्लान बनाएं और अपने नए ऐप्स का ब्लूप्रिंट तैयार करें",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = sectionIndex == 0,
                    onClick = { sectionIndex = 0 },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    modifier = Modifier.testTag("studio_tab_money")
                ) {
                    Text("Money Coach")
                }
                SegmentedButton(
                    selected = sectionIndex == 1,
                    onClick = { sectionIndex = 1 },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    modifier = Modifier.testTag("studio_tab_apps")
                ) {
                    Text("App Builder")
                }
            }
        }

        if (sectionIndex == 0) {
            MoneyHubContent(
                financeState = financeState,
                moneyAdvice = moneyAdvice,
                isAnalyzingMoney = isAnalyzingMoney,
                onAddEntry = { title, amount, type -> viewModel.addFinanceEntry(title, amount, type) },
                onDeleteEntry = { id -> viewModel.deleteFinanceEntry(id) },
                onAnalyzeMoney = { question -> viewModel.analyzeMoney(question) }
            )
        } else {
            AppBuilderHubContent(
                blueprintsState = blueprintsState,
                isGenerating = isGeneratingBlueprint,
                onGenerateBlueprint = { idea -> viewModel.generateAndSaveBlueprint(idea) },
                onDeleteBlueprint = { id -> viewModel.deleteBlueprint(id) }
            )
        }
    }
}

@Composable
private fun MoneyHubContent(
    financeState: UiState<List<FinanceEntry>>,
    moneyAdvice: String?,
    isAnalyzingMoney: Boolean,
    onAddEntry: (String, Long, FinanceEntryType) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onAnalyzeMoney: (String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var entryType by remember { mutableStateOf(FinanceEntryType.EXPENSE) }
    var question by remember { mutableStateOf("") }

    val entries = (financeState as? UiState.Success)?.data.orEmpty()
    val totalIncome = entries.filter { it.entryType == FinanceEntryType.INCOME.name }.sumOf { it.amountInr }
    val totalExpense = entries.filter { it.entryType == FinanceEntryType.EXPENSE.name }.sumOf { it.amountInr }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(20.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Income", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("₹$totalIncome", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.tertiary)
                    }
                    Column {
                        Text("Expenses", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("₹$totalExpense", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.error)
                    }
                    Column {
                        Text("Balance", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("₹${totalIncome - totalExpense}", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Log Income / Expense / Saving Goal", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Item (e.g. Chai, Freelance, Rent)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("finance_title_input")
                    )
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it.filter { c -> c.isDigit() } },
                        label = { Text("Amount (₹)") },
                        leadingIcon = { Icon(Icons.Rounded.CurrencyRupee, contentDescription = null) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("finance_amount_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FinanceEntryType.entries.forEach { t ->
                            FilterChip(
                                selected = t == entryType,
                                onClick = { entryType = t },
                                label = { Text(t.label) }
                            )
                        }
                    }
                    Button(
                        onClick = {
                            val amt = amountText.toLongOrNull() ?: 0L
                            onAddEntry(title, amt, entryType)
                            title = ""
                            amountText = ""
                        },
                        enabled = title.isNotBlank() && amountText.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("finance_add_btn")
                    ) {
                        Text("Save Entry")
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Ask Saarthi Money Mentor",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    OutlinedTextField(
                        value = question,
                        onValueChange = { question = it },
                        placeholder = { Text("e.g. Mere kharche kam kaise hon aur side income kaise badhaun?") },
                        modifier = Modifier.fillMaxWidth().testTag("money_question_input")
                    )
                    Button(
                        onClick = { onAnalyzeMoney(question) },
                        enabled = !isAnalyzingMoney,
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("money_analyze_btn")
                    ) {
                        if (isAnalyzingMoney) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Analyzing...")
                        } else {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Get Savings & Income Plan")
                        }
                    }
                    if (!moneyAdvice.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            Text(
                                text = moneyAdvice,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }
        }

        items(entries, key = { it.id }) { entry ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = entry.title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "${FinanceEntryType.fromRaw(entry.entryType).label} • ₹${entry.amountInr}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    IconButton(onClick = { onDeleteEntry(entry.id) }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete entry")
                    }
                }
            }
        }
    }
}

@Composable
private fun AppBuilderHubContent(
    blueprintsState: UiState<List<AppBlueprint>>,
    isGenerating: Boolean,
    onGenerateBlueprint: (String) -> Unit,
    onDeleteBlueprint: (String) -> Unit
) {
    var ideaInput by remember { mutableStateOf("") }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.DeveloperMode, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        Text("Create New App Blueprint (A-to-Z)", style = MaterialTheme.typography.titleMedium)
                    }
                    OutlinedTextField(
                        value = ideaInput,
                        onValueChange = { ideaInput = it },
                        placeholder = { Text("Describe the app you want (e.g. Dukaan billing + WhatsApp reminder APK)...") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("blueprint_idea_input")
                    )
                    Button(
                        onClick = {
                            val prompt = ideaInput
                            ideaInput = ""
                            onGenerateBlueprint(prompt)
                        },
                        enabled = !isGenerating && ideaInput.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("generate_blueprint_btn")
                    ) {
                        if (isGenerating) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Designing App...")
                        } else {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Build App Blueprint")
                        }
                    }
                }
            }
        }

        when (blueprintsState) {
            is UiState.Loading -> item {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> item {
                Text(blueprintsState.message, color = MaterialTheme.colorScheme.error)
            }
            is UiState.Success -> {
                if (blueprintsState.data.isEmpty()) {
                    item {
                        Text(
                            text = "No app blueprints yet. Describe any app above and Saarthi will architect the features, tech stack, and APK launch steps.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(blueprintsState.data, key = { it.id }) { bp ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = bp.appName,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    IconButton(onClick = { onDeleteBlueprint(bp.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete blueprint")
                                    }
                                }
                                Text(text = bp.summary, style = MaterialTheme.typography.bodyMedium)
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "Features",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                Text(text = bp.featuresText, style = MaterialTheme.typography.bodyMedium)
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "Android & APK Plan",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                                Text(
                                    text = bp.techPlan,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
