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

package com.ollitert.llm.server.service.http

import java.security.MessageDigest

/**
 * Private build: the APK carries only the SHA-256 of the API key, which cannot be used to authenticate.
 * Applies while no key is set in the app; a key entered in settings takes precedence.
 */
internal object PinnedKey {
  /** Null in ordinary builds. An unusable value matches nothing, so a broken asset locks the API. */
  @Volatile var sha256: String? = null

  fun matches(authorization: String?, apiKey: String?): Boolean {
    val expected = sha256 ?: return false
    val presented = authorization?.takeIf { it.startsWith("Bearer ") }?.removePrefix("Bearer ") ?: apiKey
    if (presented.isNullOrEmpty()) return false
    val digest = MessageDigest.getInstance("SHA-256").digest(presented.toByteArray(Charsets.UTF_8))
      .joinToString("") { "%02x".format(it) }
    return MessageDigest.isEqual(digest.toByteArray(Charsets.UTF_8), expected.toByteArray(Charsets.UTF_8))
  }
}
