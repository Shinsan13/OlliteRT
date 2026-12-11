/*
 * Copyright 2026 OlliteRT contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.ollitert.llm.server

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import com.ollitert.llm.server.common.ServerStatus
import com.ollitert.llm.server.data.model.ModelDownloadStatusType
import com.ollitert.llm.server.data.prefs.ServerPrefs
import com.ollitert.llm.server.service.ServerService
import com.ollitert.llm.server.ui.modelmanager.ModelManagerViewModel
import com.ollitert.llm.server.ui.server.ServerViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

private const val MAX_DOWNLOAD_ATTEMPTS = 20

/**
 * Private provisioned builds only: no onboarding screens. Asks the two normal Android consents (notifications,
 * unrestricted battery), downloads the provisioned model and starts the server. Runs once per app launch, so a
 * server the user stopped stays stopped.
 */
@Composable
internal fun ProvisionedFirstRun(
  modelManagerViewModel: ModelManagerViewModel,
  serverViewModel: ServerViewModel,
) {
  val context = LocalContext.current

  fun needsBatteryExemption(): Boolean {
    val power = context.getSystemService(PowerManager::class.java) ?: return false
    return !power.isIgnoringBatteryOptimizations(context.packageName)
  }

  val battery = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {}
  fun askBattery() {
    if (!needsBatteryExemption()) return
    battery.launch(
      Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
        data = "package:${context.packageName}".toUri()
      },
    )
  }
  val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { askBattery() }

  LaunchedEffect(Unit) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
      context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) {
      notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    } else {
      askBattery()
    }
  }

  LaunchedEffect(Unit) {
    if (serverViewModel.hasAttemptedLaunchAutoStart) return@LaunchedEffect
    serverViewModel.markLaunchAutoStartAttempted()
    modelManagerViewModel.completeOnboarding()
    val name = ServerPrefs.getDefaultModelName(context)?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
    modelManagerViewModel.uiState.first { state -> !state.loadingModelAllowlist && state.models.any { it.name == name } }
    val model = modelManagerViewModel.getModelByName(name) ?: return@LaunchedEffect
    fun status() = modelManagerViewModel.uiState.value.modelDownloadStatus[name]?.status
    // A failed or refused start is retried, a bounded number of times; the next app launch tries again.
    var attempts = 0
    while (status() != ModelDownloadStatusType.SUCCEEDED) {
      if (status() != ModelDownloadStatusType.IN_PROGRESS && status() != ModelDownloadStatusType.UNZIPPING) {
        if (attempts++ >= MAX_DOWNLOAD_ATTEMPTS) return@LaunchedEffect
        modelManagerViewModel.downloadModel(model, useHuggingFaceToken = false)
      }
      delay(30_000)
    }
    if (serverViewModel.status.value == ServerStatus.STOPPED) {
      serverViewModel.startServer(modelName = name, source = ServerService.SOURCE_LAUNCH)
    }
  }
}
