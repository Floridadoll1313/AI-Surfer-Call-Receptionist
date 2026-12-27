package com.example.integrations

import android.util.Base64
import org.json.JSONObject

/** Review-only session bridge. A future owner sign-in flow supplies a dedicated test-project JWT.
 * The server verifies the signature, expiry and owner allowlist. Client parsing only fails closed.
 * No session is persisted or restored from preferences, and no service key is accepted.
 */
object KaiTestSession {
  const val PROJECT = "https://pdbpmnnjhzrfezfmvami.supabase.co"
  private data class Session(val key: String, val jwt: String)
  @Volatile private var active: Session? = null

  private fun claims(token: String): JSONObject? = runCatching {
    val chunks = token.split(".")
    require(chunks.size == 3)
    JSONObject(String(Base64.decode(chunks[1], Base64.URL_SAFE or Base64.NO_WRAP), Charsets.UTF_8))
  }.getOrNull()

  fun isPublicKey(key: String): Boolean {
    if (key.startsWith("sb_publishable_") && key.length > 20) return true
    val c = claims(key) ?: return false
    return c.optString("role") == "anon" && c.optString("ref") == "pdbpmnnjhzrfezfmvami"
  }

  private fun valid(jwt: String): Boolean {
    val c = claims(jwt) ?: return false
    return c.optString("iss") == "$PROJECT/auth/v1" &&
      c.optString("role") == "authenticated" &&
      c.optString("sub").isNotBlank() &&
      c.optLong("exp") > System.currentTimeMillis() / 1000
  }

  // Called only by a separately approved, project-bound owner authentication flow.
  fun installVerifiedSession(projectUrl: String, publicKey: String, accessToken: String): Boolean {
    active = null
    if (projectUrl.trimEnd('/') != PROJECT || !isPublicKey(publicKey) || !valid(accessToken)) return false
    active = Session(publicKey, accessToken)
    return true
  }

  fun clear() { active = null }

  fun bearer(config: SupabaseConfig): String? {
    val session = active ?: return null
    if (config.projectUrl.trimEnd('/') != PROJECT || config.anonKey.trim() != session.key || !valid(session.jwt)) return null
    return "Bearer ${session.jwt}"
  }
}
