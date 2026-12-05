package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.OceanTheme

enum class NumericKeypadMode {
  PHONE,
  DIGITS_ONLY,
  DECIMAL
}

@Composable
fun NumberPadToggleIconButton(
  isOpen: Boolean,
  onToggle: () -> Unit,
  tag: String,
  modifier: Modifier = Modifier
) {
  val colors = OceanTheme.colors
  IconButton(
    onClick = onToggle,
    modifier = modifier
      .minimumInteractiveComponentSize()
      .testTag(tag)
  ) {
    Icon(
      imageVector = Icons.Default.Dialpad,
      contentDescription = if (isOpen) "Hide number pad" else "Open number pad",
      tint = if (isOpen) colors.turquoise else colors.cyan,
      modifier = Modifier.size(18.dp)
    )
  }
}

@Composable
fun CompactNumericKeypad(
  visible: Boolean,
  mode: NumericKeypadMode,
  currentValue: String,
  onValueChange: (String) -> Unit,
  onDismiss: () -> Unit,
  tagPrefix: String,
  maxLength: Int? = null,
  modifier: Modifier = Modifier
) {
  val colors = OceanTheme.colors

  AnimatedVisibility(visible = visible, modifier = modifier) {
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = colors.abyss.copy(alpha = 0.94f),
      border = BorderStroke(1.dp, colors.turquoise.copy(alpha = 0.45f)),
      modifier = Modifier
        .fillMaxWidth()
        .padding(top = 6.dp)
        .testTag("${tagPrefix}_keypad")
    ) {
      Column(
        modifier = Modifier.padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(
            text = when (mode) {
              NumericKeypadMode.PHONE -> "Number Panel (Phone)"
              NumericKeypadMode.DIGITS_ONLY -> "Number Panel (Digits)"
              NumericKeypadMode.DECIMAL -> "Number Panel (Price)"
            },
            color = colors.cyan,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
          )
          TextButton(
            onClick = onDismiss,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
            modifier = Modifier
              .defaultMinSize(minHeight = 36.dp)
              .testTag("${tagPrefix}_keypad_done")
          ) {
            Text("Done", color = colors.turquoise, fontSize = 11.sp, fontWeight = FontWeight.Bold)
          }
        }

        val rows = when (mode) {
          NumericKeypadMode.PHONE -> listOf(
            listOf("1", "2", "3", "4", "5"),
            listOf("6", "7", "8", "9", "0"),
            listOf("+", "-", "(", ")", "DEL")
          )
          NumericKeypadMode.DIGITS_ONLY -> listOf(
            listOf("1", "2", "3", "4", "5"),
            listOf("6", "7", "8", "9", "0", "DEL")
          )
          NumericKeypadMode.DECIMAL -> listOf(
            listOf("1", "2", "3", "4", "5"),
            listOf("6", "7", "8", "9", "0", ".", "DEL")
          )
        }

        rows.forEach { rowKeys ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            rowKeys.forEach { key ->
              OutlinedButton(
                onClick = {
                  if (key == "DEL") {
                    if (currentValue.isNotEmpty()) {
                      onValueChange(currentValue.dropLast(1))
                    }
                  } else {
                    if (key == "." && currentValue.contains('.')) return@OutlinedButton
                    val next = currentValue + key
                    if (maxLength == null || next.length <= maxLength) {
                      onValueChange(next)
                    }
                  }
                },
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, colors.teal.copy(alpha = 0.45f)),
                colors = ButtonDefaults.outlinedButtonColors(
                  containerColor = if (key == "DEL") colors.cardSecondary else colors.card,
                  contentColor = if (key == "DEL") colors.goldenSun else colors.textPrimary
                ),
                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp),
                modifier = Modifier
                  .weight(1f)
                  .defaultMinSize(minHeight = 44.dp)
                  .testTag("${tagPrefix}_key_${key.lowercase()}")
              ) {
                if (key == "DEL") {
                  Icon(
                    imageVector = Icons.AutoMirrored.Filled.Backspace,
                    contentDescription = "Backspace",
                    tint = colors.goldenSun,
                    modifier = Modifier.size(16.dp)
                  )
                } else {
                  Text(
                    text = key,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                  )
                }
              }
            }
          }
        }
        Spacer(modifier = Modifier.height(2.dp))
      }
    }
  }
}
