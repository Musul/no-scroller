package com.noscroller.app.tabs

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.noscroller.app.MainActivity
import com.noscroller.app.R
import com.noscroller.app.data.SocialNetwork
import com.noscroller.app.util.networkLabel

/**
 * Covers the screen when the daily budget runs out while a browser tab is open.
 *
 * Android never lets an app close another app's window, so this overlay is the
 * closest thing to "closing the tab": it swallows touches and the back key, and
 * only offers a way back into No-Scroller.
 *
 * It needs the "Display over other apps" permission, which the user grants from
 * Settings.
 */
object BlockOverlay {
    private var windowManager: WindowManager? = null
    private var view: View? = null

    fun canDraw(context: Context): Boolean = Settings.canDrawOverlays(context)

    @Synchronized
    fun show(context: Context, network: SocialNetwork) {
        val app = context.applicationContext
        if (!canDraw(app)) return
        hide(app)
        val wm = app.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return

        val root = LinearLayout(app).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#FF000000"))
            isClickable = true
            isFocusable = true
            setOnTouchListener { _, _ -> true }
            val pad = dp(app, 28)
            setPadding(pad, pad, pad, pad)
        }
        val title = TextView(app).apply {
            text = app.getString(R.string.overlay_title, networkLabel(app, network))
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        val body = TextView(app).apply {
            text = app.getString(R.string.overlay_body)
            setTextColor(Color.parseColor("#CCFFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            gravity = Gravity.CENTER
            val pad = dp(app, 16)
            setPadding(0, pad, 0, pad)
        }
        val button = Button(app).apply {
            text = app.getString(R.string.overlay_button)
            setOnClickListener {
                val intent = Intent(app, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                runCatching { app.startActivity(intent) }
            }
        }
        root.addView(title)
        root.addView(body)
        root.addView(button)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        )
        val added = runCatching { wm.addView(root, params) }
        if (added.isSuccess) {
            windowManager = wm
            view = root
        }
    }

    @Synchronized
    fun hide(context: Context) {
        val wm = windowManager
        val current = view
        windowManager = null
        view = null
        if (wm != null && current != null) {
            runCatching { wm.removeView(current) }
        }
    }

    private fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()
}
