package com.example

import android.view.KeyEvent
import com.example.ui.input.DuplicateKeyEventFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DuplicateKeyEventFilterTest {

  @Test
  fun duplicateKeyDownWithinBounceWindowIsSuppressedWhileRealDoubleTapAndBackspacePass() {
    val filter = DuplicateKeyEventFilter(bounceWindowMs = 95L)

    // First 'D' key press passes
    assertFalse(
      filter.shouldSuppressDuplicateKeyDown(
        action = KeyEvent.ACTION_DOWN,
        keyCode = KeyEvent.KEYCODE_D,
        unicodeChar = 'D'.code,
        repeatCount = 0,
        isSystem = false,
        eventTimeMs = 1000L
      )
    )

    // Duplicate 'D' key press 12ms later is suppressed (prevents "DD")
    assertTrue(
      filter.shouldSuppressDuplicateKeyDown(
        action = KeyEvent.ACTION_DOWN,
        keyCode = KeyEvent.KEYCODE_D,
        unicodeChar = 'D'.code,
        repeatCount = 0,
        isSystem = false,
        eventTimeMs = 1012L
      )
    )

    // WebRTC duplicate 'D' arriving at 75ms is also suppressed
    assertTrue(
      filter.shouldSuppressDuplicateKeyDown(
        action = KeyEvent.ACTION_DOWN,
        keyCode = KeyEvent.KEYCODE_UNKNOWN,
        unicodeChar = 'D'.code,
        repeatCount = 0,
        isSystem = false,
        eventTimeMs = 1075L
      )
    )

    // Real second 'D' press 120ms later passes (normal human typing)
    assertFalse(
      filter.shouldSuppressDuplicateKeyDown(
        action = KeyEvent.ACTION_DOWN,
        keyCode = KeyEvent.KEYCODE_D,
        unicodeChar = 'D'.code,
        repeatCount = 0,
        isSystem = false,
        eventTimeMs = 1120L
      )
    )

    // Different key right away (e.g. 'l' 15ms later) passes immediately
    assertFalse(
      filter.shouldSuppressDuplicateKeyDown(
        action = KeyEvent.ACTION_DOWN,
        keyCode = KeyEvent.KEYCODE_L,
        unicodeChar = 'l'.code,
        repeatCount = 0,
        isSystem = false,
        eventTimeMs = 1135L
      )
    )

    // Key hold repeat (repeatCount > 0) passes
    assertFalse(
      filter.shouldSuppressDuplicateKeyDown(
        action = KeyEvent.ACTION_DOWN,
        keyCode = KeyEvent.KEYCODE_L,
        unicodeChar = 'l'.code,
        repeatCount = 1,
        isSystem = false,
        eventTimeMs = 1140L
      )
    )

    // Rapid Backspace taps within bounce window are never suppressed
    assertFalse(
      filter.shouldSuppressDuplicateKeyDown(
        action = KeyEvent.ACTION_DOWN,
        keyCode = KeyEvent.KEYCODE_DEL,
        unicodeChar = 0,
        repeatCount = 0,
        isSystem = false,
        eventTimeMs = 1200L
      )
    )
    assertFalse(
      filter.shouldSuppressDuplicateKeyDown(
        action = KeyEvent.ACTION_DOWN,
        keyCode = KeyEvent.KEYCODE_DEL,
        unicodeChar = 0,
        repeatCount = 0,
        isSystem = false,
        eventTimeMs = 1210L
      )
    )

    // Keyboard layout/number-panel switchers and non-printable KEYCODE_UNKNOWN are never blocked
    assertFalse(
      filter.shouldSuppressDuplicateKeyDown(
        action = KeyEvent.ACTION_DOWN,
        keyCode = KeyEvent.KEYCODE_SYM,
        unicodeChar = 0,
        repeatCount = 0,
        isSystem = false,
        eventTimeMs = 1220L
      )
    )
    assertFalse(
      filter.shouldSuppressDuplicateKeyDown(
        action = KeyEvent.ACTION_DOWN,
        keyCode = KeyEvent.KEYCODE_NUM,
        unicodeChar = 0,
        repeatCount = 0,
        isSystem = false,
        eventTimeMs = 1222L
      )
    )
    assertFalse(
      filter.shouldSuppressDuplicateKeyDown(
        action = KeyEvent.ACTION_DOWN,
        keyCode = KeyEvent.KEYCODE_UNKNOWN,
        unicodeChar = 0,
        repeatCount = 0,
        isSystem = false,
        eventTimeMs = 1223L
      )
    )

    // Printable KEYCODE_UNKNOWN '5' passes once, duplicate 5ms later IS suppressed
    assertFalse(
      filter.shouldSuppressDuplicateKeyDown(
        action = KeyEvent.ACTION_DOWN,
        keyCode = KeyEvent.KEYCODE_UNKNOWN,
        unicodeChar = '5'.code,
        repeatCount = 0,
        isSystem = false,
        eventTimeMs = 1225L
      )
    )
    assertTrue(
      filter.shouldSuppressDuplicateKeyDown(
        action = KeyEvent.ACTION_DOWN,
        keyCode = KeyEvent.KEYCODE_UNKNOWN,
        unicodeChar = '5'.code,
        repeatCount = 0,
        isSystem = false,
        eventTimeMs = 1230L
      )
    )

    // Sequential numeric entry passes cleanly
    assertFalse(
      filter.shouldSuppressDuplicateKeyDown(
        action = KeyEvent.ACTION_DOWN,
        keyCode = KeyEvent.KEYCODE_8,
        unicodeChar = '8'.code,
        repeatCount = 0,
        isSystem = false,
        eventTimeMs = 1250L
      )
    )
    assertFalse(
      filter.shouldSuppressDuplicateKeyDown(
        action = KeyEvent.ACTION_DOWN,
        keyCode = KeyEvent.KEYCODE_0,
        unicodeChar = '0'.code,
        repeatCount = 0,
        isSystem = false,
        eventTimeMs = 1265L
      )
    )
  }

  @Test
  fun duplicateKeyEventFilter_handlesActionMultipleAndClockJumpCleanly() {
    val filter = DuplicateKeyEventFilter(bounceWindowMs = 120L)

    // Initial key down with large eventTime, followed immediately by ACTION_MULTIPLE echo
    assertFalse(
      filter.shouldSuppressDuplicateKeyDown(
        action = KeyEvent.ACTION_DOWN,
        keyCode = KeyEvent.KEYCODE_A,
        unicodeChar = 'a'.code,
        repeatCount = 0,
        isSystem = false,
        eventTimeMs = 500L,
        fallbackTimeMs = 5_000L
      )
    )

    @Suppress("DEPRECATION")
    val multipleEcho = KeyEvent(520L, "a", 0, 0)
    assertTrue(filter.shouldSuppressDuplicateKeyEvent(multipleEcho, fallbackTimeMs = 5_020L))

    // Clock jump > 5000ms falls back to fallbackDelta
    val jumpedFilter = DuplicateKeyEventFilter(bounceWindowMs = 120L)
    assertFalse(
      jumpedFilter.shouldSuppressDuplicateKeyDown(
        action = KeyEvent.ACTION_DOWN,
        keyCode = KeyEvent.KEYCODE_B,
        unicodeChar = 'b'.code,
        repeatCount = 0,
        isSystem = false,
        eventTimeMs = 100_000L,
        fallbackTimeMs = 1_000L
      )
    )
    assertTrue(
      jumpedFilter.shouldSuppressDuplicateKeyDown(
        action = KeyEvent.ACTION_DOWN,
        keyCode = KeyEvent.KEYCODE_B,
        unicodeChar = 'b'.code,
        repeatCount = 0,
        isSystem = false,
        eventTimeMs = 10L,
        fallbackTimeMs = 1_030L
      )
    )
  }

  @Test
  fun textChangeDeduplicator_dropsRapidImeEchoAndAllowsNormalDoubleLettersAndPastes() {
    val deduplicator = com.example.ui.input.TextChangeDeduplicator(bounceWindowMs = 85L)

    // Normal first character 'k'
    assertEquals("k", deduplicator.filter(previous = "", incoming = "k", nowMs = 1_000L))

    // Rapid single-char IME echo "kk" 18ms later is dropped
    assertEquals("k", deduplicator.filter(previous = "k", incoming = "kk", nowMs = 1_018L))

    // Intentional second 'k' 150ms later passes
    assertEquals("kk", deduplicator.filter(previous = "k", incoming = "kk", nowMs = 1_150L))

    // Different adjacent letter right away passes immediately
    assertEquals("kki", deduplicator.filter(previous = "kk", incoming = "kki", nowMs = 1_160L))

    // Multi-char paste passes immediately
    assertEquals("kkibeach", deduplicator.filter(previous = "kki", incoming = "kkibeach", nowMs = 1_170L))

    // Backspace deletion passes immediately
    assertEquals("kkibeac", deduplicator.filter(previous = "kkibeach", incoming = "kkibeac", nowMs = 1_180L))
  }
}
