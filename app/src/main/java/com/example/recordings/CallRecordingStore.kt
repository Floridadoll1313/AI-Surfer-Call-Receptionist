package com.example.recordings

import android.content.Context
import org.json.JSONObject

data class AttachedCallRecording(
  val callId: Long,
  val uriString: String,
  val displayName: String,
  val addedAtMillis: Long = System.currentTimeMillis()
)

object CallRecordingStore {
  private const val PREFS_NAME = "ocean_surfer_call_recordings"
  private const val KEY_RECORDINGS_JSON = "attached_recordings_json"

  fun loadAll(context: Context): Map<Long, AttachedCallRecording> {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val raw = prefs.getString(KEY_RECORDINGS_JSON, null) ?: return emptyMap()
    return deserialize(raw)
  }

  fun attach(
    context: Context,
    callId: Long,
    uriString: String,
    displayName: String
  ): Map<Long, AttachedCallRecording> {
    val current = loadAll(context).toMutableMap()
    val cleanName = displayName.trim().ifBlank { "call_recording_$callId.m4a" }
    current[callId] = AttachedCallRecording(
      callId = callId,
      uriString = uriString.trim(),
      displayName = cleanName,
      addedAtMillis = System.currentTimeMillis()
    )
    saveAll(context, current)
    return current
  }

  fun remove(context: Context, callId: Long): Map<Long, AttachedCallRecording> {
    val current = loadAll(context).toMutableMap()
    current.remove(callId)
    saveAll(context, current)
    return current
  }

  fun saveAll(context: Context, recordings: Map<Long, AttachedCallRecording>) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_RECORDINGS_JSON, serialize(recordings))
      .apply()
  }

  internal fun serialize(recordings: Map<Long, AttachedCallRecording>): String {
    val root = JSONObject()
    recordings.forEach { (id, rec) ->
      val item = JSONObject().apply {
        put("uri", rec.uriString)
        put("name", rec.displayName)
        put("addedAt", rec.addedAtMillis)
      }
      root.put(id.toString(), item)
    }
    return root.toString()
  }

  internal fun deserialize(rawJson: String): Map<Long, AttachedCallRecording> {
    return try {
      val root = JSONObject(rawJson)
      val out = LinkedHashMap<Long, AttachedCallRecording>()
      val keys = root.keys()
      while (keys.hasNext()) {
        val k = keys.next()
        val id = k.toLongOrNull() ?: continue
        val obj = root.optJSONObject(k) ?: continue
        val uri = obj.optString("uri", "").trim()
        if (uri.isBlank()) continue
        out[id] = AttachedCallRecording(
          callId = id,
          uriString = uri,
          displayName = obj.optString("name", "call_recording_$id").ifBlank { "call_recording_$id" },
          addedAtMillis = obj.optLong("addedAt", 0L)
        )
      }
      out
    } catch (_: Exception) {
      emptyMap()
    }
  }
}
