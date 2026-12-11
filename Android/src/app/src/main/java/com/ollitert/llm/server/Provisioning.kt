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
import com.ollitert.llm.server.service.http.PinnedKey
import org.json.JSONObject

/**
 * Reads assets/provision.json, added to private builds at signing time. It holds no usable secret: only the
 * SHA-256 of the API key, which is re-read on every start, and first-run settings applied once.
 */
internal fun applyProvisioning(context: Context) {
  val text = try {
    context.assets.open("provision.json").bufferedReader().use { it.readText() }
  } catch (_: java.io.FileNotFoundException) {
    return // Not a provisioned build.
  } catch (e: Exception) {
    Log.e("OlliteRT.Provision", "Provisioning asset unreadable; API stays locked", e)
    PinnedKey.sha256 = "unreadable"
    return
  }
  try {
    val config = JSONObject(text)
    val digest = config.getString("api_key_sha256")
    require(Regex("[0-9a-f]{64}").matches(digest)) { "api_key_sha256 must be 64 hex characters" }
    PinnedKey.sha256 = digest
    val marker = java.io.File(context.noBackupFilesDir, "provisioned")
    if (marker.exists()) return
    // Its own port, so it can sit next to an existing OlliteRT install.
    ServerPrefsNetwork.savePort(ServerPrefs.prefs(context), config.getInt("port"))
    ServerPrefs.setHaIntegrationEnabled(context, true)
    ServerPrefs.setAutoStartOnBoot(context, true)
    ServerPrefs.setDefaultModelName(context, config.getString("default_model"))
    marker.createNewFile()
  } catch (e: Exception) {
    Log.e("OlliteRT.Provision", "Provisioning failed", e)
    if (PinnedKey.sha256 == null) PinnedKey.sha256 = "invalid"
  }
}
