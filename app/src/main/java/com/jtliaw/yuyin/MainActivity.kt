package com.jtliaw.yuyin

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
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
    private var statusA11y: TextView? = null

    // 设置页的控件（离开页面时统一保存）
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
    private val modeLabels = listOf("这些软件里不要弹出麦克风（排除名单）", "只在这些软件里显示麦克风")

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

    // ---------- 通用小工具 ----------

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

    // ---------- 页面切换 ----------

    private fun render() {
        statusMic = null
        statusA11y = null
        clearFieldRefs()
        if (!prefs.consented) renderIntro() else renderMain()
    }

    private fun clearFieldRefs() {
        spLang = null; spProvider = null; spMode = null
        etGemini = null; etGroq = null; etHint = null; etRules = null
    }

    // ---------- 首页说明（必须点「我已了解并同意」）----------

    private val introZh = listOf(
        "本软件为马来西亚的语言环境设计，适合华语＋马来文、英文＋华语等；其他地方也能使用，但没有专门优化。",
        "本软件与 Gboard 配合使用，是第三方软件，与谷歌无关。",
        "需要开启无障碍服务：用于判断键盘是否弹出，并把识别出的文字填入输入框。不会读取密码栏，也不会记录你在其他软件里输入的内容。",
        "识别时，录音会上传到你自己填写密钥的云端服务（Gemini / Groq），请勿用于涉及隐私的内容。",
        "识别结果可能出错，药品、金额、证件等重要内容请人工核对。"
    )
    private val introEn = listOf(
        "This app is designed for the language environment in Malaysia, suited to Chinese + Malay, English + Chinese and similar mixes. It can be used elsewhere, but is not specially optimised for it.",
        "This app works together with Gboard. It is third-party software and is not affiliated with Google.",
        "It needs the Accessibility Service: to detect when the keyboard appears and to fill the recognised text into the input box. It does not read password fields and does not record what you type in other apps.",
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

    // ---------- 主页：引导 + 设置 ----------

    private fun renderMain() {
        val (sv, col) = page()
        text(col, "语音 手机版 0.1（第一版）", 22f, true, 0)

        text(col, "第 1 步：允许麦克风", 18f, true, 18)
        statusMic = text(col, "", 15f)
        button(col, "允许麦克风") {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
        }

        text(col, "第 2 步：开启无障碍服务", 18f, true, 18)
        text(
            col,
            "安卓 13 及以上，非商店安装的应用要先放行：\n" +
                "① 点下面「打开应用信息」\n" +
                "② 点右上角三个点（⋮）\n" +
                "③ 选「允许受限制的设置」（如果没有这一项，说明不用做）\n" +
                "④ 再点「打开无障碍设置」→ 已下载的应用（或已安装的服务）→ 语音 → 打开",
            15f
        )
        button(col, "打开应用信息") {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
        button(col, "打开无障碍设置") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        statusA11y = text(col, "", 15f)

        text(col, "第 3 步：云端密钥（至少填一个）", 18f, true, 18)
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

        text(col, "应用名单", 18f, true, 18)
        spMode = spinner(col, modeLabels, modeValues.indexOf(prefs.mode))
        button(col, "选择软件") {
            saveFields()
            startActivity(Intent(this, AppPickerActivity::class.java))
        }

        text(col, "试一试", 18f, true, 18)
        edit(col, "", "点这里，键盘弹出后，键盘上方应该出现绿色麦克风", 2)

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

    // ---------- 状态 ----------

    private fun a11yEnabled(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val cn = ComponentName(this, MicService::class.java)
        val full = cn.flattenToString()
        val short = cn.flattenToShortString()
        return enabled.split(':').any { it.equals(full, true) || it.equals(short, true) }
    }

    private fun refreshStatus() {
        val micOk = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        statusMic?.text = if (micOk) "✅ 麦克风权限已允许" else "❌ 还没有麦克风权限"
        statusA11y?.text = if (a11yEnabled()) "✅ 无障碍服务已开启" else "❌ 无障碍服务还没开启"
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refreshStatus()
    }
}
