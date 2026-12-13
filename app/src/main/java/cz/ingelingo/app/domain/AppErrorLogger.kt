package cz.ingelingo.app.domain

import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Lightweight in-memory error ring buffer + crash file logger for attaching diagnostic
 * error details to user GitHub feedback reports (no external telemetry or backend required).
 */
object AppErrorLogger {

    private const val MAX_MEMORY_ENTRIES = 15
    private const val MAX_CRASH_FILE_BYTES = 4096
    private const val CRASH_FILE_NAME = "last_crash.log"

    private val lock = Any()
    private val memoryEntries = ArrayDeque<String>(MAX_MEMORY_ENTRIES)
    private val timeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

    @Volatile
    private var crashHandlerInstalled = false

    fun installCrashHandler(context: Context) {
        if (crashHandlerInstalled) return
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val sw = StringWriter()
                PrintWriter(sw).use { pw ->
                    pw.println("[CRASH ${formatTimestamp(System.currentTimeMillis())}] thread=${thread.name}")
                    throwable.printStackTrace(pw)
                }
                val trimmed = sw.toString().take(MAX_CRASH_FILE_BYTES)
                File(appContext.filesDir, CRASH_FILE_NAME).writeText(trimmed, Charsets.UTF_8)
            }
            previous?.uncaughtException(thread, throwable)
        }
        crashHandlerInstalled = true
    }

    fun record(tag: String, message: String, throwable: Throwable? = null) {
        val ts = formatTimestamp(System.currentTimeMillis())
        val entry = buildString {
            append('[').append(ts).append("] ").append(tag).append(": ").append(message)
            if (throwable != null) {
                append(" (")
                append(throwable::class.java.simpleName)
                throwable.message?.takeIf { it.isNotBlank() }?.let { msg ->
                    append(": ").append(msg.take(160))
                }
                append(')')
            }
        }
        synchronized(lock) {
            if (memoryEntries.size >= MAX_MEMORY_ENTRIES) {
                memoryEntries.removeFirst()
            }
            memoryEntries.addLast(entry)
        }
    }

    fun collectRecentLog(context: Context, maxChars: Int = 1800): String? {
        val crashText = runCatching {
            val file = File(context.filesDir, CRASH_FILE_NAME)
            if (file.isFile) file.readText(Charsets.UTF_8).trim() else ""
        }.getOrDefault("")

        val buffered = synchronized(lock) {
            memoryEntries.toList()
        }

        if (crashText.isBlank() && buffered.isEmpty()) {
            return null
        }

        val combined = buildString {
            if (crashText.isNotBlank()) {
                append("--- Poslední pád aplikace ---\n")
                append(crashText)
            }
            if (buffered.isNotEmpty()) {
                if (isNotEmpty()) append("\n\n")
                append("--- Nedávné zachycené chyby ---\n")
                buffered.forEachIndexed { idx, line ->
                    if (idx > 0) append('\n')
                    append(line)
                }
            }
        }.trim()

        if (combined.isEmpty()) return null
        return if (combined.length <= maxChars) {
            combined
        } else {
            combined.takeLast(maxChars).let { "...\n$it" }
        }
    }

    fun clearLastCrash(context: Context) {
        runCatching {
            File(context.filesDir, CRASH_FILE_NAME).delete()
        }
    }

    fun clearAllLogs(context: Context) {
        synchronized(lock) {
            memoryEntries.clear()
        }
        clearLastCrash(context)
    }

    private fun formatTimestamp(millis: Long): String = synchronized(lock) {
        timeFormat.format(Date(millis))
    }
}
