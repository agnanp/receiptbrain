package com.example.receiptbrain.ui.navigation

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.QuestionAnswer
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.receiptbrain.BuildConfig
import com.example.receiptbrain.ReceiptBrainApplication
import com.example.receiptbrain.ui.ask.AskExpensesScreen
import com.example.receiptbrain.ui.ask.AskViewModel
import com.example.receiptbrain.ui.common.ModelSetupCard
import com.example.receiptbrain.ui.common.ModelStatusChip
import com.example.receiptbrain.ui.ledger.ExpenseListScreen
import com.example.receiptbrain.ui.ledger.LedgerViewModel
import com.example.receiptbrain.ui.ledger.ReceiptDetailScreen
import com.example.receiptbrain.ui.scan.ReviewReceiptSheet
import com.example.receiptbrain.ui.scan.ScanScreen
import com.example.receiptbrain.ui.scan.ScanViewModel
import kotlinx.coroutines.launch

enum class ReceiptBrainTab(
    val label: String,
    val icon: ImageVector,
    val testTag: String
) {
    LEDGER("Ledger", Icons.Default.ReceiptLong, "nav_tab_ledger"),
    SCAN("Scan", Icons.Default.DocumentScanner, "nav_tab_scan"),
    ASK("Ask", Icons.Default.QuestionAnswer, "nav_tab_ask")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiptBrainApp(
    app: ReceiptBrainApplication,
    forceSimulatedFromIntent: Boolean = false
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val ledgerViewModel: LedgerViewModel = viewModel(
        factory = LedgerViewModel.Factory(app.repository)
    )
    val scanViewModel: ScanViewModel = viewModel(
        factory = ScanViewModel.Factory(
            inferenceGateway = app.inferenceGateway,
            imagePreprocessor = app.imagePreprocessor,
            repository = app.repository
        )
    )
    val askViewModel: AskViewModel = viewModel(
        factory = AskViewModel.Factory(
            repository = app.repository,
            inferenceGateway = app.inferenceGateway
        )
    )

    val ledgerState by ledgerViewModel.uiState.collectAsStateWithLifecycle()
    val scanState by scanViewModel.uiState.collectAsStateWithLifecycle()
    val askState by askViewModel.uiState.collectAsStateWithLifecycle()
    val engineStatus by app.inferenceGateway.status.collectAsStateWithLifecycle()
    val useSimulated by app.inferenceGateway.useSimulated.collectAsStateWithLifecycle()
    val preferGpu by app.inferenceGateway.preferGpu.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(ReceiptBrainTab.LEDGER) }
    var selectedReceiptId by rememberSaveable { mutableStateOf<String?>(null) }

    val modelPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    app.modelFileLocator.importModelFromUri(uri)
                    app.inferenceGateway.setSimulatedMode(false)
                }.onSuccess {
                    snackbarHostState.showSnackbar("Model imported and initialized.")
                }.onFailure { err ->
                    snackbarHostState.showSnackbar("Import failed: ${err.message ?: "error"}")
                }
            }
        }
    }

    LaunchedEffect(forceSimulatedFromIntent) {
        if (forceSimulatedFromIntent) {
            app.inferenceGateway.setSimulatedMode(true)
        } else if (app.modelFileLocator.isModelPresent()) {
            app.inferenceGateway.initialize(preferGpu = preferGpu)
        }
    }

    val selectedReceipt = remember(selectedReceiptId, ledgerState.allReceiptsInPeriod) {
        selectedReceiptId?.let { id ->
            ledgerState.allReceiptsInPeriod.firstOrNull { it.id == id }
        }
    }

    val setupCard: @Composable () -> Unit = {
        ModelSetupCard(
            status = engineStatus,
            adbCommand = app.modelFileLocator.adbPushInstructions(),
            showSimulatedToggle = BuildConfig.DEBUG,
            useSimulated = useSimulated,
            onToggleSimulated = { enabled ->
                scope.launch { app.inferenceGateway.setSimulatedMode(enabled) }
            },
            onImportModelClick = {
                modelPickerLauncher.launch(arrayOf("*/*"))
            },
            onRetryInit = {
                scope.launch { app.inferenceGateway.initialize(preferGpu = preferGpu) }
            }
        )
    }

    if (selectedReceipt != null) {
        ReceiptDetailScreen(
            receipt = selectedReceipt,
            onBack = { selectedReceiptId = null },
            onEdit = { receipt ->
                scanViewModel.openForEditing(receipt)
            },
            onDelete = { receipt ->
                ledgerViewModel.deleteReceipt(receipt.id)
                selectedReceiptId = null
                scope.launch { snackbarHostState.showSnackbar("Receipt deleted.") }
            }
        )
    } else {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("ReceiptBrain") },
                    actions = {
                        ModelStatusChip(
                            status = engineStatus,
                            modifier = Modifier.padding(end = 12.dp)
                        )
                    }
                )
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                NavigationBar {
                    ReceiptBrainTab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = currentTab == tab,
                            onClick = { currentTab = tab },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                            modifier = Modifier.testTag(tab.testTag)
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(modifier = Modifier.padding(innerPadding)) {
                when (currentTab) {
                    ReceiptBrainTab.LEDGER -> ExpenseListScreen(
                        uiState = ledgerState,
                        onSelectMonth = ledgerViewModel::selectMonth,
                        onSelectCategory = ledgerViewModel::selectCategory,
                        onReceiptClick = { receipt -> selectedReceiptId = receipt.id },
                        onExportCsvClick = {
                            ledgerViewModel.exportFilteredCsv { csvFile ->
                                val uri = FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    csvFile
                                )
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/csv"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                runCatching {
                                    context.startActivity(
                                        Intent.createChooser(shareIntent, "Export Receipts CSV")
                                    )
                                }.onFailure {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("CSV saved to ${csvFile.name}")
                                    }
                                }
                            }
                        },
                        onScanFirstReceiptClick = { currentTab = ReceiptBrainTab.SCAN },
                        headerContent = setupCard
                    )

                    ReceiptBrainTab.SCAN -> ScanScreen(
                        uiState = scanState,
                        engineStatus = engineStatus,
                        useSimulated = useSimulated,
                        preferGpu = preferGpu,
                        onTogglePreferGpu = { enabled ->
                            scope.launch { app.inferenceGateway.setPreferGpu(enabled) }
                        },
                        onSelectFakeScenario = scanViewModel::setFakeScenario,
                        onImagePicked = scanViewModel::onImagePicked,
                        onCameraFileCaptured = scanViewModel::onCameraFileCaptured,
                        onLoadSampleReceipt = scanViewModel::loadSampleReceiptImage,
                        onExtractClick = scanViewModel::extractCurrentReceipt,
                        onClearPreview = scanViewModel::clearPreview,
                        onManualEntryClick = scanViewModel::openManualEntry,
                        headerContent = setupCard
                    )

                    ReceiptBrainTab.ASK -> AskExpensesScreen(
                        uiState = askState,
                        availableMonths = ledgerState.availableMonths,
                        engineStatus = engineStatus,
                        useSimulated = useSimulated,
                        onQuestionChange = askViewModel::onQuestionChange,
                        onSelectMonth = askViewModel::selectMonth,
                        onAskClick = askViewModel::ask,
                        onStopClick = askViewModel::stopStreaming,
                        headerContent = setupCard
                    )
                }
            }
        }
    }

    val activeDraft = scanState.activeDraft
    if (activeDraft != null) {
        ReviewReceiptSheet(
            draft = activeDraft,
            mathValidation = scanState.mathValidation,
            rawOutputText = scanState.rawOutputText,
            onUpdateDraft = scanViewModel::updateDraft,
            onAddLineItem = scanViewModel::addEmptyLineItem,
            onRemoveLineItem = scanViewModel::removeLineItem,
            onUseComputedTotal = scanViewModel::applyComputedTotal,
            onSave = {
                scanViewModel.saveActiveDraft {
                    selectedReceiptId = null
                    currentTab = ReceiptBrainTab.LEDGER
                    scope.launch { snackbarHostState.showSnackbar("Receipt saved offline.") }
                }
            },
            onDismiss = scanViewModel::dismissDraft
        )
    }
}
