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
    private var cbReview: CheckBox? = null

    private val langValues = listOf("zh", "ms", "en", "auto", "zhen")
    private val langLabelsZh = listOf("华语", "马来文", "英文", "华语+马来文", "华语+英文")
    private val langLabelsEn = listOf("Chinese", "Malay", "English", "Chinese + Malay", "Chinese + English")
    private val providerValues = listOf("gemini", "groq")
    private val providerLabels = listOf("Gemini", "Groq")
    private val modeValues = listOf("exclude", "include")
    private val modeLabelsZh = listOf("这些软件里不要显示麦克风（排除名单）", "只在这些软件里显示麦克风")
    private val modeLabelsEn = listOf("Hide the mic in these apps (exclude list)", "Only show the mic in these apps")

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
        Ui.text(this, col, L.t("设置", "Settings"), 24f, true, 0)

        Ui.text(this, col, L.t("第 1 步：允许麦克风", "Step 1: Allow microphone"), 18f, true, 18)
        statusMic = Ui.text(this, col, "")
        Ui.button(this, col, L.t("允许麦克风", "Allow microphone"), filled = false) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
        }

        Ui.text(this, col, L.t("第 2 步：允许在其他应用上层显示", "Step 2: Allow display over other apps"), 18f, true, 18)
        Ui.text(
            this, col,
            L.t(
                "用来显示悬浮麦克风按钮。点下面按钮，在弹出的页面里把「语音」打开。",
                "Needed to show the floating mic button. Tap the button below and turn on \"Yuyin\" on the page that opens."
            )
        )
        statusOverlay = Ui.text(this, col, "")
        Ui.button(this, col, L.t("打开悬浮窗设置", "Open overlay settings"), filled = false) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Ui.text(this, col, L.t("第 3 步：允许通知", "Step 3: Allow notifications"), 18f, true, 18)
            Ui.text(
                this, col,
                L.t(
                    "悬浮麦克风开启时，系统要求显示一条常驻通知（安卓系统规定，不能关闭，但可以设置为不提示音）。",
                    "While the floating mic is on, Android requires an ongoing notification (a system rule — it can't be turned off, but you can mute its sound)."
                )
            )
            Ui.button(this, col, L.t("允许通知", "Allow notifications"), filled = false) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2)
            }
        }

        Ui.text(this, col, L.t("第 4 步：云端密钥（至少填一个）", "Step 4: Cloud API key (at least one)"), 18f, true, 18)
        Ui.text(
            this, col,
            L.t(
                "Gemini 密钥：aistudio.google.com/apikey\nGroq 密钥：console.groq.com/keys\n（两个都免费申请；可以粘贴）",
                "Gemini key: aistudio.google.com/apikey\nGroq key: console.groq.com/keys\n(both free to get; you can paste it in)"
            ),
            14f
        )
        etGemini = Ui.edit(this, col, prefs.geminiKey, L.t("Gemini 密钥", "Gemini key"))
        etGroq = Ui.edit(this, col, prefs.groqKey, L.t("Groq 密钥", "Groq key"))
        for (e in listOf(etGemini!!, etGroq!!)) e.transformationMethod = PasswordTransformationMethod.getInstance()
        val show = CheckBox(this)
        show.text = L.t("显示密钥", "Show keys")
        show.setOnCheckedChangeListener { _, checked ->
            for (e in listOf(etGemini!!, etGroq!!)) {
                e.transformationMethod = if (checked) null else PasswordTransformationMethod.getInstance()
            }
        }
        col.addView(show)

        Ui.text(this, col, L.t("说话设置", "Speech settings"), 18f, true, 18)
        Ui.text(this, col, L.t("说话语言", "Spoken language"))
        spLang = Ui.spinner(this, col, if (L.zh) langLabelsZh else langLabelsEn, langValues.indexOf(prefs.lang))
        Ui.text(this, col, L.t("先试哪个云端服务（失败会自动换另一家）", "Which cloud service to try first (switches automatically on failure)"))
        spProvider = Ui.spinner(this, col, providerLabels, providerValues.indexOf(prefs.provider))
        Ui.text(this, col, L.t("常用词（用逗号隔开，如路名、店名）", "Common words (comma-separated, e.g. street or shop names)"))
        etHint = Ui.edit(this, col, prefs.hint, L.t("例如：Jalan Bunga Raya, Kedai Perabot Ah Kow", "e.g. Jalan Bunga Raya, Kedai Perabot Ah Kow"))
        Ui.text(
            this, col,
            L.t("自定义替换规则（每行一条：识别错的 = 正确的）", "Custom replacement rules (one per line: wrong = correct)")
        )
        etRules = Ui.edit(
            this, col, prefs.rules,
            L.t("例如：\njhoho balu = Johor Bahru", "e.g.\njhoho balu = Johor Bahru"),
            3
        )

        val review = CheckBox(this)
        review.text = L.t(
            "识别完先弹小框给我改一下，改过的地方自动学成替换规则",
            "After recognition, show a small box for me to edit first — edits are learned as replacement rules"
        )
        review.isChecked = prefs.reviewBeforeCopy
        col.addView(review)
        cbReview = review

        Ui.text(this, col, L.t("应用名单（默认不设置，所有软件都显示）", "App list (off by default — shown in every app)"), 18f, true, 18)
        spMode = Ui.spinner(this, col, if (L.zh) modeLabelsZh else modeLabelsEn, modeValues.indexOf(prefs.mode))
        Ui.button(this, col, L.t("选择软件", "Choose apps"), filled = false) {
            saveFields()
            startActivity(Intent(this, AppPickerActivity::class.java))
        }
        Ui.text(
            this, col,
            L.t(
                "这个功能需要「使用情况访问权限」才能生效（用来判断你现在在用哪个软件）；不开的话，上面选了也不会起作用，麦克风会继续在所有软件里显示。",
                "This needs \"usage access\" to work (so it can tell which app is in front). Without it, your choice above has no effect and the mic keeps showing everywhere."
            ),
            14f
        )
        statusUsage = Ui.text(this, col, "", 14f)
        Ui.button(this, col, L.t("打开使用情况访问设置", "Open usage access settings"), filled = false) {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }

        Ui.button(this, col, L.t("保存设置", "Save settings")) {
            saveFields()
            Toast.makeText(this, L.t("已保存", "Saved"), Toast.LENGTH_SHORT).show()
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
        cbReview?.let { prefs.reviewBeforeCopy = it.isChecked }
    }

    private fun hasUsageAccess(): Boolean {
        val ops = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun refreshStatus() {
        val micOk = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        statusMic?.text = if (micOk) L.t("✅ 麦克风权限已允许", "✅ Microphone allowed") else L.t("❌ 还没有麦克风权限", "❌ Microphone not allowed yet")
        val overlayOk = Settings.canDrawOverlays(this)
        statusOverlay?.text = if (overlayOk) L.t("✅ 悬浮窗权限已允许", "✅ Overlay permission allowed") else L.t("❌ 还没有悬浮窗权限", "❌ Overlay permission not allowed yet")
        statusUsage?.text = if (hasUsageAccess())
            L.t("✅ 使用情况访问权限已允许", "✅ Usage access allowed")
        else
            L.t("（未开启，应用名单不会生效）", "(Not enabled — the app list will have no effect)")
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refreshStatus()
    }
}
