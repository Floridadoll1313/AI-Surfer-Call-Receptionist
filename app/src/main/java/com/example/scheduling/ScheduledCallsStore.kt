package com.example.scheduling

import android.content.Context
import com.example.integrations.BusinessLineId
import org.json.JSONArray
import org.json.JSONObject

object ScheduledCallsStore {

  private const val PREFS_NAME = "ocean_surfer_scheduled_calls"
  private const val KEY_ITEMS = "scheduled_calls_json"

  fun loadAll(context: Context): List<ScheduledCall> {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val raw = prefs.getString(KEY_ITEMS, null).orEmpty()
    if (raw.isBlank()) return emptyList()
    return sortCalls(decodeJson(raw))
  }

  fun saveAll(context: Context, items: List<ScheduledCall>): List<ScheduledCall> {
    val sorted = sortCalls(items)
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    prefs.edit().putString(KEY_ITEMS, encodeJson(sorted)).apply()
    return sorted
  }

  fun upsert(context: Context, call: ScheduledCall): List<ScheduledCall> {
    val current = loadAll(context).filterNot { it.id == call.id }
    return saveAll(context, current + call)
  }

  fun updateStatus(context: Context, id: String, status: ScheduledCallStatus): List<ScheduledCall> {
    val updated = loadAll(context).map { item ->
      if (item.id == id) item.copy(status = status) else item
    }
    return saveAll(context, updated)
  }

  fun delete(context: Context, id: String): List<ScheduledCall> {
    val updated = loadAll(context).filterNot { it.id == id }
    return saveAll(context, updated)
  }

  fun sortCalls(items: List<ScheduledCall>): List<ScheduledCall> {
    return items.sortedWith(
      compareBy<ScheduledCall> { it.status != ScheduledCallStatus.UPCOMING }
        .thenBy { if (it.status == ScheduledCallStatus.UPCOMING) it.scheduledAtMillis else -it.scheduledAtMillis }
    )
  }

  internal fun encodeJson(items: List<ScheduledCall>): String {
    val array = JSONArray()
    items.forEach { item ->
      val obj = JSONObject().apply {
        put("id", item.id)
        put("callerName", item.callerName)
        put("callerNumber", item.callerNumber)
        put("receivingLine", item.receivingLine)
        put("scheduledAtMillis", item.scheduledAtMillis)
        put("topic", item.topic)
        put("notes", item.notes)
        put("status", item.status.id)
        if (item.sourceCallId != null) {
          put("sourceCallId", item.sourceCallId)
        }
        put("createdAtMillis", item.createdAtMillis)
      }
      array.put(obj)
    }
    return array.toString()
  }

  internal fun decodeJson(raw: String): List<ScheduledCall> {
    return try {
      val array = JSONArray(raw)
      buildList {
        for (i in 0 until array.length()) {
          val obj = array.optJSONObject(i) ?: continue
          val id = obj.optString("id").trim()
          val callerName = obj.optString("callerName").trim()
          if (id.isBlank() || callerName.isBlank()) continue
          val lineRaw = obj.optString("receivingLine", BusinessLineId.PHONE_1.id)
          val line = if (lineRaw.equals(BusinessLineId.PHONE_2.id, ignoreCase = true)) {
            BusinessLineId.PHONE_2.id
          } else {
            BusinessLineId.PHONE_1.id
          }
          add(
            ScheduledCall(
              id = id,
              callerName = callerName,
              callerNumber = obj.optString("callerNumber"),
              receivingLine = line,
              scheduledAtMillis = obj.optLong("scheduledAtMillis", 0L),
              topic = obj.optString("topic", "Callback"),
              notes = obj.optString("notes", ""),
              status = ScheduledCallStatus.fromId(obj.optString("status", ScheduledCallStatus.UPCOMING.id)),
              sourceCallId = if (obj.has("sourceCallId") && !obj.isNull("sourceCallId")) {
                obj.optLong("sourceCallId")
              } else {
                null
              },
              createdAtMillis = obj.optLong("createdAtMillis", 0L)
            )
          )
        }
      }
    } catch (_: Exception) {
      emptyList()
    }
  }
}
