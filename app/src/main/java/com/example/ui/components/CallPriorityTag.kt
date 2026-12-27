package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.LowPriority
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.CallEntity
import com.example.ui.theme.OceanColors
import com.example.ui.theme.OceanTheme
import java.util.Locale

enum class CallPriorityTag(
  val id: String,
  val label: String,
  val badgeLabel: String,
  val rank: Int,
  val icon: ImageVector
) {
  URGENT_VIP("URGENT_VIP", "Urgent VIP", "URGENT VIP", 4, Icons.Default.PriorityHigh),
  HIGH("HIGH", "High Priority", "HIGH", 3, Icons.Default.Flag),
  MEDIUM("MEDIUM", "Standard", "STANDARD", 2, Icons.AutoMirrored.Filled.Label),
  LOW("LOW", "Low Priority", "LOW", 1, Icons.Default.LowPriority);

  fun colorsFor(palette: OceanColors): Pair<Color, Color> {
    return when (this) {
      URGENT_VIP -> palette.coralAlert to Color.White
      HIGH -> palette.sunsetOrange to Color.White
      MEDIUM -> palette.goldenSun.copy(alpha = 0.24f) to palette.goldenSun
      LOW -> palette.seaGreen.copy(alpha = 0.22f) to palette.seaGreen
    }
  }

  companion object {
    fun fromUrgency(raw: String?): CallPriorityTag {
      return when (raw?.trim()?.uppercase(Locale.US)) {
        "URGENT_VIP" -> URGENT_VIP
        "HIGH" -> HIGH
        "LOW" -> LOW
        else -> MEDIUM
      }
    }
  }
}

enum class CallPriorityFilter(
  val id: String,
  val label: String
) {
  ALL("ALL", "All Priorities"),
  URGENT_VIP("URGENT_VIP", "Urgent VIP"),
  HIGH("HIGH", "High"),
  MEDIUM("MEDIUM", "Standard"),
  LOW("LOW", "Low");

  companion object {
    fun fromId(raw: String?): CallPriorityFilter {
      return entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: ALL
    }
  }
}

object CallPriorityMatcher {

  fun matchesPriority(call: CallEntity, filter: CallPriorityFilter): Boolean {
    if (filter == CallPriorityFilter.ALL) return true
    return CallPriorityTag.fromUrgency(call.urgency).id == filter.id
  }

  fun applyPriorityFilterAndSort(
    calls: List<CallEntity>,
    filter: CallPriorityFilter,
    sortByPriority: Boolean
  ): List<CallEntity> {
    val filtered = if (filter == CallPriorityFilter.ALL) {
      calls
    } else {
      calls.filter { matchesPriority(it, filter) }
    }
    return if (!sortByPriority) {
      filtered
    } else {
      filtered.sortedWith(
        compareByDescending<CallEntity> { CallPriorityTag.fromUrgency(it.urgency).rank }
          .thenByDescending { it.timestamp }
      )
    }
  }
}

@Composable
fun InteractivePriorityTagBadge(
  urgency: String,
  onSelectPriority: ((CallPriorityTag) -> Unit)? = null,
  modifier: Modifier = Modifier,
  tagTestId: String? = null
) {
  val colors = OceanTheme.colors
  val currentTag = CallPriorityTag.fromUrgency(urgency)
  val (bgColor, textColor) = currentTag.colorsFor(colors)
  var menuExpanded by remember { mutableStateOf(false) }

  Box(modifier = modifier) {
    Surface(
      shape = RoundedCornerShape(8.dp),
      color = bgColor,
      border = BorderStroke(
        width = 1.dp,
        color = if (currentTag == CallPriorityTag.URGENT_VIP || currentTag == CallPriorityTag.HIGH) {
          Color.White.copy(alpha = 0.25f)
        } else {
          textColor.copy(alpha = 0.45f)
        }
      ),
      modifier = Modifier
        .then(if (tagTestId != null) Modifier.testTag(tagTestId) else Modifier)
        .then(
          if (onSelectPriority != null) {
            Modifier.clickable(
              role = Role.Button,
              onClickLabel = "Change priority tag"
            ) { menuExpanded = true }
          } else {
            Modifier
          }
        )
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Icon(
          imageVector = currentTag.icon,
          contentDescription = "Priority ${currentTag.label}",
          tint = textColor,
          modifier = Modifier.size(12.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
          text = currentTag.badgeLabel,
          color = textColor,
          fontSize = 10.sp,
          fontWeight = FontWeight.ExtraBold
        )
        if (onSelectPriority != null) {
          Icon(
            imageVector = Icons.Default.ArrowDropDown,
            contentDescription = "Edit priority tag",
            tint = textColor,
            modifier = Modifier.size(14.dp)
          )
        }
      }
    }

    if (onSelectPriority != null) {
      DropdownMenu(
        expanded = menuExpanded,
        onDismissRequest = { menuExpanded = false }
      ) {
        CallPriorityTag.entries.forEach { option ->
          val isSelected = option == currentTag
          DropdownMenuItem(
            text = {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  imageVector = option.icon,
                  contentDescription = null,
                  tint = option.colorsFor(colors).let { (bg, fg) ->
                    if (option == CallPriorityTag.URGENT_VIP || option == CallPriorityTag.HIGH) bg else fg
                  },
                  modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = option.label,
                  fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                  fontSize = 13.sp
                )
              }
            },
            trailingIcon = if (isSelected) {
              {
                Icon(
                  imageVector = Icons.Default.Check,
                  contentDescription = "Selected",
                  tint = colors.turquoise,
                  modifier = Modifier.size(16.dp)
                )
              }
            } else null,
            onClick = {
              menuExpanded = false
              if (option != currentTag) {
                onSelectPriority(option)
              }
            },
            modifier = Modifier.testTag("priority_option_${option.id.lowercase(Locale.US)}")
          )
        }
      }
    }
  }
}

@Composable
fun CallPriorityFilterBar(
  selectedPriority: CallPriorityFilter,
  sortByPriority: Boolean,
  calls: List<CallEntity>,
  onSelectPriority: (CallPriorityFilter) -> Unit,
  onToggleSortByPriority: () -> Unit,
  modifier: Modifier = Modifier,
  chipTagPrefix: String = "priority_filter_chip_",
  containerColor: Color = OceanTheme.colors.deepBlue,
  showHeader: Boolean = true
) {
  val colors = OceanTheme.colors
  val counts = remember(calls) {
    mapOf(
      CallPriorityFilter.ALL to calls.size,
      CallPriorityFilter.URGENT_VIP to calls.count { CallPriorityMatcher.matchesPriority(it, CallPriorityFilter.URGENT_VIP) },
      CallPriorityFilter.HIGH to calls.count { CallPriorityMatcher.matchesPriority(it, CallPriorityFilter.HIGH) },
      CallPriorityFilter.MEDIUM to calls.count { CallPriorityMatcher.matchesPriority(it, CallPriorityFilter.MEDIUM) },
      CallPriorityFilter.LOW to calls.count { CallPriorityMatcher.matchesPriority(it, CallPriorityFilter.LOW) }
    )
  }

  Column(modifier = modifier.fillMaxWidth()) {
    if (showHeader) {
      Text(
        text = "CALL PRIORITY TAGS",
        color = colors.cyan,
        fontSize = 10.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 1.sp,
        modifier = Modifier.padding(bottom = 2.dp)
      )
    }
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      FilterChip(
        selected = sortByPriority,
        onClick = onToggleSortByPriority,
        leadingIcon = {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.Sort,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = if (sortByPriority) colors.abyss else colors.turquoise
          )
        },
        label = {
          Text(
            text = if (sortByPriority) "Priority Order: On" else "Sort by Priority",
            fontSize = 11.sp,
            fontWeight = if (sortByPriority) FontWeight.Bold else FontWeight.Medium
          )
        },
        colors = FilterChipDefaults.filterChipColors(
          selectedContainerColor = colors.goldenSun,
          selectedLabelColor = colors.abyss,
          containerColor = containerColor,
          labelColor = colors.textPrimary
        ),
        border = BorderStroke(
          width = 1.dp,
          color = if (sortByPriority) Color.Transparent else colors.goldenSun.copy(alpha = 0.5f)
        ),
        modifier = Modifier
          .defaultMinSize(minHeight = 40.dp)
          .testTag("${chipTagPrefix}sort_toggle")
      )

      CallPriorityFilter.entries.forEach { filter ->
        val isSelected = selectedPriority == filter
        val count = counts[filter] ?: 0
        val tagColor = when (filter) {
          CallPriorityFilter.URGENT_VIP -> colors.coralAlert
          CallPriorityFilter.HIGH -> colors.sunsetOrange
          CallPriorityFilter.MEDIUM -> colors.goldenSun
          CallPriorityFilter.LOW -> colors.seaGreen
          CallPriorityFilter.ALL -> colors.turquoise
        }
        FilterChip(
          selected = isSelected,
          onClick = { onSelectPriority(filter) },
          label = {
            Text(
              text = "${filter.label} ($count)",
              fontSize = 11.sp,
              fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
            )
          },
          colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = tagColor,
            selectedLabelColor = if (filter == CallPriorityFilter.URGENT_VIP || filter == CallPriorityFilter.HIGH) Color.White else colors.abyss,
            containerColor = containerColor,
            labelColor = colors.textPrimary
          ),
          border = BorderStroke(
            width = 1.dp,
            color = if (isSelected) Color.Transparent else tagColor.copy(alpha = 0.45f)
          ),
          modifier = Modifier
            .defaultMinSize(minHeight = 40.dp)
            .testTag("$chipTagPrefix${filter.id.lowercase(Locale.US)}")
        )
      }
    }
  }
}
