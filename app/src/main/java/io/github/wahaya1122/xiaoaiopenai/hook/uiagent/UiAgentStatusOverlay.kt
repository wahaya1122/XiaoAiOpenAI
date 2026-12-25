package io.github.wahaya1122.xiaoaiopenai.hook.uiagent

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import io.github.wahaya1122.xiaoaiopenai.log.ModuleLogger

class UiAgentStatusOverlay(
    private val context: Context,
    private val mainHandler: Handler,
    private val onStopRequested: () -> Unit
) {
    private var rootView: LinearLayout? = null
    private var statusView: TextView? = null
    private var windowManager: WindowManager? = null

    fun show(initialText: String) {
        mainHandler.post {
            runCatching {
                if (rootView != null) {
                    statusView?.text = initialText
                    return@runCatching
                }
                val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return@runCatching
                val density = context.resources.displayMetrics.density
                fun dp(value: Int): Int = (value * density).toInt()

                val container = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(14), dp(8), dp(10), dp(8))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(24).toFloat()
                        setColor(Color.parseColor("#D91A1C1E"))
                        setStroke(dp(1), Color.parseColor("#44FFFFFF"))
                    }
                    elevation = dp(6).toFloat()
                }

                val tvStatus = TextView(context).apply {
                    text = initialText
                    setTextColor(Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    maxWidth = (context.resources.displayMetrics.widthPixels * 0.62f).toInt()
                }

                val btnStop = TextView(context).apply {
                    text = "停止"
                    setTextColor(Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setPadding(dp(10), dp(4), dp(10), dp(4))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(16).toFloat()
                        setColor(Color.parseColor("#FFE53935"))
                    }
                    val lp = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        marginStart = dp(10)
                    }
                    layoutParams = lp
                    setOnClickListener {
                        text = "停止中"
                        isEnabled = false
                        onStopRequested()
                    }
                }

                container.addView(tvStatus)
                container.addView(btnStop)

                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                    y = dp(42)
                    // Matches HyperOS screenshot self-exclusion and synthetic touch pass-through title.
                    title = "UIAgentTakeoverBar"
                }

                wm.addView(container, params)
                windowManager = wm
                rootView = container
                statusView = tvStatus
            }.onFailure { err ->
                ModuleLogger.w("UIAgent", "Status overlay show failed: ${err.message}")
            }
        }
    }

    fun update(text: String) {
        mainHandler.post {
            runCatching { statusView?.text = text }
        }
    }

    fun dismiss() {
        mainHandler.post {
            runCatching {
                val view = rootView
                val wm = windowManager
                if (view != null && wm != null) {
                    wm.removeViewImmediate(view)
                }
            }.onFailure { err ->
                ModuleLogger.w("UIAgent", "Status overlay dismiss failed: ${err.message}")
            }
            rootView = null
            statusView = null
            windowManager = null
        }
    }
}
