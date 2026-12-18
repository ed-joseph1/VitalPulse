package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AppErrorReporter
import com.example.data.DiagnosticEvent
import com.example.model.ErrorReportCategory
import com.example.model.ErrorReportEntry
import com.example.model.UiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ErrorReporterSheet(
  diagnosticEvents: List<DiagnosticEvent>,
  errorReportsState: UiState<List<ErrorReportEntry>>,
  onDismiss: () -> Unit,
  onClearDiagnostics: () -> Unit,
  onSubmitReport: (ErrorReportCategory, String, String, Boolean) -> Unit,
  onDeleteReport: (String) -> Unit,
) {
  val context = LocalContext.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val reports = (errorReportsState as? UiState.Success)?.data ?: emptyList()

  var category by remember { mutableStateOf(ErrorReportCategory.BUG) }
  var title by remember { mutableStateOf("") }
  var description by remember { mutableStateOf("") }
  var includeDiagnostics by remember { mutableStateOf(true) }
  var validationError by remember { mutableStateOf<String?>(null) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp)
        .padding(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.BugReport,
          contentDescription = "Error reporter",
          tint = MaterialTheme.colorScheme.secondary,
          modifier = Modifier.size(26.dp),
        )
        Column {
          Text("Error Reporter & Diagnostics", style = MaterialTheme.typography.headlineSmall)
          Text(
            text = "${AppErrorReporter.deviceSummary()} · v${AppErrorReporter.appVersionLabel()}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Card(
        colors = CardDefaults.cardColors(
          containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        ),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Recent Diagnostic Events (${diagnosticEvents.size})",
              style = MaterialTheme.typography.titleSmall,
            )
            if (diagnosticEvents.isNotEmpty()) {
              TextButton(onClick = onClearDiagnostics) {
                Text("Clear")
              }
            }
          }

          if (diagnosticEvents.isEmpty()) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = "Healthy",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = "No recent app, sync, or AI errors captured.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          } else {
            val formatter = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
            diagnosticEvents.take(5).forEach { ev ->
              Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(modifier = Modifier.padding(10.dp)) {
                  Text(
                    text = "[${ev.category.label}] ${formatter.format(Date(ev.timestampEpochMs))} · ${ev.message}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text = ev.technicalDetails,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }

          OutlinedButton(
            onClick = {
              val bundle = AppErrorReporter.formatDiagnosticBundle()
              val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "VitalPulse Diagnostics Bundle")
                putExtra(Intent.EXTRA_TEXT, bundle)
              }
              runCatching {
                context.startActivity(Intent.createChooser(shareIntent, "Share VitalPulse Diagnostics"))
              }
            },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("share_diagnostics_button"),
          ) {
            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Export / Share Diagnostic Logs")
          }
        }
      }

      HorizontalDivider()

      Text("Submit an Error Report", style = MaterialTheme.typography.titleMedium)

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        ErrorReportCategory.entries.forEach { cat ->
          FilterChip(
            selected = category == cat,
            onClick = { category = cat },
            label = { Text(cat.label) },
          )
        }
      }

      OutlinedTextField(
        value = title,
        onValueChange = { title = it.take(120); validationError = null },
        label = { Text("Issue Summary") },
        placeholder = { Text("e.g., Watch steps didn't update after workout") },
        singleLine = true,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("error_report_title_input"),
      )

      OutlinedTextField(
        value = description,
        onValueChange = { description = it.take(1000); validationError = null },
        label = { Text("What happened?") },
        placeholder = { Text("Steps to reproduce or expected behavior...") },
        minLines = 3,
        maxLines = 5,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("error_report_description_input"),
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Attach recent diagnostic events",
          style = MaterialTheme.typography.bodyMedium,
        )
        Switch(
          checked = includeDiagnostics,
          onCheckedChange = { includeDiagnostics = it },
        )
      }

      if (validationError != null) {
        Text(
          text = validationError.orEmpty(),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
        )
      }

      Button(
        onClick = {
          if (title.trim().isEmpty() || description.trim().isEmpty()) {
            validationError = "Please enter both an issue summary and description."
            return@Button
          }
          onSubmitReport(category, title.trim(), description.trim(), includeDiagnostics)
          title = ""
          description = ""
        },
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
          .fillMaxWidth()
          .height(50.dp)
          .testTag("submit_error_report_button"),
      ) {
        Text("Submit Report to Cloud")
      }

      if (reports.isNotEmpty()) {
        HorizontalDivider()
        Text("Submitted Reports (${reports.size})", style = MaterialTheme.typography.titleMedium)
        reports.forEach { report ->
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = MaterialTheme.shapes.medium,
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("error_report_card"),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
              ) {
                Text(report.title, style = MaterialTheme.typography.titleSmall)
                Text(
                  text = "${report.categoryEnum().label} · ${report.status}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.primary,
                )
                Text(
                  text = report.description,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              IconButton(onClick = { onDeleteReport(report.id) }) {
                Icon(
                  imageVector = Icons.Rounded.DeleteOutline,
                  contentDescription = "Delete error report",
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }
    }
  }
}
