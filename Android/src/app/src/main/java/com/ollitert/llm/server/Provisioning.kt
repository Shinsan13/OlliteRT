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

import android.content.Context
import android.util.Log
import com.ollitert.llm.server.data.prefs.ServerPrefs
import com.ollitert.llm.server.data.prefs.ServerPrefsNetwork
import com.ollitert.llm.server.data.prefs.setAutoStartOnBoot
import com.ollitert.llm.server.data.prefs.setHaIntegrationEnabled
import org.json.JSONObject

/** Applies assets/provision.json once, so a freshly installed private build already has its API key. */
internal fun applyProvisioning(context: Context) {
  val marker = java.io.File(context.noBackupFilesDir, "provisioned")
  if (marker.exists()) return
  try {
    val config = JSONObject(context.assets.open("provision.json").bufferedReader().use { it.readText() })
    val token = config.getString("bearer_token")
    require(token.length >= 32) { "provisioned token is too short" }
    ServerPrefs.setBearerToken(context, token)
    // Its own port, so it can sit next to an existing OlliteRT install.
    ServerPrefsNetwork.savePort(ServerPrefs.prefs(context), config.getInt("port"))
    ServerPrefs.setHaIntegrationEnabled(context, true)
    ServerPrefs.setAutoStartOnBoot(context, true)
    ServerPrefs.setDefaultModelName(context, config.getString("default_model"))
    marker.createNewFile()
  } catch (_: java.io.FileNotFoundException) {
    // Not a provisioned build.
  } catch (e: Exception) {
    Log.e("OlliteRT.Provision", "Provisioning failed", e)
  }
}
