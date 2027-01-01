package com.jtliaw.yuyin

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.TextView
import android.widget.Toast

/**
 * 点图标打开：配置齐全就直接开启悬浮麦克风，不用每次都经过设置页；
 * 配置不齐全（第一次用、权限没给全、没填密钥）才会提示去设置。
 * 界面语言跟系统走：系统中文就中文，其他语言一律英文（见 L.kt）。
 */
class MainActivity : Activity() {
    private lateinit var prefs: Prefs
    private var autoTried = false
    private var statusText: TextView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        render()
    }

    override fun onResume() {
        super.onResume()
        if (prefs.consented) render()
    }

    private fun micOk() = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    private fun overlayOk() = Settings.canDrawOverlays(this)
    private fun notifOk(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    private fun hasKey() = prefs.geminiKey.isNotBlank() || prefs.groqKey.isNotBlank()
    private fun ready() = micOk() && overlayOk() && notifOk() && hasKey()

    private fun render() {
        statusText = null
        if (!prefs.consented) {
            renderIntro()
        } else if (!ready()) {
            renderSetupNeeded()
        } else {
            renderReady()
        }
    }

    // ---------- 首页说明（第一次用必须点「我已了解并同意」）----------

    private val introZh = listOf(
        "本软件为马来西亚的语言环境设计，适合华语＋马来文、英文＋华语等；其他地方也能使用，但没有专门优化。",
        "悬浮麦克风由你自己开关（不跟着键盘自动出现）：点一下开始说话，再点一下结束，文字会自动复制到剪贴板，自己长按输入框粘贴。用 Gboard 的话，复制后候选栏通常会出现剪贴板提示，点一下更快。长按麦克风图标可以快速关闭它。",
        "需要「悬浮窗」权限显示麦克风按钮；可选「使用情况访问权限」用于应用名单。这两个都不是无障碍服务，不会读取你的屏幕内容或其他软件里的文字。",
        "识别时，录音会上传到你自己填写密钥的云端服务（Gemini / Groq），请勿用于涉及隐私的内容。",
        "识别结果可能出错，药品、金额、证件等重要内容请人工核对。"
    )
    private val introEn = listOf(
        "This app is designed for the language environment in Malaysia, suited to Chinese + Malay, English + Chinese and similar mixes.",
        "You turn the floating mic on/off yourself (it does not follow the keyboard automatically). Tap to start speaking, tap again to stop — the text is copied to the clipboard for you to paste. With Gboard, a clipboard suggestion usually appears in the suggestion bar after copying — tap it for a quicker paste. Long-press the mic icon to quickly turn it off.",
        "It needs the \"display over other apps\" permission to show the mic button; \"usage access\" is optional, used only for the app list. Neither of these is the Accessibility Service — they do not read your screen content or text in other apps.",
        "When recognising, your recording is uploaded to the cloud service (Gemini / Groq) for which you entered your own API key. Do not use it for private or sensitive content.",
        "Results may be wrong. Please double-check medicine, money amounts, ID numbers and other important content yourself."
    )

    private fun renderIntro() {
        val (sv, col) = Ui.page(this)
        Ui.text(this, col, L.t("欢迎使用「语音」", "Welcome to Yuyin (语音)"), 24f, true, 0)
        Ui.text(this, col, L.t("请先阅读以下说明：", "Please read the following:"), 16f, true, 12)
        val items = if (L.zh) introZh else introEn
        for ((i, s) in items.withIndex()) Ui.text(this, col, "${i + 1}. $s", 16f, false, 12)
        Ui.button(this, col, L.t("我已了解并同意", "I understand and agree")) {
            prefs.consented = true
            render()
        }
        setContentView(sv)
    }

    // ---------- 还没配置齐全 ----------

    private fun renderSetupNeeded() {
        val (sv, col) = Ui.page(this)
        Ui.text(this, col, L.t("语音", "Yuyin"), 24f, true, 0)
        Ui.text(this, col, L.t("还差一步才能使用：", "Just one more step:"), 18f, true, 16)
        if (!micOk()) Ui.text(this, col, L.t("・还没允许麦克风", "・Microphone not yet allowed"))
        if (!overlayOk()) Ui.text(this, col, L.t("・还没允许在其他应用上层显示", "・\"Display over other apps\" not yet allowed"))
        if (!notifOk()) Ui.text(this, col, L.t("・还没允许通知", "・Notifications not yet allowed"))
        if (!hasKey()) Ui.text(this, col, L.t("・还没填云端密钥（Gemini 或 Groq，至少一个）", "・No cloud API key yet (Gemini or Groq, at least one)"))
        Ui.button(this, col, L.t("进入设置", "Go to Settings")) {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        setContentView(sv)
    }

    // ---------- 配置齐全：直接开启，显示精简状态 ----------

    private fun renderReady() {
        if (!autoTried) {
            autoTried = true
            if (!prefs.floatOn) {
                startFloat()
                Toast.makeText(this, L.t("悬浮麦克风已开启", "Floating mic turned on"), Toast.LENGTH_SHORT).show()
            }
        }
        val (sv, col) = Ui.page(this)
        Ui.text(this, col, L.t("语音", "Yuyin"), 26f, true, 0)
        statusText = Ui.text(this, col, "", 16f, top = 14)
        val toggleBtn = Ui.button(this, col, "") { toggleFloat(); render() }
        Ui.button(this, col, L.t("设置", "Settings"), filled = false) {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        setContentView(sv)
        statusText?.text = if (prefs.floatOn)
            L.t("🟢 悬浮麦克风运行中，长按它的图标可以快速关闭", "🟢 Floating mic is running — long-press its icon to quickly turn it off")
        else
            L.t("⚪ 悬浮麦克风已关闭", "⚪ Floating mic is off")
        toggleBtn.text = if (prefs.floatOn) L.t("关闭悬浮麦克风", "Turn off floating mic") else L.t("开启悬浮麦克风", "Turn on floating mic")
    }

    // ---------- 悬浮服务开关 ----------

    private fun startFloat() {
        val i = Intent(this, FloatMicService::class.java).setAction(FloatMicService.ACTION_START)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(i) else startService(i)
        prefs.floatOn = true
    }

    private fun toggleFloat() {
        if (!overlayOk()) {
            Toast.makeText(this, L.t("请先到设置里允许「在其他应用上层显示」", "Please allow \"display over other apps\" in Settings first"), Toast.LENGTH_LONG).show()
            return
        }
        if (!micOk()) {
            Toast.makeText(this, L.t("请先到设置里允许麦克风权限", "Please allow microphone access in Settings first"), Toast.LENGTH_LONG).show()
            return
        }
        if (prefs.floatOn) {
            startService(Intent(this, FloatMicService::class.java).setAction(FloatMicService.ACTION_STOP))
            prefs.floatOn = false
        } else {
            startFloat()
        }
    }
}
