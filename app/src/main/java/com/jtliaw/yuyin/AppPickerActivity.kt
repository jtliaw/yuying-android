package com.jtliaw.yuyin

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView

/** 从手机已安装的软件里挑选：排除名单（不弹麦克风）或「只在这些软件里显示」。 */
class AppPickerActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var mode: String
    private var pkgs: List<String> = emptyList()
    private var list: ListView? = null
    private var loaded = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        mode = prefs.mode
        title = if (mode == "include") "只在这些软件里显示麦克风" else "这些软件里不要弹出麦克风"

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        val tip = TextView(this)
        tip.text = "勾选的软件会加入名单，返回时自动保存。正在读取已安装的软件……"
        tip.setPadding(32, 24, 32, 24)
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
                .map { Pair(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
                .distinctBy { it.second }
                .filter { it.second != packageName }
                .sortedBy { it.first.lowercase() }
            runOnUiThread {
                pkgs = apps.map { it.second }
                val labels = apps.map { it.first + "\n" + it.second }
                lv.choiceMode = ListView.CHOICE_MODE_MULTIPLE
                lv.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_multiple_choice, labels)
                val saved = prefs.pkgs(mode)
                for ((idx, pkg) in pkgs.withIndex()) lv.setItemChecked(idx, pkg in saved)
                tip.text = "勾选的软件会加入名单，返回时自动保存。共 ${apps.size} 个软件。"
                loaded = true
            }
        }.start()
    }

    private fun save() {
        val lv = list ?: return
        if (!loaded) return
        val shownSet = pkgs.toSet()
        val keep = prefs.pkgs(mode).filter { it !in shownSet }.toMutableSet()   // 已卸载的软件保留原样
        for ((idx, pkg) in pkgs.withIndex()) if (lv.isItemChecked(idx)) keep.add(pkg)
        prefs.setPkgs(mode, keep)
    }

    override fun onPause() {
        save()
        super.onPause()
    }
}
