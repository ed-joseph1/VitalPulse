package com.example.data

import android.os.Build
import com.example.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class DiagnosticCategory(val label: String) {
  FIRESTORE("Database"),
  SMARTWATCH_SYNC("Smartwatch Sync"),
  AI_COACH("AI Coach"),
  AUTH("Authentication"),
  APP("App"),
}

data class DiagnosticEvent(
  val id: String = UUID.randomUUID().toString(),
  val timestampEpochMs: Long = System.currentTimeMillis(),
  val category: DiagnosticCategory,
  val message: String,
  val technicalDetails: String,
)

/**
 * Thread-safe diagnostic ring buffer capturing non-PII app, sync, Firestore, and AI errors
 * so users can inspect failures or bundle them into an error report.
 */
object AppErrorReporter {
  private const val MAX_EVENTS = 50
  private val _events = MutableStateFlow<List<DiagnosticEvent>>(emptyList())
  val events: StateFlow<List<DiagnosticEvent>> = _events.asStateFlow()

  fun record(
    category: DiagnosticCategory,
    message: String,
    throwable: Throwable? = null,
    extraContext: String? = null,
  ) {
    val detailBuilder = StringBuilder()
    if (!extraContext.isNullOrBlank()) {
      detailBuilder.append(extraContext).append(" | ")
    }
    if (throwable != null) {
      detailBuilder.append(throwable::class.java.simpleName)
        .append(": ")
        .append(throwable.localizedMessage ?: throwable.toString())
    } else {
      detailBuilder.append(message)
    }

    val event = DiagnosticEvent(
      category = category,
      message = message.take(240),
      technicalDetails = detailBuilder.toString().take(500),
    )

    _events.update { current ->
      (listOf(event) + current).take(MAX_EVENTS)
    }
  }

  fun clear() {
    _events.value = emptyList()
  }

  fun deviceSummary(): String =
    "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT})".take(80)

  fun appVersionLabel(): String = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})".take(40)

  fun formatDiagnosticBundle(): String {
    val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    val header = "Device: ${deviceSummary()}\nApp: ${appVersionLabel()}\nEvents: ${_events.value.size}\n"
    val body = _events.value.take(15).joinToString("\n") { ev ->
      "[${formatter.format(Date(ev.timestampEpochMs))}] [${ev.category.name}] ${ev.message} -> ${ev.technicalDetails}"
    }
    return (header + body).take(3800)
  }
}
