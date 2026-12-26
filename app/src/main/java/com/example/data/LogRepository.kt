package com.example.data

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

data class LogEntry(
    val level: String,
    val timestampMillis: Long,
    val tag: String,
    val message: String
)

class LogRepository private constructor(context: Context) {
    private val logFile = File(context.applicationContext.filesDir, "fmd_logs.json")
    private val gson = Gson()
    private val lock = Any()

    private val _logs = MutableStateFlow(loadLogs())
    val logs: StateFlow<List<LogEntry>> = _logs.asStateFlow()

    fun add(level: String, tag: String, message: String) {
        val entry = LogEntry(level, System.currentTimeMillis(), tag, message)
        synchronized(lock) {
            val updated = (listOf(entry) + _logs.value).take(MAX_ENTRIES)
            _logs.value = updated
            runCatching {
                logFile.writeText(gson.toJson(updated))
            }
        }
        when (level) {
            "ERROR" -> Log.e(tag, message)
            "WARN" -> Log.w(tag, message)
            "INFO" -> Log.i(tag, message)
            else -> Log.d(tag, message)
        }
    }

    fun clear() {
        synchronized(lock) {
            _logs.value = emptyList()
            runCatching { logFile.delete() }
        }
    }

    fun exportAsText(): String = _logs.value.joinToString("\n") {
        "[${it.level}] ${it.timestampMillis} ${it.tag}: ${it.message}"
    }

    private fun loadLogs(): List<LogEntry> = runCatching {
        if (!logFile.exists()) return emptyList()
        val type = object : TypeToken<List<LogEntry>>() {}.type
        gson.fromJson<List<LogEntry>>(logFile.readText(), type) ?: emptyList()
    }.getOrDefault(emptyList())

    companion object {
        private const val MAX_ENTRIES = 300

        @Volatile
        private var instance: LogRepository? = null

        fun getInstance(context: Context): LogRepository =
            instance ?: synchronized(this) {
                instance ?: LogRepository(context.applicationContext).also { instance = it }
            }
    }
}

fun Context.fmdLog(): LogRepository = LogRepository.getInstance(this)
