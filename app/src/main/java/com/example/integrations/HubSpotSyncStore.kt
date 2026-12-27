package com.example.integrations

import android.content.Context
import org.json.JSONObject

object HubSpotSyncStore {
  private const val PREFS_NAME = "ocean_surfer_hubspot_sync"
  private const val KEY_SYNCED_CALLS_JSON = "synced_call_ids_json"

  fun loadSyncedCallIds(context: Context): Set<Long> {
    return loadSyncedMap(context).keys
  }

  fun markCallSynced(context: Context, callId: Long, engagementId: String = "synced"): Set<Long> {
    if (callId <= 0L) return loadSyncedCallIds(context)
    val current = loadSyncedMap(context).toMutableMap()
    current[callId] = engagementId.ifBlank { "synced" }
    saveSyncedMap(context, current)
    return current.keys
  }

  fun clearAll(context: Context) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .remove(KEY_SYNCED_CALLS_JSON)
      .apply()
  }

  private fun loadSyncedMap(context: Context): Map<Long, String> {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val raw = prefs.getString(KEY_SYNCED_CALLS_JSON, null) ?: return emptyMap()
    return try {
      val json = JSONObject(raw)
      val out = LinkedHashMap<Long, String>()
      val keys = json.keys()
      while (keys.hasNext()) {
        val k = keys.next()
        val id = k.toLongOrNull() ?: continue
        out[id] = json.optString(k, "synced")
      }
      out
    } catch (_: Exception) {
      emptyMap()
    }
  }

  private fun saveSyncedMap(context: Context, map: Map<Long, String>) {
    val json = JSONObject()
    map.forEach { (k, v) -> json.put(k.toString(), v) }
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_SYNCED_CALLS_JSON, json.toString())
      .apply()
  }
}
