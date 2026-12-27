package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import com.example.ui.input.deduplicateHardwareKeyEvents
import com.example.ui.input.rememberDeduplicatedOnValueChange
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.CallEntity
import com.example.integrations.BusinessLineId
import com.example.integrations.BusinessPhonesConfig
import com.example.scheduling.CallSchedulerManager
import com.example.scheduling.ScheduledCall
import com.example.scheduling.ScheduledCallStatus
import com.example.ui.theme.OceanTheme
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Composable
fun CallScheduleSection(
  scheduledCalls: List<ScheduledCall>,
  phonesConfig: BusinessPhonesConfig,
  onOpenNewSchedule: () -> Unit,
  onMarkCompleted: (String) -> Unit,
  onCancelScheduled: (String) -> Unit,
  onDeleteScheduled: (String) -> Unit,
  modifier: Modifier = Modifier
) {
  val colors = OceanTheme.colors
  val upcomingCount = remember(scheduledCalls) {
    scheduledCalls.count { it.status == ScheduledCallStatus.UPCOMING }
  }

  Column(
    modifier = modifier
      .fillMaxWidth()
      .testTag("scheduled_calls_section"),
    verticalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    Card(
      shape = RoundedCornerShape(18.dp),
      colors = CardDefaults.cardColors(containerColor = colors.deepBlue.copy(alpha = 0.92f)),
      border = BorderStroke(1.dp, colors.turquoise.copy(alpha = 0.45f)),
      modifier = Modifier.fillMaxWidth()
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Surface(
          shape = CircleShape,
          color = colors.cyan.copy(alpha = 0.18f),
          modifier = Modifier.size(40.dp)
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Default.EventAvailable,
              contentDescription = "Scheduled Callbacks",
              tint = colors.cyan,
              modifier = Modifier.size(22.dp)
            )
          }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Call Scheduling & Callbacks",
            color = colors.textPrimary,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 15.sp
          )
          Text(
            text = "$upcomingCount upcoming • WorkManager alert + Calendar export",
            color = colors.textSecondary,
            fontSize = 11.sp
          )
        }
        Button(
          onClick = onOpenNewSchedule,
          colors = ButtonDefaults.buttonColors(containerColor = colors.turquoise),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .testTag("schedule_call_button")
        ) {
          Icon(
            imageVector = Icons.Default.Add,
            contentDescription = null,
            tint = colors.abyss,
            modifier = Modifier.size(16.dp)
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = "Schedule",
            color = colors.abyss,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
          )
        }
      }
    }

    if (scheduledCalls.isEmpty()) {
      Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = colors.deepBlue.copy(alpha = 0.8f)),
        border = BorderStroke(1.dp, colors.teal.copy(alpha = 0.35f)),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("scheduled_calls_empty_state")
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(20.dp),
          horizontalAlignment = Alignment.CenterHorizontally
        ) {
          Icon(
            imageVector = Icons.Default.Schedule,
            contentDescription = null,
            tint = colors.cyan,
            modifier = Modifier.size(30.dp)
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = "No Scheduled Callbacks Yet",
            color = colors.textPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp
          )
          Text(
            text = "Tap 'Schedule' above or on any call card to queue a callback reminder and add it to your Calendar.",
            color = colors.textSecondary,
            fontSize = 11.sp
          )
        }
      }
    } else {
      scheduledCalls.forEach { item ->
        ScheduledCallItemCard(
          item = item,
          phonesConfig = phonesConfig,
          onMarkCompleted = { onMarkCompleted(item.id) },
          onCancel = { onCancelScheduled(item.id) },
          onDelete = { onDeleteScheduled(item.id) }
        )
      }
    }
  }
}

@Composable
fun ScheduledCallItemCard(
  item: ScheduledCall,
  phonesConfig: BusinessPhonesConfig,
  onMarkCompleted: () -> Unit,
  onCancel: () -> Unit,
  onDelete: () -> Unit,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val colors = OceanTheme.colors
  val dateStr = remember(item.scheduledAtMillis) {
    SimpleDateFormat("EEE, MMM d • h:mm a", Locale.getDefault()).format(Date(item.scheduledAtMillis))
  }

  val statusColor = when (item.status) {
    ScheduledCallStatus.UPCOMING -> colors.turquoise
    ScheduledCallStatus.COMPLETED -> colors.seaGreen
    ScheduledCallStatus.CANCELLED -> colors.textSecondary
  }

  Card(
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = colors.deepBlue.copy(alpha = 0.9f)),
    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.5f)),
    modifier = modifier
      .fillMaxWidth()
      .testTag("scheduled_call_item_${item.id}")
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = item.callerName,
            color = colors.textPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Text(
            text = "${item.callerNumber} • $dateStr",
            color = colors.cyan,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
          )
        }
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = statusColor.copy(alpha = 0.18f),
          border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f))
        ) {
          Text(
            text = item.status.label.uppercase(Locale.US),
            color = statusColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
          )
        }
      }

      Spacer(modifier = Modifier.height(6.dp))

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        CallLineBadge(receivingLine = item.receivingLine, phonesConfig = phonesConfig)
        if (item.topic.isNotBlank()) {
          Text(
            text = "Topic: ${item.topic}",
            color = colors.textSecondary,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }

      if (item.notes.isNotBlank()) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = item.notes,
          color = colors.textPrimary,
          fontSize = 12.sp,
          lineHeight = 16.sp
        )
      }

      Spacer(modifier = Modifier.height(10.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Button(
          onClick = {
            try {
              context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${item.callerNumber}")))
            } catch (_: Exception) {}
          },
          colors = ButtonDefaults.buttonColors(containerColor = colors.teal),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier
            .weight(1f)
            .defaultMinSize(minHeight = 48.dp)
            .testTag("scheduled_call_dial_${item.id}")
        ) {
          Icon(imageVector = Icons.Default.Call, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("Call", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }

        OutlinedButton(
          onClick = {
            try {
              val intent = CallSchedulerManager.createCalendarInsertIntent(item, phonesConfig)
              context.startActivity(intent)
            } catch (_: Exception) {}
          },
          border = BorderStroke(1.dp, colors.cyan.copy(alpha = 0.6f)),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier
            .weight(1f)
            .defaultMinSize(minHeight = 48.dp)
            .testTag("scheduled_call_calendar_${item.id}")
        ) {
          Icon(imageVector = Icons.Default.CalendarMonth, contentDescription = null, tint = colors.cyan, modifier = Modifier.size(14.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("Calendar", color = colors.cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }

        if (item.status == ScheduledCallStatus.UPCOMING) {
          IconButton(
            onClick = onMarkCompleted,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("scheduled_call_done_${item.id}")
          ) {
            Icon(
              imageVector = Icons.Default.Check,
              contentDescription = "Mark callback completed",
              tint = colors.seaGreen
            )
          }
          IconButton(
            onClick = onCancel,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("scheduled_call_cancel_${item.id}")
          ) {
            Icon(
              imageVector = Icons.Default.Close,
              contentDescription = "Cancel callback",
              tint = colors.sunsetOrange
            )
          }
        } else {
          IconButton(
            onClick = onDelete,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("scheduled_call_delete_${item.id}")
          ) {
            Icon(
              imageVector = Icons.Default.DeleteOutline,
              contentDescription = "Delete scheduled callback",
              tint = colors.coralAlert
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleCallDialog(
  initialCall: CallEntity? = null,
  phonesConfig: BusinessPhonesConfig,
  onDismiss: () -> Unit,
  onConfirmSchedule: (
    callerName: String,
    callerNumber: String,
    receivingLine: String,
    scheduledAtMillis: Long,
    topic: String,
    notes: String,
    sourceCallId: Long?
  ) -> String?
) {
  val colors = OceanTheme.colors
  var callerName by remember(initialCall) { mutableStateOf(initialCall?.callerName.orEmpty()) }
  var callerNumber by remember(initialCall) { mutableStateOf(initialCall?.callerNumber.orEmpty()) }
  var selectedLine by remember(initialCall) {
    mutableStateOf(
      if (initialCall?.receivingLine.equals(BusinessLineId.PHONE_2.id, ignoreCase = true)) {
        BusinessLineId.PHONE_2.id
      } else {
        phonesConfig.activeDeviceLine.id
      }
    )
  }
  var topic by remember(initialCall) {
    mutableStateOf(initialCall?.topic?.ifBlank { "Callback" } ?: "Follow-Up Callback")
  }
  var notes by remember(initialCall) {
    mutableStateOf(initialCall?.customerQuestion?.take(120).orEmpty())
  }
  var scheduledMillis by remember {
    mutableLongStateOf(System.currentTimeMillis() + (60L * 60L * 1000L))
  }
  var validationError by remember { mutableStateOf<String?>(null) }
  var showDatePicker by remember { mutableStateOf(false) }
  var showTimePicker by remember { mutableStateOf(false) }
  var showPhoneNumPad by remember { mutableStateOf(false) }
  val keyboardController = LocalSoftwareKeyboardController.current

  val dateText = remember(scheduledMillis) {
    SimpleDateFormat("EEE, MMM d, yyyy", Locale.getDefault()).format(Date(scheduledMillis))
  }
  val timeText = remember(scheduledMillis) {
    SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(scheduledMillis))
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.deduplicateHardwareKeyEvents(),
    containerColor = colors.deepBlue,
    title = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = Icons.Default.EventAvailable,
          contentDescription = null,
          tint = colors.turquoise,
          modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = "Schedule Business Callback",
          color = colors.textPrimary,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 16.sp
        )
      }
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .testTag("schedule_call_dialog"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          val deduplicatedNameChange = rememberDeduplicatedOnValueChange(callerName) {
            callerName = it
            validationError = null
          }
          OutlinedTextField(
            value = callerName,
            onValueChange = deduplicatedNameChange,
            label = { Text("Caller / Client Name", fontSize = 12.sp) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
            colors = OutlinedTextFieldDefaults.colors(
              focusedBorderColor = colors.turquoise,
              unfocusedBorderColor = colors.teal.copy(alpha = 0.5f),
              focusedTextColor = colors.textPrimary,
              unfocusedTextColor = colors.textPrimary
            ),
            modifier = Modifier
              .fillMaxWidth()
              .deduplicateHardwareKeyEvents()
              .testTag("schedule_caller_name_input")
          )

          val deduplicatedPhoneChange = rememberDeduplicatedOnValueChange(callerNumber) {
            callerNumber = it
            validationError = null
          }
          OutlinedTextField(
            value = callerNumber,
            onValueChange = deduplicatedPhoneChange,
            label = { Text("Phone Number", fontSize = 12.sp) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
              keyboardType = KeyboardType.Phone,
              imeAction = ImeAction.Next,
              autoCorrectEnabled = false
            ),
            trailingIcon = {
              NumberPadToggleIconButton(
                isOpen = showPhoneNumPad,
                onToggle = { showPhoneNumPad = !showPhoneNumPad },
                tag = "schedule_phone_numpad_toggle"
              )
            },
            colors = OutlinedTextFieldDefaults.colors(
              focusedBorderColor = colors.turquoise,
              unfocusedBorderColor = colors.teal.copy(alpha = 0.5f),
              focusedTextColor = colors.textPrimary,
              unfocusedTextColor = colors.textPrimary
            ),
            modifier = Modifier
              .fillMaxWidth()
              .deduplicateHardwareKeyEvents()
              .onFocusChanged { if (it.isFocused) keyboardController?.show() }
              .testTag("schedule_caller_phone_input")
          )

          CompactNumericKeypad(
            visible = showPhoneNumPad,
            mode = NumericKeypadMode.PHONE,
            currentValue = callerNumber,
            onValueChange = {
              callerNumber = it
              validationError = null
            },
            onDismiss = { showPhoneNumPad = false },
            tagPrefix = "schedule_caller_phone"
          )

          Text(
            text = "ASSIGNED BUSINESS PHONE",
            color = colors.cyan,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.8.sp
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            listOf(BusinessLineId.PHONE_1, BusinessLineId.PHONE_2).forEach { line ->
              val isSelected = selectedLine == line.id
              FilterChip(
                selected = isSelected,
                onClick = { selectedLine = line.id },
                leadingIcon = {
                  Icon(
                    imageVector = Icons.Default.PhoneAndroid,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = if (isSelected) colors.abyss else colors.cyan
                  )
                },
                label = {
                  Text(
                    text = line.shortLabel,
                    fontSize = 11.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                  )
                },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = colors.turquoise,
                  selectedLabelColor = colors.abyss,
                  containerColor = colors.card,
                  labelColor = colors.textPrimary
                ),
                modifier = Modifier
                  .weight(1f)
                  .defaultMinSize(minHeight = 40.dp)
                  .testTag("schedule_line_${line.id.lowercase(Locale.US)}")
              )
            }
          }

          Text(
            text = "CALLBACK TIME PRESETS",
            color = colors.cyan,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.8.sp
          )
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            FilterChip(
              selected = false,
              onClick = { scheduledMillis = System.currentTimeMillis() + (15L * 60L * 1000L) },
              label = { Text("In 15 min", fontSize = 11.sp) },
              colors = FilterChipDefaults.filterChipColors(
                containerColor = colors.card,
                labelColor = colors.textPrimary
              ),
              modifier = Modifier.testTag("schedule_preset_15m")
            )
            FilterChip(
              selected = false,
              onClick = { scheduledMillis = System.currentTimeMillis() + (60L * 60L * 1000L) },
              label = { Text("In 1 hour", fontSize = 11.sp) },
              colors = FilterChipDefaults.filterChipColors(
                containerColor = colors.card,
                labelColor = colors.textPrimary
              ),
              modifier = Modifier.testTag("schedule_preset_1h")
            )
            FilterChip(
              selected = false,
              onClick = {
                val cal = Calendar.getInstance().apply {
                  add(Calendar.DAY_OF_YEAR, 1)
                  set(Calendar.HOUR_OF_DAY, 9)
                  set(Calendar.MINUTE, 0)
                  set(Calendar.SECOND, 0)
                  set(Calendar.MILLISECOND, 0)
                }
                scheduledMillis = cal.timeInMillis
              },
              label = { Text("Tomorrow 9 AM", fontSize = 11.sp) },
              colors = FilterChipDefaults.filterChipColors(
                containerColor = colors.card,
                labelColor = colors.textPrimary
              ),
              modifier = Modifier.testTag("schedule_preset_tomorrow")
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            OutlinedButton(
              onClick = { showDatePicker = true },
              border = BorderStroke(1.dp, colors.teal.copy(alpha = 0.6f)),
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier
                .weight(1f)
                .defaultMinSize(minHeight = 48.dp)
                .testTag("schedule_pick_date_button")
            ) {
              Icon(imageVector = Icons.Default.CalendarMonth, contentDescription = null, tint = colors.cyan, modifier = Modifier.size(15.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text(dateText, color = colors.textPrimary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            OutlinedButton(
              onClick = { showTimePicker = true },
              border = BorderStroke(1.dp, colors.teal.copy(alpha = 0.6f)),
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier
                .weight(0.85f)
                .defaultMinSize(minHeight = 48.dp)
                .testTag("schedule_pick_time_button")
            ) {
              Icon(imageVector = Icons.Default.AccessTime, contentDescription = null, tint = colors.cyan, modifier = Modifier.size(15.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text(timeText, color = colors.textPrimary, fontSize = 11.sp, maxLines = 1)
            }
          }

          val deduplicatedTopicChange = rememberDeduplicatedOnValueChange(topic) { topic = it }
          OutlinedTextField(
            value = topic,
            onValueChange = deduplicatedTopicChange,
            label = { Text("Topic / Reason", fontSize = 12.sp) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
            colors = OutlinedTextFieldDefaults.colors(
              focusedBorderColor = colors.turquoise,
              unfocusedBorderColor = colors.teal.copy(alpha = 0.5f),
              focusedTextColor = colors.textPrimary,
              unfocusedTextColor = colors.textPrimary
            ),
            modifier = Modifier.fillMaxWidth().deduplicateHardwareKeyEvents()
          )

          val deduplicatedNotesChange = rememberDeduplicatedOnValueChange(notes) { notes = it }
          OutlinedTextField(
            value = notes,
            onValueChange = deduplicatedNotesChange,
            label = { Text("Notes (optional)", fontSize = 12.sp) },
            maxLines = 3,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
            colors = OutlinedTextFieldDefaults.colors(
              focusedBorderColor = colors.turquoise,
              unfocusedBorderColor = colors.teal.copy(alpha = 0.5f),
              focusedTextColor = colors.textPrimary,
              unfocusedTextColor = colors.textPrimary
            ),
            modifier = Modifier.fillMaxWidth().deduplicateHardwareKeyEvents()
          )
        }

        if (!validationError.isNullOrBlank()) {
          Text(
            text = validationError.orEmpty(),
            color = colors.coralAlert,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.testTag("schedule_validation_error")
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val err = onConfirmSchedule(
            callerName,
            callerNumber,
            selectedLine,
            scheduledMillis,
            topic,
            notes,
            initialCall?.id
          )
          if (err == null) {
            onDismiss()
          } else {
            validationError = err
          }
        },
        colors = ButtonDefaults.buttonColors(containerColor = colors.turquoise),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
          .defaultMinSize(minHeight = 48.dp)
          .testTag("confirm_schedule_call_button")
      ) {
        Text("Save Callback", color = colors.abyss, fontWeight = FontWeight.Bold)
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
      ) {
        Text("Cancel", color = colors.textSecondary)
      }
    }
  )

  if (showDatePicker) {
    val currentLocal = Calendar.getInstance().apply { timeInMillis = scheduledMillis }
    val utcInit = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
      set(
        currentLocal.get(Calendar.YEAR),
        currentLocal.get(Calendar.MONTH),
        currentLocal.get(Calendar.DAY_OF_MONTH),
        0,
        0,
        0
      )
      set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = utcInit)

    DatePickerDialog(
      onDismissRequest = { showDatePicker = false },
      colors = DatePickerDefaults.colors(containerColor = colors.deepBlue),
      confirmButton = {
        Button(
          onClick = {
            val selectedUtc = datePickerState.selectedDateMillis
            if (selectedUtc != null) {
              val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                timeInMillis = selectedUtc
              }
              val merged = Calendar.getInstance().apply {
                timeInMillis = scheduledMillis
                set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
                set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
                set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
              }
              scheduledMillis = merged.timeInMillis
              validationError = null
            }
            showDatePicker = false
          },
          colors = ButtonDefaults.buttonColors(containerColor = colors.turquoise)
        ) {
          Text("Set Date", color = colors.abyss, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showDatePicker = false }) {
          Text("Cancel", color = colors.textSecondary)
        }
      }
    ) {
      DatePicker(
        state = datePickerState,
        colors = DatePickerDefaults.colors(
          containerColor = colors.deepBlue,
          titleContentColor = colors.textPrimary,
          headlineContentColor = colors.turquoise,
          weekdayContentColor = colors.cyan,
          dayContentColor = colors.textPrimary,
          selectedDayContentColor = colors.abyss,
          selectedDayContainerColor = colors.turquoise,
          todayContentColor = colors.turquoise,
          todayDateBorderColor = colors.turquoise
        )
      )
    }
  }

  if (showTimePicker) {
    val currentLocal = Calendar.getInstance().apply { timeInMillis = scheduledMillis }
    val timePickerState = rememberTimePickerState(
      initialHour = currentLocal.get(Calendar.HOUR_OF_DAY),
      initialMinute = currentLocal.get(Calendar.MINUTE),
      is24Hour = false
    )
    AlertDialog(
      onDismissRequest = { showTimePicker = false },
      modifier = Modifier.deduplicateHardwareKeyEvents(),
      containerColor = colors.deepBlue,
      title = {
        Text(
          text = "Select Callback Time",
          color = colors.textPrimary,
          fontWeight = FontWeight.Bold,
          fontSize = 16.sp
        )
      },
      text = {
        Box(
          modifier = Modifier.fillMaxWidth(),
          contentAlignment = Alignment.Center
        ) {
          TimePicker(
            state = timePickerState,
            colors = TimePickerDefaults.colors(
              clockDialColor = colors.card,
              clockDialSelectedContentColor = colors.abyss,
              clockDialUnselectedContentColor = colors.textPrimary,
              selectorColor = colors.turquoise,
              periodSelectorSelectedContainerColor = colors.turquoise,
              periodSelectorSelectedContentColor = colors.abyss,
              periodSelectorUnselectedContainerColor = colors.card,
              periodSelectorUnselectedContentColor = colors.textPrimary,
              timeSelectorSelectedContainerColor = colors.turquoise,
              timeSelectorSelectedContentColor = colors.abyss,
              timeSelectorUnselectedContainerColor = colors.card,
              timeSelectorUnselectedContentColor = colors.textPrimary
            )
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val merged = Calendar.getInstance().apply {
              timeInMillis = scheduledMillis
              set(Calendar.HOUR_OF_DAY, timePickerState.hour)
              set(Calendar.MINUTE, timePickerState.minute)
              set(Calendar.SECOND, 0)
              set(Calendar.MILLISECOND, 0)
            }
            scheduledMillis = merged.timeInMillis
            validationError = null
            showTimePicker = false
          },
          colors = ButtonDefaults.buttonColors(containerColor = colors.turquoise)
        ) {
          Text("Set Time", color = colors.abyss, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showTimePicker = false }) {
          Text("Cancel", color = colors.textSecondary)
        }
      }
    )
  }
}
