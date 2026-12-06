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
import android.text.method.PasswordTransformationMethod
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast

/** 设置页：权限步骤、云端密钥、说话语言、常用词、替换规则、应用名单。只有点「设置」才会进来。 */
class SettingsActivity : Activity() {
    private lateinit var prefs: Prefs

    private var statusMic: TextView? = null
    private var statusOverlay: TextView? = null
    private var statusUsage: TextView? = null

    private var spLang: Spinner? = null
    private var spProvider: Spinner? = null
    private var spMode: Spinner? = null
    private var etGemini: EditText? = null
    private var etGroq: EditText? = null
    private var etHint: EditText? = null
    private var etRules: EditText? = null

    private val langValues = listOf("zh", "ms", "en", "auto", "zhen")
    private val langLabels = listOf("华语", "马来文", "英文", "华语+马来文", "华语+英文")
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

    private fun render() {
        val (sv, col) = Ui.page(this)
        Ui.text(this, col, "设置", 24f, true, 0)

        Ui.text(this, col, "第 1 步：允许麦克风", 18f, true, 18)
        statusMic = Ui.text(this, col, "")
        Ui.button(this, col, "允许麦克风", filled = false) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
        }

        Ui.text(this, col, "第 2 步：允许在其他应用上层显示", 18f, true, 18)
        Ui.text(this, col, "用来显示悬浮麦克风按钮。点下面按钮，在弹出的页面里把「语音」打开。")
        statusOverlay = Ui.text(this, col, "")
        Ui.button(this, col, "打开悬浮窗设置", filled = false) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Ui.text(this, col, "第 3 步：允许通知", 18f, true, 18)
            Ui.text(this, col, "悬浮麦克风开启时，系统要求显示一条常驻通知（安卓系统规定，不能关闭，但可以设置为不提示音）。")
            Ui.button(this, col, "允许通知", filled = false) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2)
            }
        }

        Ui.text(this, col, "第 4 步：云端密钥（至少填一个）", 18f, true, 18)
        Ui.text(this, col, "Gemini 密钥：aistudio.google.com/apikey\nGroq 密钥：console.groq.com/keys\n（两个都免费申请；可以粘贴）", 14f)
        etGemini = Ui.edit(this, col, prefs.geminiKey, "Gemini 密钥")
        etGroq = Ui.edit(this, col, prefs.groqKey, "Groq 密钥")
        for (e in listOf(etGemini!!, etGroq!!)) e.transformationMethod = PasswordTransformationMethod.getInstance()
        val show = CheckBox(this)
        show.text = "显示密钥"
        show.setOnCheckedChangeListener { _, checked ->
            for (e in listOf(etGemini!!, etGroq!!)) {
                e.transformationMethod = if (checked) null else PasswordTransformationMethod.getInstance()
            }
        }
        col.addView(show)

        Ui.text(this, col, "说话设置", 18f, true, 18)
        Ui.text(this, col, "说话语言")
        spLang = Ui.spinner(this, col, langLabels, langValues.indexOf(prefs.lang))
        Ui.text(this, col, "先试哪个云端服务（失败会自动换另一家）")
        spProvider = Ui.spinner(this, col, providerLabels, providerValues.indexOf(prefs.provider))
        Ui.text(this, col, "常用词（用逗号隔开，如路名、店名）")
        etHint = Ui.edit(this, col, prefs.hint, "例如：Jalan Bunga Raya, Kedai Perabot Ah Kow")
        Ui.text(this, col, "自定义替换规则（每行一条：识别错的 = 正确的）")
        etRules = Ui.edit(this, col, prefs.rules, "例如：\njhoho balu = Johor Bahru", 3)

        Ui.text(this, col, "应用名单（默认不设置，所有软件都显示）", 18f, true, 18)
        spMode = Ui.spinner(this, col, modeLabels, modeValues.indexOf(prefs.mode))
        Ui.button(this, col, "选择软件", filled = false) {
            saveFields()
            startActivity(Intent(this, AppPickerActivity::class.java))
        }
        Ui.text(
            this, col,
            "这个功能需要「使用情况访问权限」才能生效（用来判断你现在在用哪个软件）；不开的话，上面选了也不会起作用，麦克风会继续在所有软件里显示。",
            14f
        )
        statusUsage = Ui.text(this, col, "", 14f)
        Ui.button(this, col, "打开使用情况访问设置", filled = false) {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }

        Ui.button(this, col, "保存设置") {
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
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refreshStatus()
    }
}
