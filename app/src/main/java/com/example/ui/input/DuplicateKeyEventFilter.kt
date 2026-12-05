package com.example.ui.input

import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.key.onPreviewKeyEvent
import kotlin.math.abs

/**
 * Filters hardware/emulator keyboard bounce where a single physical or WebRTC-bridged key press
 * dispatches duplicate ACTION_DOWN or ACTION_MULTIPLE events within a tiny bounce window.
 *
 * Intentionally ignores:
 * - Key auto-repeats (repeatCount > 0) when a key is held down
 * - Non-printable / navigation / deletion / panel-switch keys (unicodeChar == 0, Back, Delete, Enter, Sym, Num)
 * - Normal human double-taps (> bounceWindowMs apart)
 */
class DuplicateKeyEventFilter(
  private val bounceWindowMs: Long = 120L
) {
  private var lastKeyCode: Int = KeyEvent.KEYCODE_UNKNOWN
  private var lastUnicodeChar: Int = 0
  private var lastEventTimeMs: Long = -1L
  private var lastFallbackTimeMs: Long = -1L

  fun shouldSuppressDuplicateKeyDown(
    action: Int,
    keyCode: Int,
    unicodeChar: Int,
    repeatCount: Int,
    isSystem: Boolean,
    eventTimeMs: Long,
    fallbackTimeMs: Long = eventTimeMs
  ): Boolean {
    if (action != KeyEvent.ACTION_DOWN) return false
    if (repeatCount > 0 || isSystem || unicodeChar == 0) {
      return false
    }
    if (isExcludedControlKey(keyCode)) return false

    val eventDelta = if (lastEventTimeMs >= 0L) eventTimeMs - lastEventTimeMs else Long.MAX_VALUE
    val fallbackDelta = if (lastFallbackTimeMs >= 0L) fallbackTimeMs - lastFallbackTimeMs else Long.MAX_VALUE
    val clockJumped = lastEventTimeMs >= 0L && abs(eventDelta) > 5_000L
    val effectiveDelta = if (clockJumped) fallbackDelta else eventDelta

    val sameKeyOrUnknown =
      keyCode == lastKeyCode ||
        keyCode == KeyEvent.KEYCODE_UNKNOWN ||
        lastKeyCode == KeyEvent.KEYCODE_UNKNOWN
    val isDuplicateBounce =
      unicodeChar == lastUnicodeChar &&
        sameKeyOrUnknown &&
        (effectiveDelta in 0L..bounceWindowMs || (fallbackTimeMs != eventTimeMs && fallbackDelta in 0L..bounceWindowMs))

    if (!isDuplicateBounce) {
      lastKeyCode = keyCode
      lastUnicodeChar = unicodeChar
      lastEventTimeMs = eventTimeMs
      lastFallbackTimeMs = fallbackTimeMs
    }
    return isDuplicateBounce
  }

  @Suppress("DEPRECATION")
  fun shouldSuppressDuplicateKeyEvent(event: KeyEvent, fallbackTimeMs: Long): Boolean {
    val eventTime = if (event.eventTime > 0L) event.eventTime else fallbackTimeMs
    if (event.action == KeyEvent.ACTION_MULTIPLE) {
      val chars = event.characters
      if (!chars.isNullOrEmpty() && chars.length <= 2 && chars.all { it == chars[0] }) {
        return shouldSuppressDuplicateKeyDown(
          action = KeyEvent.ACTION_DOWN,
          keyCode = event.keyCode,
          unicodeChar = chars[0].code,
          repeatCount = event.repeatCount,
          isSystem = event.isSystem,
          eventTimeMs = eventTime,
          fallbackTimeMs = fallbackTimeMs
        )
      }
      return false
    }
    return shouldSuppressDuplicateKeyDown(
      action = event.action,
      keyCode = event.keyCode,
      unicodeChar = event.unicodeChar,
      repeatCount = event.repeatCount,
      isSystem = event.isSystem,
      eventTimeMs = eventTime,
      fallbackTimeMs = fallbackTimeMs
    )
  }

  private fun isExcludedControlKey(keyCode: Int): Boolean = when (keyCode) {
    KeyEvent.KEYCODE_DEL,
    KeyEvent.KEYCODE_FORWARD_DEL,
    KeyEvent.KEYCODE_ENTER,
    KeyEvent.KEYCODE_NUMPAD_ENTER,
    KeyEvent.KEYCODE_TAB,
    KeyEvent.KEYCODE_ESCAPE,
    KeyEvent.KEYCODE_BACK,
    KeyEvent.KEYCODE_SYM,
    KeyEvent.KEYCODE_NUM,
    KeyEvent.KEYCODE_NUM_LOCK,
    KeyEvent.KEYCODE_SWITCH_CHARSET,
    KeyEvent.KEYCODE_PICTSYMBOLS,
    KeyEvent.KEYCODE_ALT_LEFT,
    KeyEvent.KEYCODE_ALT_RIGHT,
    KeyEvent.KEYCODE_SHIFT_LEFT,
    KeyEvent.KEYCODE_SHIFT_RIGHT,
    KeyEvent.KEYCODE_CTRL_LEFT,
    KeyEvent.KEYCODE_CTRL_RIGHT,
    KeyEvent.KEYCODE_META_LEFT,
    KeyEvent.KEYCODE_META_RIGHT,
    KeyEvent.KEYCODE_FUNCTION,
    KeyEvent.KEYCODE_CAPS_LOCK -> true
    else -> false
  }
}

/**
 * Guards Compose TextField `onValueChange` callbacks against IME / InputConnection echo doubles
 * (e.g., Gboard or a WebRTC keyboard bridge emitting both a hardware KeyEvent and an IME commitText
 * for the same character within a ~85ms window).
 *
 * Multi-character pastes, autocomplete replacements, deletions, and normal human typing pass unaltered.
 */
class TextChangeDeduplicator(
  private val bounceWindowMs: Long = 85L
) {
  private var lastInsertedChar: Char? = null
  private var lastInsertIndex: Int = -1
  private var lastInsertTimeMs: Long = -1L

  fun filter(
    previous: String,
    incoming: String,
    nowMs: Long = SystemClock.uptimeMillis()
  ): String {
    if (incoming == previous) return incoming

    if (incoming.length == previous.length + 1) {
      val diffIndex = findSingleInsertionIndex(previous, incoming)
      if (diffIndex >= 0) {
        val insertedChar = incoming[diffIndex]
        val delta = if (lastInsertTimeMs >= 0L) nowMs - lastInsertTimeMs else Long.MAX_VALUE
        val adjacentSameChar = diffIndex > 0 && incoming[diffIndex - 1] == insertedChar
        val matchesPreviousInsert =
          lastInsertedChar == insertedChar &&
            (lastInsertIndex == diffIndex - 1 || lastInsertIndex == diffIndex)
        if (adjacentSameChar && matchesPreviousInsert && delta in 0L..bounceWindowMs) {
          return previous
        }
        lastInsertedChar = insertedChar
        lastInsertIndex = diffIndex
        lastInsertTimeMs = nowMs
        return incoming
      }
    }

    reset()
    return incoming
  }

  fun reset() {
    lastInsertedChar = null
    lastInsertIndex = -1
    lastInsertTimeMs = -1L
  }

  private fun findSingleInsertionIndex(previous: String, incoming: String): Int {
    var i = 0
    while (i < previous.length && previous[i] == incoming[i]) {
      i++
    }
    val remainingPrev = previous.substring(i)
    val remainingIncoming = incoming.substring(i + 1)
    return if (remainingPrev == remainingIncoming) i else -1
  }
}

/**
 * Deduplicates bounced hardware/WebRTC key events at the Compose node level so dialogs,
 * bottom sheets, and individual text fields are protected even outside MainActivity's window.
 */
fun Modifier.deduplicateHardwareKeyEvents(bounceWindowMs: Long = 120L): Modifier = composed {
  val filter = remember(bounceWindowMs) { DuplicateKeyEventFilter(bounceWindowMs) }
  onPreviewKeyEvent { keyEvent ->
    filter.shouldSuppressDuplicateKeyEvent(
      event = keyEvent.nativeKeyEvent,
      fallbackTimeMs = SystemClock.uptimeMillis()
    )
  }
}

/**
 * Wraps a TextField `onValueChange` callback so single-character IME echo doubles within [bounceWindowMs]
 * are dropped cleanly without interfering with paste, deletions, or normal typing.
 */
@Composable
fun rememberDeduplicatedOnValueChange(
  currentValue: String,
  bounceWindowMs: Long = 85L,
  onValueChange: (String) -> Unit
): (String) -> Unit {
  val latestValue by rememberUpdatedState(currentValue)
  val latestOnValueChange by rememberUpdatedState(onValueChange)
  val deduplicator = remember(bounceWindowMs) { TextChangeDeduplicator(bounceWindowMs) }
  return remember(deduplicator) {
    { incoming ->
      val filtered = deduplicator.filter(
        previous = latestValue,
        incoming = incoming,
        nowMs = SystemClock.uptimeMillis()
      )
      if (filtered != latestValue) {
        latestOnValueChange(filtered)
      }
    }
  }
}
