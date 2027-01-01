package com.jtliaw.yuyin

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView

/** 统一的界面小工具：圆角按钮、圆角输入框，比系统默认的灰色长方形好看一点。 */
object Ui {
    fun dp(a: Activity, v: Int): Int = (v * a.resources.displayMetrics.density + 0.5f).toInt()

    fun page(a: Activity): Pair<ScrollView, LinearLayout> {
        val sv = ScrollView(a)
        val col = LinearLayout(a)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(a, 18), dp(a, 16), dp(a, 18), dp(a, 32))
        sv.addView(col)
        return Pair(sv, col)
    }

    fun text(a: Activity, parent: LinearLayout, s: String, size: Float = 16f, bold: Boolean = false, top: Int = 10): TextView {
        val t = TextView(a)
        t.text = s
        t.textSize = size
        if (bold) t.setTypeface(t.typeface, android.graphics.Typeface.BOLD)
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.topMargin = dp(a, top)
        parent.addView(t, lp)
        return t
    }

    /** filled=true 用绿色实心（主要操作），false 用浅灰（次要操作）。 */
    fun button(a: Activity, parent: LinearLayout, s: String, filled: Boolean = true, onClick: () -> Unit): Button {
        val b = Button(a)
        b.text = s
        b.isAllCaps = false
        b.setTextColor(if (filled) Color.WHITE else 0xFF212121.toInt())
        b.setPadding(dp(a, 20), dp(a, 14), dp(a, 20), dp(a, 14))
        val bg = GradientDrawable()
        bg.cornerRadius = dp(a, 14).toFloat()
        bg.setColor(if (filled) 0xFF2E7D32.toInt() else 0xFFE8E8E8.toInt())
        b.background = bg
        b.stateListAnimator = null
        b.setOnClickListener { onClick() }
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.topMargin = dp(a, 10)
        parent.addView(b, lp)
        return b
    }

    fun spinner(a: Activity, parent: LinearLayout, labels: List<String>, selected: Int): Spinner {
        val sp = Spinner(a)
        sp.adapter = ArrayAdapter(a, android.R.layout.simple_spinner_dropdown_item, labels)
        sp.setSelection(selected.coerceAtLeast(0))
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.topMargin = dp(a, 6)
        parent.addView(sp, lp)
        return sp
    }

    fun edit(a: Activity, parent: LinearLayout, value: String, hint: String, lines: Int = 1): EditText {
        val e = EditText(a)
        e.setText(value)
        e.hint = hint
        if (lines > 1) {
            e.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            e.minLines = lines
            e.gravity = Gravity.TOP
        } else {
            e.inputType = InputType.TYPE_CLASS_TEXT
        }
        val bg = GradientDrawable()
        bg.cornerRadius = dp(a, 10).toFloat()
        bg.setColor(Color.WHITE)
        bg.setStroke(dp(a, 1).coerceAtLeast(1), 0xFFBDBDBD.toInt())
        e.background = bg
        e.setPadding(dp(a, 12), dp(a, 10), dp(a, 12), dp(a, 10))
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.topMargin = dp(a, 6)
        parent.addView(e, lp)
        return e
    }
}
