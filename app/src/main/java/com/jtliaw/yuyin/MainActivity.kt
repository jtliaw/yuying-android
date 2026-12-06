package com.jtliaw.yuyin

import android.Manifest
import android.app.Activity
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.text.InputType
import android.text.method.PasswordTransformationMethod
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var prefs: Prefs
    private var introLang = if (Locale.getDefault().language == "zh") "zh" else "en"

    private var statusMic: TextView? = null
    private var statusOverlay: TextView? = null
    private var statusUsage: TextView? = null
    private var toggleBtn: Button? = null

    private var spLang: Spinner? = null
    private var spProvider: Spinner? = null
    private var spMode: Spinner? = null
    private var etGemini: EditText? = null
    private var etGroq: EditText? = null
    private var etHint: EditText? = null
    private var etRules: EditText? = null

    private val langValues = listOf("zh", "ms", "en", "auto", "zhen", "mix")
    private val langLabels = listOf("华语", "马来文", "英文", "华语+马来文", "华语+英文", "三语（华+马+英）")
    private val providerValues = listOf("gemini", "groq")
    private val providerLabels = listOf("Gemini", "Groq")
    private val modeValues = listOf("exclude", "include")
    private val modeLabels = listOf("这些软件里不要显示麦克风（排除名单）", "只在这些软件里显示麦克风")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        render()
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    override fun onPause() {
        saveFields()
        super.onPause()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

    private fun page(): Pair<ScrollView, LinearLayout> {
        val sv = ScrollView(this)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(18), dp(16), dp(18), dp(32))
        sv.addView(col)
        return Pair(sv, col)
    }

    private fun text(parent: LinearLayout, s: String, size: Float = 16f, bold: Boolean = false, top: Int = 10): TextView {
        val t = TextView(this)
        t.text = s
        t.textSize = size
        if (bold) t.setTypeface(t.typeface, android.graphics.Typeface.BOLD)
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.topMargin = dp(top)
        parent.addView(t, lp)
        return t
    }

    private fun button(parent: LinearLayout, s: String, onClick: () -> Unit): Button {
        val b = Button(this)
        b.text = s
        b.setOnClickListener { onClick() }
        parent.addView(b, LinearLayout.LayoutParams(-1, -2))
        return b
    }

    private fun spinner(parent: LinearLayout, labels: List<String>, selected: Int): Spinner {
        val sp = Spinner(this)
        sp.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels)
        sp.setSelection(selected.coerceAtLeast(0))
        parent.addView(sp, LinearLayout.LayoutParams(-1, -2))
        return sp
    }

    private fun edit(parent: LinearLayout, value: String, hint: String, lines: Int = 1): EditText {
        val e = EditText(this)
        e.setText(value)
        e.hint = hint
        if (lines > 1) {
            e.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            e.minLines = lines
            e.gravity = android.view.Gravity.TOP
        } else {
            e.inputType = InputType.TYPE_CLASS_TEXT
        }
        parent.addView(e, LinearLayout.LayoutParams(-1, -2))
        return e
    }

    private fun render() {
        statusMic = null; statusOverlay = null; statusUsage = null; toggleBtn = null
        clearFieldRefs()
        if (!prefs.consented) renderIntro() else renderMain()
    }

    private fun clearFieldRefs() {
        spLang = null; spProvider = null; spMode = null
        etGemini = null; etGroq = null; etHint = null; etRules = null
    }

    // ---------- 首页说明 ----------

    private val introZh = listOf(
        "本软件为马来西亚的语言环境设计，适合华语＋马来文、英文＋华语等；其他地方也能使用，但没有专门优化。",
        "悬浮麦克风由你自己开关（不跟着键盘自动出现）：点一下开始说话，再点一下结束，文字会自动复制到剪贴板，自己长按输入框粘贴。用 Gboard 的话，复制后候选栏通常会出现剪贴板提示，点一下更快。",
        "需要「悬浮窗」权限显示麦克风按钮；可选「使用情况访问权限」用于应用名单（判断当前在用哪个软件）。这两个都不是无障碍服务，不会读取你的屏幕内容或其他软件里的文字。",
        "识别时，录音会上传到你自己填写密钥的云端服务（Gemini / Groq），请勿用于涉及隐私的内容。",
        "识别结果可能出错，药品、金额、证件等重要内容请人工核对。"
    )
    private val introEn = listOf(
        "This app is designed for the language environment in Malaysia, suited to Chinese + Malay, English + Chinese and similar mixes. It can be used elsewhere, but is not specially optimised for it.",
        "You turn the floating mic on and off yourself (it no longer follows the keyboard automatically). Tap to start speaking, tap again to stop; the text is copied to the clipboard for you to paste. With Gboard, a clipboard suggestion usually appears in the suggestion bar after copying — tap it for a quicker paste.",
        "It needs the \"display over other apps\" permission to show the mic button; \"usage access\" is optional, used only for the app list (to tell which app is currently in front). Neither of these is the Accessibility Service — they do not read your screen content or text in other apps.",
        "When recognising, your recording is uploaded to the cloud service (Gemini / Groq) for which you entered your own API key. Do not use it for private or sensitive content.",
        "Results may be wrong. Please double-check medicine, money amounts, ID numbers and other important content yourself."
    )

    private fun renderIntro() {
        val (sv, col) = page()
        val zh = introLang == "zh"
        text(col, if (zh) "欢迎使用「语音」" else "Welcome to Yuyin (语音)", 24f, true, 0)
        button(col, if (zh) "Switch to English" else "切换到中文") {
            introLang = if (zh) "en" else "zh"
            render()
        }
        text(col, if (zh) "请先阅读以下说明：" else "Please read the following:", 16f, true, 12)
        val items = if (zh) introZh else introEn
        for ((i, s) in items.withIndex()) text(col, "${i + 1}. $s", 16f, false, 12)
        val agree = button(col, if (zh) "我已了解并同意" else "I understand and agree") {
            prefs.consented = true
            render()
        }
        (agree.layoutParams as LinearLayout.LayoutParams).topMargin = dp(24)
        setContentView(sv)
    }

    // ---------- 主页 ----------

    private fun renderMain() {
        val (sv, col) = page()
        text(col, "语音 手机版 0.2（不跟随键盘，自己开关）", 22f, true, 0)

        text(col, "第 1 步：允许麦克风", 18f, true, 18)
        statusMic = text(col, "", 15f)
        button(col, "允许麦克风") {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
        }

        text(col, "第 2 步：允许在其他应用上层显示", 18f, true, 18)
        text(col, "用来显示悬浮麦克风按钮。点下面按钮，在弹出的页面里把「语音」打开。", 15f)
        statusOverlay = text(col, "", 15f)
        button(col, "打开悬浮窗设置") {
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            text(col, "第 3 步：允许通知", 18f, true, 18)
            text(col, "悬浮麦克风开启时，系统要求显示一条常驻通知（安卓系统规定，不能关闭，但可以设置为不提示音）。", 15f)
            button(col, "允许通知") {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2)
            }
        }

        text(col, "悬浮麦克风", 18f, true, 18)
        text(col, "默认在所有软件里都会显示，除非你在下面「应用名单」里自己设置了例外。", 15f)
        toggleBtn = button(col, "") { toggleFloat() }

        text(col, "第 4 步：云端密钥（至少填一个）", 18f, true, 18)
        text(col, "Gemini 密钥：aistudio.google.com/apikey\nGroq 密钥：console.groq.com/keys\n（两个都免费申请；可以粘贴）", 14f)
        etGemini = edit(col, prefs.geminiKey, "Gemini 密钥")
        etGroq = edit(col, prefs.groqKey, "Groq 密钥")
        for (e in listOf(etGemini!!, etGroq!!)) e.transformationMethod = PasswordTransformationMethod.getInstance()
        val show = CheckBox(this)
        show.text = "显示密钥"
        show.setOnCheckedChangeListener { _, checked ->
            for (e in listOf(etGemini!!, etGroq!!)) {
                e.transformationMethod = if (checked) null else PasswordTransformationMethod.getInstance()
            }
        }
        col.addView(show)

        text(col, "设置", 18f, true, 18)
        text(col, "说话语言", 15f)
        spLang = spinner(col, langLabels, langValues.indexOf(prefs.lang))
        text(col, "先试哪个云端服务（失败会自动换另一家）", 15f)
        spProvider = spinner(col, providerLabels, providerValues.indexOf(prefs.provider))
        text(col, "常用词（用逗号隔开，如路名、店名）", 15f)
        etHint = edit(col, prefs.hint, "例如：Jalan Bunga Raya, Kedai Perabot Ah Kow")
        text(col, "自定义替换规则（每行一条：识别错的 = 正确的）", 15f)
        etRules = edit(col, prefs.rules, "例如：\njhoho balu = Johor Bahru", 3)

        text(col, "应用名单（默认不设置，所有软件都显示）", 18f, true, 18)
        spMode = spinner(col, modeLabels, modeValues.indexOf(prefs.mode))
        button(col, "选择软件") {
            saveFields()
            startActivity(Intent(this, AppPickerActivity::class.java))
        }
        text(col, "这个功能需要「使用情况访问权限」才能生效（用来判断你现在在用哪个软件）；不开的话，上面选了也不会起作用，麦克风会继续在所有软件里显示。", 14f)
        statusUsage = text(col, "", 14f)
        button(col, "打开使用情况访问设置") {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }

        button(col, "保存设置") {
            saveFields()
            Toast.makeText(this, "已保存", Toast.LENGTH_SHORT).show()
        }
        setContentView(sv)
        refreshStatus()
    }

    private fun saveFields() {
        spLang?.let { prefs.lang = langValues[it.selectedItemPosition.coerceIn(0, langValues.size - 1)] }
        spProvider?.let { prefs.provider = providerValues[it.selectedItemPosition.coerceIn(0, 1)] }
        spMode?.let { prefs.mode = modeValues[it.selectedItemPosition.coerceIn(0, 1)] }
        etGemini?.let { prefs.geminiKey = it.text.toString() }
        etGroq?.let { prefs.groqKey = it.text.toString() }
        etHint?.let { prefs.hint = it.text.toString() }
        etRules?.let { prefs.rules = it.text.toString() }
    }

    // ---------- 悬浮服务开关 ----------

    private fun floatRunning(): Boolean = prefs.floatOn

    private fun toggleFloat() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "请先允许「在其他应用上层显示」", Toast.LENGTH_LONG).show()
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "请先允许麦克风权限", Toast.LENGTH_LONG).show()
            return
        }
        val i = Intent(this, FloatMicService::class.java)
        if (floatRunning()) {
            i.action = FloatMicService.ACTION_STOP
            startService(i)
            prefs.floatOn = false
        } else {
            i.action = FloatMicService.ACTION_START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(i) else startService(i)
            prefs.floatOn = true
        }
        refreshStatus()
    }

    // ---------- 状态 ----------

    private fun hasUsageAccess(): Boolean {
        val ops = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun refreshStatus() {
        val micOk = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        statusMic?.text = if (micOk) "✅ 麦克风权限已允许" else "❌ 还没有麦克风权限"
        val overlayOk = Settings.canDrawOverlays(this)
        statusOverlay?.text = if (overlayOk) "✅ 悬浮窗权限已允许" else "❌ 还没有悬浮窗权限"
        statusUsage?.text = if (hasUsageAccess()) "✅ 使用情况访问权限已允许" else "（未开启，应用名单不会生效）"
        toggleBtn?.text = if (floatRunning()) "🔴 关闭悬浮麦克风" else "🟢 开启悬浮麦克风"
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refreshStatus()
    }
}
