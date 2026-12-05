package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PersonPin
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.CallEntity
import com.example.tags.ContactTagPresets
import com.example.tags.ContactTagsStore
import com.example.ui.input.deduplicateHardwareKeyEvents
import com.example.ui.input.rememberDeduplicatedOnValueChange
import com.example.ui.theme.OceanTheme
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ContactTagsRow(
  call: CallEntity,
  tags: List<String>,
  onAddTag: ((String) -> Unit)? = null,
  onRemoveTag: ((String) -> Unit)? = null,
  modifier: Modifier = Modifier,
  tagPrefix: String = "contact_tags_${call.id}"
) {
  val colors = OceanTheme.colors
  var showAddDialog by remember { mutableStateOf(false) }

  FlowRow(
    modifier = modifier
      .fillMaxWidth()
      .testTag(tagPrefix),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    tags.forEach { tag ->
      val safeSlug = tag.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_")
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = colors.turquoise.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, colors.turquoise.copy(alpha = 0.45f)),
        modifier = Modifier.testTag("${tagPrefix}_chip_$safeSlug")
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.padding(start = 8.dp, end = if (onRemoveTag != null) 2.dp else 8.dp, top = 2.dp, bottom = 2.dp)
        ) {
          Icon(
            imageVector = Icons.Default.Sell,
            contentDescription = null,
            tint = colors.turquoise,
            modifier = Modifier.size(12.dp)
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = tag,
            color = colors.textPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
          )
          if (onRemoveTag != null) {
            IconButton(
              onClick = { onRemoveTag(tag) },
              modifier = Modifier
                .size(28.dp)
                .testTag("${tagPrefix}_remove_$safeSlug")
            ) {
              Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Remove $tag tag",
                tint = colors.textSecondary,
                modifier = Modifier.size(13.dp)
              )
            }
          }
        }
      }
    }

    if (onAddTag != null) {
      Surface(
        onClick = { showAddDialog = true },
        shape = RoundedCornerShape(10.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.teal.copy(alpha = 0.55f)),
        modifier = Modifier
          .defaultMinSize(minHeight = 32.dp)
          .testTag("add_contact_tag_button_${call.id}")
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
        ) {
          Icon(
            imageVector = Icons.Default.Add,
            contentDescription = "Add contact tag for ${call.callerName}",
            tint = colors.cyan,
            modifier = Modifier.size(13.dp)
          )
          Spacer(modifier = Modifier.width(3.dp))
          Text(
            text = "Tag Contact",
            color = colors.cyan,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
          )
        }
      }
    }
  }

  if (showAddDialog && onAddTag != null) {
    AddContactTagDialog(
      callerName = call.callerName,
      callerNumber = call.callerNumber,
      existingTags = tags,
      onAddTag = { tag ->
        onAddTag(tag)
        showAddDialog = false
      },
      onDismiss = { showAddDialog = false }
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddContactTagDialog(
  callerName: String,
  callerNumber: String,
  existingTags: List<String>,
  onAddTag: (String) -> Unit,
  onDismiss: () -> Unit
) {
  val colors = OceanTheme.colors
  var customTagInput by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.deduplicateHardwareKeyEvents(),
    containerColor = colors.deepBlue,
    title = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = Icons.Default.PersonPin,
          contentDescription = null,
          tint = colors.turquoise,
          modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column {
          Text(
            text = "Tag Contact",
            color = colors.textPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp
          )
          Text(
            text = "$callerName ($callerNumber)",
            color = colors.cyan,
            fontSize = 11.sp
          )
        }
      }
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .testTag("add_contact_tag_dialog"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Text(
          text = "QUICK CONTACT TAGS",
          color = colors.cyan,
          fontSize = 10.sp,
          fontWeight = FontWeight.ExtraBold,
          letterSpacing = 0.8.sp
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          ContactTagPresets.defaults.forEach { preset ->
            val alreadyAssigned = existingTags.any { it.equals(preset, ignoreCase = true) }
            val safeSlug = preset.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_")
            FilterChip(
              selected = alreadyAssigned,
              onClick = { if (!alreadyAssigned) onAddTag(preset) },
              label = { Text(preset, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = colors.turquoise,
                selectedLabelColor = colors.abyss,
                containerColor = colors.card,
                labelColor = colors.textPrimary
              ),
              modifier = Modifier.testTag("preset_contact_tag_$safeSlug")
            )
          }
        }

        val deduplicatedCustomTagChange = rememberDeduplicatedOnValueChange(customTagInput) { customTagInput = it }
        OutlinedTextField(
          value = customTagInput,
          onValueChange = deduplicatedCustomTagChange,
          label = { Text("Custom Contact Tag", fontSize = 12.sp) },
          placeholder = { Text("e.g. Surf Shop Owner, Referral", fontSize = 11.sp) },
          singleLine = true,
          keyboardOptions = KeyboardOptions(
            imeAction = ImeAction.Done,
            autoCorrectEnabled = false
          ),
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = colors.turquoise,
            unfocusedBorderColor = colors.teal,
            focusedTextColor = colors.textPrimary,
            unfocusedTextColor = colors.textPrimary
          ),
          modifier = Modifier
            .fillMaxWidth()
            .deduplicateHardwareKeyEvents()
            .testTag("custom_contact_tag_input")
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val clean = ContactTagsStore.sanitizeTag(customTagInput)
          if (clean.isNotBlank()) {
            onAddTag(clean)
          }
        },
        enabled = customTagInput.trim().isNotBlank(),
        colors = ButtonDefaults.buttonColors(containerColor = colors.turquoise),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
          .defaultMinSize(minHeight = 48.dp)
          .testTag("save_custom_contact_tag_button")
      ) {
        Text("Add Tag", color = colors.abyss, fontWeight = FontWeight.Bold)
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
      ) {
        Text("Close", color = colors.textSecondary)
      }
    }
  )
}

@Composable
fun ContactTagFilterBar(
  selectedTag: String?,
  tagsByKey: Map<String, List<String>>,
  calls: List<CallEntity>,
  onSelectTag: (String?) -> Unit,
  modifier: Modifier = Modifier,
  chipTagPrefix: String = "contact_tag_filter_chip_",
  containerColor: Color = OceanTheme.colors.deepBlue,
  showHeader: Boolean = true
) {
  val colors = OceanTheme.colors
  val allTags = remember(tagsByKey) { ContactTagsStore.allDistinctTags(tagsByKey) }
  val tagCounts = remember(calls, tagsByKey, allTags) {
    allTags.associateWith { tag ->
      calls.count { call ->
        ContactTagsStore.tagsForCall(tagsByKey, call).any { it.equals(tag, ignoreCase = true) }
      }
    }
  }
  val visibleTags = remember(allTags, tagCounts, selectedTag) {
    allTags.filter { tag ->
      (tagCounts[tag] ?: 0) > 0 ||
        tag.equals(selectedTag, ignoreCase = true) ||
        tag in listOf("VIP", "Hot Lead", "Repeat Caller", "Follow-Up")
    }
  }

  Column(modifier = modifier.fillMaxWidth()) {
    if (showHeader) {
      Text(
        text = "CONTACT TAGS",
        color = colors.cyan,
        fontSize = 10.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 1.sp,
        modifier = Modifier.padding(bottom = 4.dp)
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
        selected = selectedTag == null,
        onClick = { onSelectTag(null) },
        label = {
          Text(
            text = "All Contacts",
            fontSize = 11.sp,
            fontWeight = if (selectedTag == null) FontWeight.Bold else FontWeight.Normal
          )
        },
        colors = FilterChipDefaults.filterChipColors(
          selectedContainerColor = colors.turquoise,
          selectedLabelColor = colors.abyss,
          containerColor = containerColor,
          labelColor = colors.textPrimary
        ),
        border = BorderStroke(
          width = 1.dp,
          color = if (selectedTag == null) Color.Transparent else colors.teal.copy(alpha = 0.45f)
        ),
        modifier = Modifier.testTag("${chipTagPrefix}all")
      )

      visibleTags.forEach { tag ->
        val count = tagCounts[tag] ?: 0
        val isSelected = selectedTag.equals(tag, ignoreCase = true)
        val safeSlug = tag.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_")
        FilterChip(
          selected = isSelected,
          onClick = { onSelectTag(if (isSelected) null else tag) },
          leadingIcon = {
            Icon(
              imageVector = Icons.Default.Sell,
              contentDescription = null,
              modifier = Modifier.size(13.dp),
              tint = if (isSelected) colors.abyss else colors.turquoise
            )
          },
          label = {
            Text(
              text = if (count > 0) "$tag ($count)" else tag,
              fontSize = 11.sp,
              fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
            )
          },
          colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = colors.turquoise,
            selectedLabelColor = colors.abyss,
            containerColor = containerColor,
            labelColor = colors.textPrimary
          ),
          border = BorderStroke(
            width = 1.dp,
            color = if (isSelected) Color.Transparent else colors.teal.copy(alpha = 0.45f)
          ),
          modifier = Modifier.testTag("$chipTagPrefix$safeSlug")
        )
      }
    }
  }
}
