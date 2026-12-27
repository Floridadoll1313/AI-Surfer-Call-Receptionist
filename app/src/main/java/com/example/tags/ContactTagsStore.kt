package com.example.tags

import android.content.Context
import com.example.data.ReturningCallerMatcher
import com.example.data.local.CallEntity
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

object ContactTagPresets {
  val defaults: List<String> = listOf(
    "VIP",
    "Hot Lead",
    "Repeat Caller",
    "Partner",
    "Follow-Up",
    "Client"
  )
}

object ContactTagsStore {
  private const val PREFS_NAME = "ocean_surfer_contact_tags"
  private const val KEY_TAGS_JSON = "contact_tags_json"
  private const val MAX_TAG_LENGTH = 24

  fun normalizeContactKey(callerNumber: String, callerName: String = ""): String {
    val normalizedPhone = ReturningCallerMatcher.normalizePhone(callerNumber)
    if (normalizedPhone.length >= 7) {
      return "phone:$normalizedPhone"
    }
    val cleanedName = callerName.trim().lowercase(Locale.US)
      .replace(Regex("\\s+"), " ")
    return if (cleanedName.isNotBlank()) "name:$cleanedName" else "unknown"
  }

  fun contactKeyFor(call: CallEntity): String {
    return normalizeContactKey(call.callerNumber, call.callerName)
  }

  fun sanitizeTag(raw: String): String {
    return raw.trim()
      .replace(Regex("\\s+"), " ")
      .take(MAX_TAG_LENGTH)
  }

  fun tagsForCall(
    tagsByKey: Map<String, List<String>>,
    call: CallEntity
  ): List<String> {
    val key = contactKeyFor(call)
    return tagsByKey[key].orEmpty()
  }

  fun addTag(
    current: Map<String, List<String>>,
    call: CallEntity,
    rawTag: String
  ): Map<String, List<String>> {
    val cleanTag = sanitizeTag(rawTag)
    if (cleanTag.isBlank()) return current
    val key = contactKeyFor(call)
    val existing = current[key].orEmpty()
    if (existing.any { it.equals(cleanTag, ignoreCase = true) }) {
      return current
    }
    val updated = current.toMutableMap()
    updated[key] = existing + cleanTag
    return updated
  }

  fun removeTag(
    current: Map<String, List<String>>,
    call: CallEntity,
    tag: String
  ): Map<String, List<String>> {
    val key = contactKeyFor(call)
    val existing = current[key].orEmpty()
    val filtered = existing.filterNot { it.equals(tag.trim(), ignoreCase = true) }
    val updated = current.toMutableMap()
    if (filtered.isEmpty()) {
      updated.remove(key)
    } else {
      updated[key] = filtered
    }
    return updated
  }

  fun allDistinctTags(tagsByKey: Map<String, List<String>>): List<String> {
    val seen = LinkedHashMap<String, String>()
    ContactTagPresets.defaults.forEach { preset ->
      seen.putIfAbsent(preset.lowercase(Locale.US), preset)
    }
    tagsByKey.values.flatten().forEach { tag ->
      val clean = sanitizeTag(tag)
      if (clean.isNotBlank()) {
        seen.putIfAbsent(clean.lowercase(Locale.US), clean)
      }
    }
    return seen.values.toList()
  }

  fun loadAll(context: Context): Map<String, List<String>> {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val rawJson = prefs.getString(KEY_TAGS_JSON, null) ?: return emptyMap()
    return deserialize(rawJson)
  }

  fun saveAll(context: Context, tagsByKey: Map<String, List<String>>) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
      .putString(KEY_TAGS_JSON, serialize(tagsByKey))
      .apply()
  }

  internal fun serialize(tagsByKey: Map<String, List<String>>): String {
    val root = JSONObject()
    tagsByKey.forEach { (key, tags) ->
      if (tags.isNotEmpty()) {
        val arr = JSONArray()
        tags.forEach { arr.put(it) }
        root.put(key, arr)
      }
    }
    return root.toString()
  }

  internal fun deserialize(rawJson: String): Map<String, List<String>> {
    return try {
      val root = JSONObject(rawJson)
      val result = LinkedHashMap<String, List<String>>()
      val keys = root.keys()
      while (keys.hasNext()) {
        val k = keys.next()
        val arr = root.optJSONArray(k) ?: continue
        val list = buildList {
          for (i in 0 until arr.length()) {
            val tag = sanitizeTag(arr.optString(i))
            if (tag.isNotBlank()) add(tag)
          }
        }
        if (list.isNotEmpty()) {
          result[k] = list
        }
      }
      result
    } catch (_: Exception) {
      emptyMap()
    }
  }
}
