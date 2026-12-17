package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.DeskTab
import com.example.ui.RiskDeskViewModel
import com.example.ui.screens.CalculatorScreen
import com.example.ui.screens.ConfigScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.JournalScreen
import com.example.ui.screens.StreaksScreen
import com.example.ui.screens.formatUsd
import com.example.ui.theme.ChallengeRiskDeskTheme
import com.example.ui.theme.LocalDeskColors

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      ChallengeRiskDeskApp()
    }
  }
}

private data class NavItem(
  val tab: DeskTab,
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChallengeRiskDeskApp(viewModel: RiskDeskViewModel = viewModel()) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }

  val exportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/json"),
  ) { uri ->
    if (uri != null) viewModel.exportToUri(uri)
  }

  val importLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) viewModel.importFromUri(uri)
  }

  LaunchedEffect(state.statusBannerMessage) {
    val msg = state.statusBannerMessage
    if (msg != null) {
      snackbarHostState.showSnackbar(msg)
      viewModel.dismissBanner()
    }
  }

  BackHandler(enabled = state.activeTab != DeskTab.DASHBOARD) {
    viewModel.selectTab(DeskTab.DASHBOARD)
  }

  val navItems = remember {
    listOf(
      NavItem(DeskTab.DASHBOARD, "Desk", Icons.Rounded.Dashboard, Icons.Outlined.Dashboard, "nav_desk"),
      NavItem(DeskTab.CALCULATOR, "Sizer", Icons.Rounded.Calculate, Icons.Outlined.Calculate, "nav_calculator"),
      NavItem(DeskTab.JOURNAL, "Journal", Icons.Rounded.ReceiptLong, Icons.Outlined.ReceiptLong, "nav_journal"),
      NavItem(DeskTab.STREAKS, "Streaks", Icons.AutoMirrored.Rounded.TrendingDown, Icons.AutoMirrored.Outlined.TrendingDown, "nav_streaks"),
      NavItem(DeskTab.CONFIG, "Rules", Icons.Rounded.Tune, Icons.Outlined.Tune, "nav_config"),
    )
  }

  ChallengeRiskDeskTheme(darkTheme = state.settings.darkTheme) {
    val desk = LocalDeskColors.current

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
      val useRail = maxWidth >= 720.dp

      Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
          TopAppBar(
            title = {
              Text(
                text = "Challenge Risk Desk",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
              )
            },
            actions = {
              IconButton(
                onClick = viewModel::toggleTheme,
                modifier = Modifier.testTag("toggle_theme_button"),
              ) {
                Icon(
                  imageVector = if (state.settings.darkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                  contentDescription = if (state.settings.darkTheme) "Switch to light theme" else "Switch to dark theme",
                  tint = desk.goldAccent,
                  modifier = Modifier.size(22.dp),
                )
              }
            },
            colors = TopAppBarDefaults.topAppBarColors(
              containerColor = MaterialTheme.colorScheme.background,
              titleContentColor = MaterialTheme.colorScheme.onBackground,
            ),
          )
        },
        bottomBar = {
          if (!useRail) {
            NavigationBar(
              containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
              navItems.forEach { item ->
                val selected = state.activeTab == item.tab
                NavigationBarItem(
                  selected = selected,
                  onClick = { viewModel.selectTab(item.tab) },
                  icon = {
                    Icon(
                      imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                      contentDescription = item.label,
                    )
                  },
                  label = { Text(item.label, maxLines = 1) },
                  modifier = Modifier.testTag(item.testTag),
                )
              }
            }
          }
        },
      ) { innerPadding ->
        Row(
          modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding),
        ) {
          if (useRail) {
            NavigationRail(
              containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
              navItems.forEach { item ->
                val selected = state.activeTab == item.tab
                NavigationRailItem(
                  selected = selected,
                  onClick = { viewModel.selectTab(item.tab) },
                  icon = {
                    Icon(
                      imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                      contentDescription = item.label,
                    )
                  },
                  label = { Text(item.label) },
                  modifier = Modifier.testTag(item.testTag),
                )
              }
            }
          }

          Box(modifier = Modifier.weight(1f)) {
            when (state.activeTab) {
              DeskTab.DASHBOARD -> DashboardScreen(
                summary = state.dashboard,
                settings = state.settings,
                assumptions = state.assumptions,
                onSelectServerDate = viewModel::updateSelectedServerDate,
                onOpenCalculator = { viewModel.selectTab(DeskTab.CALCULATOR) },
                onOpenJournal = { viewModel.selectTab(DeskTab.JOURNAL) },
              )
              DeskTab.CALCULATOR -> CalculatorScreen(
                form = state.calculatorForm,
                output = state.calculatorOutput,
                settings = state.settings,
                actualBalance = state.dashboard.actualBalance,
                onDirectionChange = viewModel::updateCalculatorDirection,
                onBalanceChange = viewModel::updateCalculatorBalance,
                onSyncBalance = viewModel::syncCalculatorToActualBalance,
                onEntryChange = viewModel::updateCalculatorEntry,
                onStopChange = viewModel::updateCalculatorStop,
                onPrefillJournal = viewModel::prefillJournalFromCalculator,
              )
              DeskTab.JOURNAL -> JournalScreen(
                summary = state.dashboard,
                settings = state.settings,
                prefillDraft = state.prefillTradeDraft,
                onConsumePrefill = viewModel::consumePrefillDraft,
                onUpsertPosition = viewModel::upsertPosition,
                onAddPartialClose = viewModel::addPartialClose,
                onDeletePosition = viewModel::deletePosition,
              )
              DeskTab.STREAKS -> StreaksScreen(
                startBalanceInput = state.streakStartBalanceInput,
                useCustomStreakBalance = state.useCustomStreakBalance,
                streaks = state.streaks,
                settings = state.settings,
                actualBalance = state.dashboard.actualBalance,
                qualifiedBalance = state.dashboard.qualifiedBalance,
                onStartBalanceChange = viewModel::updateStreakStartingBalance,
                onSyncActualBalance = viewModel::syncStreaksToActualBalance,
                onUsePresetBalance = viewModel::useBalanceForStreaks,
              )
              DeskTab.CONFIG -> ConfigScreen(
                settings = state.settings,
                configSyncToken = state.configSyncToken,
                assumptions = state.assumptions,
                acceptanceTests = state.acceptanceTests,
                onSaveSettings = viewModel::updateSettings,
                onSaveAssumptions = viewModel::updateAssumptions,
                onExportJson = { exportLauncher.launch("challenge-risk-desk-backup.json") },
                onImportJson = { importLauncher.launch(arrayOf("application/json", "text/*")) },
                onResetAll = viewModel::resetAll,
              )
            }
          }
        }
      }
    }

    val pending = state.pendingImport
    if (pending != null) {
      AlertDialog(
        onDismissRequest = viewModel::cancelPendingImport,
        title = { Text("Confirm Import & Replace?") },
        text = {
          Text(
            "Validated ${pending.state.positions.size} position(s), starting balance ${formatUsd(pending.state.settings.startingBalance)}, and ${pending.state.settings.riskPerTradePct}% risk per trade. Replace your current journal and settings?"
          )
        },
        confirmButton = {
          Button(
            onClick = viewModel::confirmPendingImport,
            modifier = Modifier.testTag("confirm_import_button"),
          ) {
            Text("Replace Data")
          }
        },
        dismissButton = {
          TextButton(onClick = viewModel::cancelPendingImport) {
            Text("Cancel")
          }
        },
      )
    }
  }
}
