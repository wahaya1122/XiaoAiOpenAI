package io.github.wahaya1122.xiaoaiopenai.log

import android.util.Log
import io.github.libxposed.api.XposedModule

object ModuleLogger {
    private const val TAG = "XiaoAiOpenAI"

    @Volatile
    var loggingEnabled: Boolean = true

    @Volatile
    var xposedModule: XposedModule? = null

    fun i(subTag: String, msg: String) {
        if (!loggingEnabled) return
        emit(Log.INFO, subTag, msg, null)
    }

    fun w(subTag: String, msg: String) {
        if (!loggingEnabled) return
        emit(Log.WARN, subTag, msg, null)
    }

    fun e(subTag: String, msg: String, tr: Throwable? = null) {
        if (!loggingEnabled) return
        emit(Log.ERROR, subTag, msg, tr)
    }

    private fun emit(priority: Int, subTag: String, msg: String, tr: Throwable?) {
        val formatted = "[$subTag] $msg"
        val mod = xposedModule
        if (mod != null) {
            try {
                if (tr != null) {
                    mod.log(priority, TAG, formatted, tr)
                } else {
                    mod.log(priority, TAG, formatted)
                }
                return
            } catch (_: Throwable) {
            }
        }
        when (priority) {
            Log.ERROR -> Log.e(TAG, formatted, tr)
            Log.WARN -> Log.w(TAG, formatted)
            else -> Log.i(TAG, formatted)
        }
    }
}
