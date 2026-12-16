package com.example.diagnostics

import android.content.Context
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Lightweight thread-safe diagnostic logger that records playback, WebView lifecycle,
 * resize/mode transitions, and JavaScript events both in memory (for instant copy/view)
 * and into a persistent text file (`smart_media_debug_log.txt`) on app storage.
 */
object PlaybackDiagnostics {

    private const val MAX_LINES = 300
    private const val LOG_FILE_NAME = "smart_media_debug_log.txt"

    private val lock = Any()
    private val lines = ArrayDeque<String>(MAX_LINES)
    private val ioExecutor = Executors.newSingleThreadExecutor()
    private val timeFormat = ThreadLocal.withInitial {
        SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
    }

    @Volatile
    private var logFile: File? = null

    private val _entries = MutableStateFlow<List<String>>(emptyList())
    val entries: StateFlow<List<String>> = _entries.asStateFlow()

    fun init(context: Context) {
        if (logFile != null) return
        val baseDir = context.getExternalFilesDir(null) ?: context.filesDir
        val file = File(baseDir, LOG_FILE_NAME)
        logFile = file

        ioExecutor.execute {
            try {
                if (file.exists() && file.length() > 256 * 1024) {
                    val tail = file.readLines().takeLast(120).joinToString("\n")
                    file.writeText(tail + "\n")
                }
            } catch (_: Exception) {
            }
        }

        log(
            "SYS",
            "Session start | Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) | ${Build.MANUFACTURER} ${Build.MODEL}",
        )
    }

    fun log(tag: String, message: String) {
        val timestamp = timeFormat.get()?.format(Date()).orEmpty()
        val entry = "$timestamp [$tag] $message"
        val snapshot: List<String>
        synchronized(lock) {
            if (lines.size >= MAX_LINES) {
                lines.removeFirst()
            }
            lines.addLast(entry)
            snapshot = lines.toList()
        }
        _entries.value = snapshot

        val target = logFile ?: return
        ioExecutor.execute {
            try {
                target.appendText(entry + "\n")
            } catch (_: Exception) {
            }
        }
    }

    fun getFullLogText(): String {
        val memoryText = synchronized(lock) { lines.joinToString("\n") }
        if (memoryText.isNotBlank()) return memoryText
        return try {
            logFile?.takeIf { it.exists() }?.readText().orEmpty()
        } catch (_: Exception) {
            ""
        }
    }

    fun getLogFilePath(): String {
        return logFile?.absolutePath.orEmpty()
    }

    fun clear() {
        synchronized(lock) {
            lines.clear()
        }
        _entries.value = emptyList()
        val target = logFile ?: return
        ioExecutor.execute {
            try {
                target.writeText("")
            } catch (_: Exception) {
            }
        }
        log("SYS", "Log cleared")
    }
}
