package com.example.export

import com.example.data.local.CallEntity
import com.example.integrations.BusinessLineId
import com.example.integrations.BusinessPhonesConfig
import com.example.scheduling.ScheduledCall
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CallExporter {

  private val CSV_HEADERS = listOf(
    "Call ID",
    "Caller Name",
    "Caller Number",
    "Business Line",
    "Status",
    "Urgency",
    "Topic",
    "Timestamp",
    "Duration (s)",
    "Customer Question",
    "AI Response",
    "Summary",
    "Escalated"
  )

  fun suggestCsvFilename(nowMillis: Long = System.currentTimeMillis()): String {
    val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date(nowMillis))
    return "ocean_tide_calls_$stamp.csv"
  }

  fun buildCsv(
    calls: List<CallEntity>,
    phonesConfig: BusinessPhonesConfig = BusinessPhonesConfig()
  ): String {
    val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    val sb = StringBuilder()
    sb.append(CSV_HEADERS.joinToString(",") { escapeCsvField(it) })
    sb.append('\n')

    for (call in calls) {
      val lineId = if (call.receivingLine.equals(BusinessLineId.PHONE_2.id, ignoreCase = true)) {
        BusinessLineId.PHONE_2.id
      } else {
        BusinessLineId.PHONE_1.id
      }
      val lineLabel = phonesConfig.displayLabelFor(lineId)
      val formattedDate = dateFormat.format(Date(call.timestamp))
      val row = listOf(
        call.id.toString(),
        call.callerName,
        call.callerNumber,
        lineLabel,
        call.status,
        call.urgency,
        call.topic,
        formattedDate,
        call.durationSeconds.toString(),
        call.customerQuestion,
        call.aiResponse,
        call.summary,
        (call.isEscalated || call.status == "ESCALATED").toString()
      )
      sb.append(row.joinToString(",") { escapeCsvField(it) })
      sb.append('\n')
    }
    return sb.toString()
  }

  fun escapeCsvField(raw: String): String {
    val normalized = raw
      .replace("\r\n", " ")
      .replace('\n', ' ')
      .replace('\r', ' ')
    val escaped = normalized.replace("\"", "\"\"")
    return "\"$escaped\""
  }

  fun buildTextDigest(
    calls: List<CallEntity>,
    scheduledCalls: List<ScheduledCall> = emptyList(),
    phonesConfig: BusinessPhonesConfig = BusinessPhonesConfig(),
    title: String = "Ocean Tide Drop AI Surfer — Call Export"
  ): String {
    val dateFormat = SimpleDateFormat("MMM d, yyyy h:mm a", Locale.US)
    val pending = calls.count { it.status == "PENDING_REVIEW" }
    val escalated = calls.count { it.status == "ESCALATED" || it.isEscalated }
    val reviewed = calls.count { it.status == "REVIEWED" }
    val phone1Count = calls.count { !it.receivingLine.equals(BusinessLineId.PHONE_2.id, ignoreCase = true) }
    val phone2Count = calls.count { it.receivingLine.equals(BusinessLineId.PHONE_2.id, ignoreCase = true) }

    return buildString {
      appendLine(title)
      appendLine("Generated: ${dateFormat.format(Date())}")
      appendLine("------------------------------------------------------------")
      appendLine("Total Calls: ${calls.size} | Pending: $pending | Escalated: $escalated | Reviewed: $reviewed")
      appendLine("2-Phone Split: Phone 1 (${phonesConfig.phone1Label}) = $phone1Count | Phone 2 (${phonesConfig.phone2Label}) = $phone2Count")
      if (scheduledCalls.isNotEmpty()) {
        appendLine("Scheduled Callbacks: ${scheduledCalls.size}")
      }
      appendLine()
      if (calls.isEmpty()) {
        appendLine("No matching calls in current view.")
      } else {
        calls.forEachIndexed { index, call ->
          val lineLabel = phonesConfig.displayLabelFor(call.receivingLine)
          appendLine("${index + 1}. ${call.callerName} (${call.callerNumber}) [$lineLabel]")
          appendLine("   Time: ${dateFormat.format(Date(call.timestamp))} | ${call.durationSeconds}s | ${call.status} | ${call.urgency}")
          if (call.customerQuestion.isNotBlank()) {
            appendLine("   Asked: ${call.customerQuestion}")
          }
          if (call.summary.isNotBlank()) {
            appendLine("   AI Summary: ${call.summary}")
          }
          appendLine()
        }
      }
    }.trimEnd()
  }
}
