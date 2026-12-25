package com.mctech.screentime.service

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import kotlin.math.max
import kotlin.math.roundToInt

/** Click-through screen tint */
class FilterOverlay(private val context: Context) {
    private val wm = context.getSystemService(WindowManager::class.java)
    private var view: View? = null
    private var params: WindowManager.LayoutParams? = null
    private var shown: Pair<Int, Int>? = null

    /** Alphas 0–1; both 0 hides it */
    fun show(dimAlpha: Float, warmAlpha: Float) {
        val dim = (dimAlpha.coerceIn(0f, 0.95f) * 255).roundToInt()
        val warm = (warmAlpha.coerceIn(0f, 1f) * 255).roundToInt()
        if (dim <= 0 && warm <= 0) return hide()
        val key = dim to warm
        if (key == shown && view != null) return
        val layers = LayerDrawable(
            arrayOf(
                ColorDrawable(if (warm > 0) Color.argb(warm, 255, 120, 0) else Color.TRANSPARENT),
                ColorDrawable(if (dim > 0) Color.argb(dim, 0, 0, 0) else Color.TRANSPARENT),
            ),
        )
        view?.let {
            it.background = layers
            shown = key
            return
        }
        val v = View(context).apply { background = layers }
        // Square survives rotation
        val size = screenMax()
        val lp = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        runCatching { wm.addView(v, lp) }
            .onSuccess {
                view = v
                params = lp
                shown = key
            }
            .onFailure { android.util.Log.w("ScreenTime", "filter overlay failed", it) }
    }

    fun hide() {
        view?.let { runCatching { wm.removeView(it) } }
        view = null
        params = null
        shown = null
    }

    /** Re-adds on top */
    fun raise() {
        val v = view ?: return
        val lp = params ?: return
        runCatching {
            wm.removeViewImmediate(v)
            wm.addView(v, lp)
        }.onFailure {
            android.util.Log.w("ScreenTime", "filter overlay raise failed", it)
            view = null
            params = null
            shown = null
        }
    }

    private fun screenMax(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        wm.maximumWindowMetrics.bounds.let { max(it.width(), it.height()) }
    } else {
        val p = Point()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealSize(p)
        max(p.x, p.y)
    }
}
