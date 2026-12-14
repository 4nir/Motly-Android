package com.motly.scl

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.Window
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

object Theme {
    var BG = 0xFF0B0B0D.toInt()
    var SURFACE = 0xFF16161A.toInt()
    var SURFACE2 = 0xFF202027.toInt()
    var ACCENT = 0xFFFF5500.toInt()
    var TEXT = 0xFFF4F4F6.toInt()
    var DIM = 0xFF9A9AA3.toInt()
    var LINE = 0xFF26262C.toInt()

    class Palette(val name: String, val bg: Int, val surface: Int, val surface2: Int, val accent: Int, val text: Int, val dim: Int, val line: Int)

    val palettes = listOf(
        Palette("داكن", 0xFF0B0B0D.toInt(), 0xFF16161A.toInt(), 0xFF202027.toInt(), 0xFFFF5500.toInt(), 0xFFF4F4F6.toInt(), 0xFF9A9AA3.toInt(), 0xFF26262C.toInt()),
        Palette("أسود OLED", 0xFF000000.toInt(), 0xFF0A0A0A.toInt(), 0xFF151515.toInt(), 0xFFFF5500.toInt(), 0xFFFFFFFF.toInt(), 0xFF8C8C8C.toInt(), 0xFF1E1E1E.toInt()),
        Palette("كحلي", 0xFF0B1220.toInt(), 0xFF111A2B.toInt(), 0xFF1B2740.toInt(), 0xFF4C8DFF.toInt(), 0xFFEAF1FF.toInt(), 0xFF8FA3C0.toInt(), 0xFF22314D.toInt()),
        Palette("شمالي", 0xFF1B2028.toInt(), 0xFF232A33.toInt(), 0xFF2E3742.toInt(), 0xFF88C0D0.toInt(), 0xFFECEFF4.toInt(), 0xFF9AA5B1.toInt(), 0xFF323C48.toInt()),
        Palette("وردي", 0xFF191724.toInt(), 0xFF1F1D2E.toInt(), 0xFF26233A.toInt(), 0xFFEBBCBA.toInt(), 0xFFE0DEF4.toInt(), 0xFF908CAA.toInt(), 0xFF2A273F.toInt()),
        Palette("مسطّح", 0xFF121212.toInt(), 0xFF1C1C1C.toInt(), 0xFF262626.toInt(), 0xFF1DB954.toInt(), 0xFFFFFFFF.toInt(), 0xFFA0A0A0.toInt(), 0xFF2A2A2A.toInt())
    )

    fun apply(index: Int) {
        val p = palettes.getOrElse(index) { palettes[0] }
        BG = p.bg
        SURFACE = p.surface
        SURFACE2 = p.surface2
        ACCENT = p.accent
        TEXT = p.text
        DIM = p.dim
        LINE = p.line
    }
}

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

fun rounded(color: Int, radiusDp: Int, ctx: Context): GradientDrawable =
    GradientDrawable().apply {
        setColor(color)
        cornerRadius = ctx.dp(radiusDp).toFloat()
    }

fun label(ctx: Context, text: String, sizeSp: Float, color: Int, bold: Boolean = false): TextView =
    TextView(ctx).apply {
        this.text = text
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
        includeFontPadding = false
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END
    }

fun vspace(ctx: Context, dp: Int): View = View(ctx).apply {
    layoutParams = LinearLayout.LayoutParams(1, ctx.dp(dp))
}

fun hline(ctx: Context): View = View(ctx).apply {
    setBackgroundColor(Theme.LINE)
    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ctx.dp(1))
}

fun icon(ctx: Context, res: Int, tint: Int, sizeDp: Int): android.widget.ImageView =
    android.widget.ImageView(ctx).apply {
        setImageResource(res)
        setColorFilter(tint)
        layoutParams = LinearLayout.LayoutParams(ctx.dp(sizeDp), ctx.dp(sizeDp))
        scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
    }

fun fmtTime(ms: Long): String {
    if (ms <= 0) return "0:00"
    val total = ms / 1000
    val m = total / 60
    val s = total % 60
    return if (s < 10) "$m:0$s" else "$m:$s"
}

fun fmtCount(v: Long): String {
    if (v >= 1_000_000) return String.format("%.1fم", v / 1_000_000.0)
    if (v >= 1_000) return String.format("%.1fألف", v / 1_000.0)
    return v.toString()
}

/** Bottom sheet of text actions built from plain platform views. */
fun showSheet(act: Activity, title: String?, items: List<Pair<String, () -> Unit>>) {
    if (items.isEmpty()) return
    val dlg = Dialog(act)
    dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)
    val box = LinearLayout(act).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(Theme.SURFACE)
        setPadding(act.dp(8), act.dp(10), act.dp(8), act.dp(14))
    }
    if (!title.isNullOrEmpty()) {
        val h = label(act, title, 13f, Theme.DIM)
        h.setPadding(act.dp(14), act.dp(4), act.dp(14), act.dp(8))
        box.addView(h)
    }
    for ((text, action) in items) {
        val row = TextView(act).apply {
            this.text = text
            setTextColor(Theme.TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setPadding(act.dp(16), act.dp(13), act.dp(16), act.dp(13))
            isClickable = true
        }
        row.setOnClickListener {
            dlg.dismiss()
            action()
        }
        box.addView(row, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }
    dlg.setContentView(box)
    val w = dlg.window
    if (w != null) {
        w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        w.setGravity(Gravity.BOTTOM)
        w.setLayout(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
    }
    dlg.show()
}

fun showChoice(act: Activity, title: String, options: List<String>, onPick: (Int) -> Unit) {
    val items = ArrayList<Pair<String, () -> Unit>>()
    for ((i, o) in options.withIndex()) items.add(o to { onPick(i) })
    showSheet(act, title, items)
}

/** Simple prompt with a text field. */
fun showInput(act: Activity, title: String, hint: String, onOk: (String) -> Unit) {
    val dlg = Dialog(act)
    dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)
    val box = LinearLayout(act).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(Theme.SURFACE)
        setPadding(act.dp(20), act.dp(18), act.dp(20), act.dp(14))
    }
    box.addView(label(act, title, 15f, Theme.TEXT, true))
    val input = android.widget.EditText(act)
    input.hint = hint
    input.setTextColor(Theme.TEXT)
    input.setHintTextColor(Theme.DIM)
    input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
    input.setPadding(act.dp(12), act.dp(10), act.dp(12), act.dp(10))
    input.background = rounded(Theme.SURFACE2, 10, act)
    val lp = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
    lp.topMargin = act.dp(12)
    box.addView(input, lp)
    val row = LinearLayout(act)
    row.orientation = LinearLayout.HORIZONTAL
    row.gravity = Gravity.END
    val rp = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
    rp.topMargin = act.dp(12)
    val cancel = label(act, "إلغاء", 14f, Theme.DIM)
    cancel.setPadding(act.dp(16), act.dp(10), act.dp(16), act.dp(10))
    cancel.isClickable = true
    cancel.setOnClickListener { dlg.dismiss() }
    val ok = primaryButton(act, "تم") {
        val v = input.text.toString().trim()
        dlg.dismiss()
        if (v.isNotEmpty()) onOk(v)
    }
    row.addView(cancel)
    val gap = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
    gap.leftMargin = act.dp(8)
    row.addView(ok, gap)
    box.addView(row, rp)
    dlg.setContentView(box)
    val w = dlg.window
    if (w != null) {
        w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        w.setLayout(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
    }
    dlg.show()
}

/** Small blocking progress dialog with a message the caller can update. */
class Busy(act: Activity, text: String) {
    val dialog = Dialog(act)
    private val msg = label(act, text, 14f, Theme.TEXT)

    init {
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val box = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Theme.SURFACE)
            setPadding(act.dp(24), act.dp(22), act.dp(24), act.dp(22))
        }
        val spinner = ProgressBar(act)
        val sp = LinearLayout.LayoutParams(act.dp(30), act.dp(30))
        sp.bottomMargin = act.dp(14)
        box.addView(spinner, sp)
        msg.gravity = Gravity.CENTER
        box.addView(msg)
        dialog.setContentView(box)
        dialog.setCancelable(true)
        val w = dialog.window
        if (w != null) {
            w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            w.setLayout(act.dp(240), LinearLayout.LayoutParams.WRAP_CONTENT)
        }
    }

    fun setText(t: String) {
        msg.text = t
    }

    fun show() = dialog.show()

    fun dismiss() {
        try {
            dialog.dismiss()
        } catch (ignored: Exception) {
        }
    }

    val isShowing: Boolean get() = dialog.isShowing
}
