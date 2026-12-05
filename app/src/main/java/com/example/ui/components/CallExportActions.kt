package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.CallEntity
import com.example.export.CallExporter
import com.example.integrations.BusinessPhonesConfig
import com.example.scheduling.ScheduledCall
import com.example.ui.theme.OceanTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun CallExportActionsCard(
  calls: List<CallEntity>,
  scheduledCalls: List<ScheduledCall> = emptyList(),
  phonesConfig: BusinessPhonesConfig = BusinessPhonesConfig(),
  onExportMessage: (String) -> Unit = {},
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val colors = OceanTheme.colors
  val scope = rememberCoroutineScope()

  val csvDocumentLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("text/csv")
  ) { uri ->
    if (uri == null) return@rememberLauncherForActivityResult
    scope.launch {
      val csvContent = CallExporter.buildCsv(calls, phonesConfig)
      val writeResult = withContext(Dispatchers.IO) {
        runCatching {
          context.contentResolver.openOutputStream(uri)?.use { stream ->
            stream.write(csvContent.toByteArray(Charsets.UTF_8))
            stream.flush()
          } ?: error("Unable to open destination file.")
        }
      }
      val msg = if (writeResult.isSuccess) {
        "Exported ${calls.size} call log(s) to CSV!"
      } else {
        "CSV export failed: ${writeResult.exceptionOrNull()?.localizedMessage ?: "Unknown error"}"
      }
      Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
      onExportMessage(msg)
    }
  }

  Card(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = colors.deepBlue.copy(alpha = 0.92f)),
    border = BorderStroke(1.dp, colors.teal.copy(alpha = 0.45f)),
    modifier = modifier
      .fillMaxWidth()
      .testTag("call_export_card")
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Export Call Logs & Reports",
            color = colors.textPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp
          )
          Text(
            text = "${calls.size} call(s) ready • Zero-permission CSV save or share digest",
            color = colors.textSecondary,
            fontSize = 11.sp
          )
        }
        IconButton(
          onClick = {
            val digest = CallExporter.buildTextDigest(calls, scheduledCalls, phonesConfig)
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Ocean Tide Call Report", digest))
            val msg = "Copied call digest (${calls.size} calls) to clipboard."
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            onExportMessage(msg)
          },
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("copy_calls_digest_button")
        ) {
          Icon(
            imageVector = Icons.Default.ContentCopy,
            contentDescription = "Copy call report to clipboard",
            tint = colors.cyan
          )
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Button(
          onClick = {
            csvDocumentLauncher.launch(CallExporter.suggestCsvFilename())
          },
          enabled = calls.isNotEmpty(),
          colors = ButtonDefaults.buttonColors(containerColor = colors.turquoise),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .weight(1f)
            .defaultMinSize(minHeight = 48.dp)
            .testTag("export_csv_button")
        ) {
          Icon(
            imageVector = Icons.Default.FileDownload,
            contentDescription = null,
            tint = colors.abyss,
            modifier = Modifier.size(16.dp)
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "Save CSV",
            color = colors.abyss,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
          )
        }

        OutlinedButton(
          onClick = {
            val digest = CallExporter.buildTextDigest(calls, scheduledCalls, phonesConfig)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
              type = "text/plain"
              putExtra(Intent.EXTRA_SUBJECT, "Ocean Tide Drop AI Call Report (${calls.size} calls)")
              putExtra(Intent.EXTRA_TEXT, digest)
            }
            try {
              context.startActivity(Intent.createChooser(shareIntent, "Share Call Export Report"))
            } catch (_: Exception) {
              val msg = "No share target available."
              Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
              onExportMessage(msg)
            }
          },
          border = BorderStroke(1.dp, colors.cyan.copy(alpha = 0.6f)),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .weight(1f)
            .defaultMinSize(minHeight = 48.dp)
            .testTag("share_calls_summary_button")
        ) {
          Icon(
            imageVector = Icons.Default.Share,
            contentDescription = null,
            tint = colors.cyan,
            modifier = Modifier.size(16.dp)
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "Share Report",
            color = colors.cyan,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
          )
        }
      }
    }
  }
}

@Composable
fun rememberCsvExportTrigger(
  calls: List<CallEntity>,
  phonesConfig: BusinessPhonesConfig,
  onResultMessage: (String) -> Unit
): () -> Unit {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val launcher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("text/csv")
  ) { uri ->
    if (uri == null) return@rememberLauncherForActivityResult
    scope.launch {
      val csvContent = CallExporter.buildCsv(calls, phonesConfig)
      val writeResult = withContext(Dispatchers.IO) {
        runCatching {
          context.contentResolver.openOutputStream(uri)?.use { stream ->
            stream.write(csvContent.toByteArray(Charsets.UTF_8))
            stream.flush()
          } ?: error("Unable to open destination file.")
        }
      }
      val msg = if (writeResult.isSuccess) {
        "Exported ${calls.size} call log(s) to CSV!"
      } else {
        "CSV export failed: ${writeResult.exceptionOrNull()?.localizedMessage ?: "Unknown error"}"
      }
      Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
      onResultMessage(msg)
    }
  }
  return {
    if (calls.isEmpty()) {
      onResultMessage("No call logs match the current filter to export.")
    } else {
      launcher.launch(CallExporter.suggestCsvFilename())
    }
  }
}
