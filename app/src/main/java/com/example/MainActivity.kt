package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.state.ArushiViewModel
import com.example.ui.ArushiMainScreen
import com.example.ui.CapabilitiesScreen
import com.example.ui.theme.ArushiTheme

class MainActivity : ComponentActivity() {
  private var activeViewModel: ArushiViewModel? = null

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    // Must run before setContent, ViewModels, or any Firebase call
    configureAppCheck(this, intent)

    enableEdgeToEdge()
    setContent {
      val vm: ArushiViewModel = viewModel()
      activeViewModel = vm

      val permissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
          vm.onPermissionResult(granted)
        }

      LaunchedEffect(vm) {
        vm.permissionRequests.collect { permission ->
          permissionLauncher.launch(permission)
        }
      }

      val uiState by vm.uiState.collectAsStateWithLifecycle()
      val settings by vm.settings.collectAsStateWithLifecycle()
      val micLevel by vm.micLevel.collectAsStateWithLifecycle()
      val speakerLevel by vm.speakerLevel.collectAsStateWithLifecycle()
      val pendingConfirmation by vm.pendingConfirmation.collectAsStateWithLifecycle()
      val auditEntries by vm.auditEntries.collectAsStateWithLifecycle()
      val isScreenTaskRunning by vm.isScreenTaskRunning.collectAsStateWithLifecycle()

      val navController = rememberNavController()

      ArushiTheme {
        NavHost(navController = navController, startDestination = ROUTE_VOICE) {
          composable(ROUTE_VOICE) {
            ArushiMainScreen(
              uiState = uiState,
              settings = settings,
              micLevel = micLevel,
              speakerLevel = speakerLevel,
              pendingConfirmation = pendingConfirmation,
              isScreenTaskRunning = isScreenTaskRunning,
              onTogglePower = vm::onTogglePowerButton,
              onEmergencyStop = vm::emergencyStopActions,
              onConfirmAction = vm.confirmationManager::resolveFromUi,
              onToggleCaptions = { vm.setCaptionsEnabled(!settings.captionsEnabled) },
              onOpenCapabilities = { navController.navigate(ROUTE_CAPABILITIES) },
              onDismissError = vm::clearError,
            )
          }
          composable(ROUTE_CAPABILITIES) {
            CapabilitiesScreen(
              uiState = uiState,
              settings = settings,
              auditEntries = auditEntries,
              onBack = { navController.popBackStack() },
              onSetMasterControl = vm::setMasterControl,
              onSetDirectSms = vm::setDirectSmsEnabled,
              onSetRelaxBlocklist = vm::setRelaxBlocklist,
              onRequestRuntimePerm = { perm -> permissionLauncher.launch(perm) },
              onSpeakerTest = vm::playSpeakerTestTone,
              onClearLogs = vm::clearDebugLogs,
              onAddCustomApp = vm::addCustomApp,
              onRemoveCustomApp = vm::removeCustomApp,
              onAddAlias = vm::addContactAlias,
              onRemoveAlias = vm::removeContactAlias,
              onSaveRoutine = vm::saveSimpleRoutine,
              onDeleteRoutine = vm::deleteRoutine,
              onClearAllData = vm::clearAllArushiData,
            )
          }
        }
      }
    }
  }

  override fun onResume() {
    super.onResume()
    activeViewModel?.onAppResumed()
  }

  companion object {
    const val ROUTE_VOICE = "voice"
    const val ROUTE_CAPABILITIES = "capabilities"
  }
}
