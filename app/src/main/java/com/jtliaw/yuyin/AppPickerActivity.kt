package com.jtliaw.yuyin

import android.app.Activity
import android.content.Intent
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView

/** 从手机已安装的软件里挑选：排除名单（不弹麦克风）或「只在这些软件里显示」。显示图标+名字，像普通的应用列表。 */
class AppPickerActivity : Activity() {
    private data class AppItem(val label: String, val pkg: String, val icon: Drawable)

    private lateinit var prefs: Prefs
    private lateinit var mode: String
    private var items: List<AppItem> = emptyList()
    private var checked: BooleanArray = BooleanArray(0)
    private var list: ListView? = null
    private var loaded = false

    private fun dp(v: Int): Int = Ui.dp(this, v)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        mode = prefs.mode
        title = if (mode == "include")
            L.t("只在这些软件里显示麦克风", "Only show the mic in these apps")
        else
            L.t("这些软件里不要弹出麦克风", "Don't show the mic in these apps")

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        val tip = TextView(this)
        tip.text = L.t("正在读取已安装的软件……", "Loading installed apps…")
        tip.setPadding(dp(16), dp(12), dp(16), dp(12))
        tip.gravity = Gravity.START
        root.addView(tip)
        val lv = ListView(this)
        root.addView(lv, LinearLayout.LayoutParams(-1, -1))
        setContentView(root)
        list = lv

        Thread {
            val pm = packageManager
            val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val apps = pm.queryIntentActivities(i, 0)
                .map {
                    AppItem(
                        it.loadLabel(pm).toString(),
                        it.activityInfo.packageName,
                        it.loadIcon(pm)
                    )
                }
                .distinctBy { it.pkg }
                .filter { it.pkg != packageName }
                .sortedBy { it.label.lowercase() }
            runOnUiThread {
                items = apps
                val saved = prefs.pkgs(mode)
                checked = BooleanArray(items.size) { items[it].pkg in saved }
                lv.adapter = AppAdapter()
                tip.text = L.t(
                    "勾选的软件会加入名单，返回时自动保存。共 ${apps.size} 个软件。",
                    "Checked apps are added to the list and saved automatically when you go back. ${apps.size} apps in total."
                )
                loaded = true
            }
        }.start()
    }

    private inner class AppAdapter : BaseAdapter() {
        override fun getCount() = items.size
        override fun getItem(position: Int) = items[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val row = (convertView as? LinearLayout) ?: LinearLayout(this@AppPickerActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16), dp(10), dp(16), dp(10))
            }
            if (row.childCount == 0) {
                row.addView(ImageView(this@AppPickerActivity).apply { id = 1001 }, LinearLayout.LayoutParams(dp(40), dp(40)))
                row.addView(
                    TextView(this@AppPickerActivity).apply { id = 1002; textSize = 16f; setPadding(dp(16), 0, dp(8), 0) },
                    LinearLayout.LayoutParams(0, -2, 1f)
                )
                row.addView(CheckBox(this@AppPickerActivity).apply { id = 1003; isClickable = false; isFocusable = false })
            }
            val item = items[position]
            row.findViewById<ImageView>(1001).setImageDrawable(item.icon)
            row.findViewById<TextView>(1002).text = item.label
            row.findViewById<CheckBox>(1003).isChecked = checked[position]
            row.setOnClickListener {
                checked[position] = !checked[position]
                (it as LinearLayout).findViewById<CheckBox>(1003).isChecked = checked[position]
            }
            return row
        }
    }

    private fun save() {
        if (!loaded) return
        val shownSet = items.map { it.pkg }.toSet()
        val keep = prefs.pkgs(mode).filter { it !in shownSet }.toMutableSet()   // 已卸载的软件保留原样
        for ((idx, item) in items.withIndex()) if (checked[idx]) keep.add(item.pkg)
        prefs.setPkgs(mode, keep)
    }

    override fun onPause() {
        save()
        super.onPause()
    }
}
