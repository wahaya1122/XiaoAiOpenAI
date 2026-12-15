package io.github.wahaya1122.xiaoaiopenai.log

import android.content.Context
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale

object ModuleLogger {
    private const val TAG = "XiaoAiOpenAI"
    private const val MAX_MEMORY_LINES = 350
    private const val MAX_FILE_BYTES = 512 * 1024L
    private const val LOG_FILE_NAME = "xiaoai_openai_module.log"

    @Volatile
    var loggingEnabled: Boolean = true

    @Volatile
    private var logFile: File? = null

    private val lock = Any()
    private val buffer = ArrayDeque<String>(MAX_MEMORY_LINES)
    private val timeFmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    fun init(context: Context) {
        synchronized(lock) {
            if (logFile == null) {
                val f = File(context.filesDir, LOG_FILE_NAME)
                logFile = f
                if (f.exists() && f.length() > MAX_FILE_BYTES) {
                    f.writeText("")
                }
            }
        }
    }

    fun i(subTag: String, msg: String) {
        if (!loggingEnabled) return
        append("I", subTag, msg, null)
    }

    fun w(subTag: String, msg: String) {
        if (!loggingEnabled) return
        append("W", subTag, msg, null)
    }

    fun e(subTag: String, msg: String, tr: Throwable? = null) {
        append("E", subTag, msg, tr)
    }

    private fun append(level: String, subTag: String, msg: String, tr: Throwable?) {
        val ts = synchronized(timeFmt) { timeFmt.format(Date()) }
        val line = buildString {
            append(ts).append(" [").append(level).append('/').append(subTag).append("] ").append(msg)
            if (tr != null) {
                append(" | ").append(tr.javaClass.simpleName).append(": ").append(tr.message)
            }
        }
        when (level) {
            "E" -> Log.e(TAG, line, tr)
            "W" -> Log.w(TAG, line)
            else -> Log.i(TAG, line)
        }
        synchronized(lock) {
            if (buffer.size >= MAX_MEMORY_LINES) {
                buffer.removeFirst()
            }
            buffer.addLast(line)
            val f = logFile
            if (f != null) {
                try {
                    if (f.length() > MAX_FILE_BYTES) {
                        val tail = buffer.toList().takeLast(100).joinToString("\n", postfix = "\n")
                        f.writeText(tail)
                    } else {
                        f.appendText(line + "\n")
                    }
                } catch (_: Throwable) {
                }
            }
        }
    }

    fun getRecentLogs(): List<String> = synchronized(lock) {
        buffer.toList()
    }

    fun clear() {
        synchronized(lock) {
            buffer.clear()
            try {
                logFile?.writeText("")
            } catch (_: Throwable) {
            }
        }
    }
}
