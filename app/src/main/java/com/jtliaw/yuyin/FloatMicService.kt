package com.jtliaw.yuyin

import android.app.AppOpsManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.io.ByteArrayOutputStream
import kotlin.math.abs

/**
 * 悬浮麦克风：不再跟着 Gboard，自己开、自己关（主界面「开启／关闭悬浮麦克风」按钮控制）。
 * 不用无障碍服务：录音+识别后把文字复制到剪贴板，用户自己粘贴
 * （如果用 Gboard，复制后候选栏通常会出现一个剪贴板提示，点一下就贴好，不用长按菜单）。
 * 应用名单改用「使用情况访问权限」判断当前在用哪个软件，这个权限不会被本次的安装拦截挡住。
 */
class FloatMicService : Service() {
    companion object {
        const val ACTION_START = "com.jtliaw.yuyin.action.START"
        const val ACTION_STOP = "com.jtliaw.yuyin.action.STOP"
        const val CHANNEL_ID = "yuyin_mic"
        const val CHANNEL_DONE_ID = "yuyin_done"
        const val NOTIF_ID = 1
        const val NOTIF_DONE_ID = 2
    }

    private val ui = Handler(Looper.getMainLooper())
    private lateinit var wm: WindowManager
    private var bubble: TextView? = null
    private var shown = false
    private var running = false

    // 0 空闲，1 录音中，2 识别中（此时点麦克风没有反应）
    private var state = 0
    private var flashing = false   // 识别完成后短暂变蓝 ✅，纯提示用，不影响能不能点
    @Volatile private var recording = false
    private var recorder: AudioRecord? = null
    private var recThread: Thread? = null
    private var pcmBuf: ByteArrayOutputStream? = null

    // 拖动用
    private var downX = 0f
    private var downY = 0f
    private var startX = 0
    private var startY = 0
    private var moved = false
    private var downTime = 0L
    private var lp: WindowManager.LayoutParams? = null

    private val hideCheck = object : Runnable {
        override fun run() {
            refreshVisibility()
            ui.postDelayed(this, 1000)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(CHANNEL_ID, L.t("语音 悬浮麦克风", "Yuyin floating mic"), NotificationManager.IMPORTANCE_MIN)
            nm.createNotificationChannel(ch)
            // 单独一条通知通道，用来提醒"识别完成"，带提示音/震动，不会像常驻通知那样被静音
            val chDone = NotificationChannel(CHANNEL_DONE_ID, L.t("语音 识别完成提醒", "Yuyin recognition-done alert"), NotificationManager.IMPORTANCE_DEFAULT)
            nm.createNotificationChannel(chDone)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelfSafely()
                return START_NOT_STICKY
            }
            else -> startFloating()
        }
        return START_STICKY
    }

    private fun notification(): Notification {
        val stopIntent = Intent(this, FloatMicService::class.java).setAction(ACTION_STOP)
        val stopPi = PendingIntent.getService(
            this, 0, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle(L.t("语音：悬浮麦克风开启中", "Yuyin: floating mic is on"))
            .setContentText(L.t("点一下结束时会把录音也停掉", "Tap to also stop recording"))
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, L.t("关闭悬浮麦克风", "Turn off floating mic"), stopPi).build())
            .build()
    }

    private fun startFloating() {
        if (running) return
        running = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIF_ID, notification())
        }
        addBubble()
        ui.post(hideCheck)
    }

    private fun removeReviewBox() {
        val r = reviewBox
        if (r != null) {
            try {
                wm.removeView(r)
            } catch (e: Exception) {
            }
            reviewBox = null
        }
    }

    private fun stopSelfSafely() {
        running = false
        ui.removeCallbacks(hideCheck)
        cancelRecording()
        removeReviewBox()
        removeBubble()
        stopForeground(true)
        stopSelf()
    }

    override fun onDestroy() {
        ui.removeCallbacks(hideCheck)
        cancelRecording()
        removeReviewBox()
        removeBubble()
        super.onDestroy()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

    // ---------- 悬浮气泡 ----------

    private fun addBubble() {
        if (bubble != null) return
        val size = dp(52)
        val tv = TextView(this)
        tv.gravity = Gravity.CENTER
        tv.textSize = 24f
        tv.setTextColor(Color.WHITE)
        bubble = tv
        updateBubble()
        val params = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM,
            PixelFormat.TRANSLUCENT
        )
        params.gravity = Gravity.TOP or Gravity.START
        params.x = resources.displayMetrics.widthPixels - size - dp(12)
        params.y = resources.displayMetrics.heightPixels / 2
        lp = params
        tv.setOnTouchListener { v, e ->
            val p = lp ?: return@setOnTouchListener false
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX
                    downY = e.rawY
                    startX = p.x
                    startY = p.y
                    moved = false
                    downTime = SystemClock.elapsedRealtime()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - downX).toInt()
                    val dy = (e.rawY - downY).toInt()
                    if (abs(dx) > 8 || abs(dy) > 8) moved = true
                    p.x = startX + dx
                    p.y = startY + dy
                    try {
                        wm.updateViewLayout(v, p)
                    } catch (ex: Exception) {
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        val held = SystemClock.elapsedRealtime() - downTime
                        if (held >= 550) {
                            // 长按：快速退出，不弹菜单，直接关闭悬浮麦克风
                            Prefs(this@FloatMicService).floatOn = false
                            toast(L.t("悬浮麦克风已关闭", "Floating mic turned off"))
                            stopSelfSafely()
                        } else {
                            onTap()
                        }
                    }
                    true
                }
                else -> false
            }
        }
        try {
            wm.addView(tv, params)
            shown = true
        } catch (e: Exception) {
            toast(L.t("悬浮窗权限还没开启，无法显示麦克风", "Overlay permission not granted yet — can't show the mic"))
        }
    }

    private fun removeBubble() {
        val b = bubble
        if (shown && b != null) {
            try {
                wm.removeView(b)
            } catch (e: Exception) {
            }
        }
        shown = false
        bubble = null
    }

    private fun updateBubble() {
        val b = bubble ?: return
        val color = when {
            flashing -> 0xFF1565C0.toInt()
            state == 1 -> 0xFFD32F2F.toInt()
            state == 2 -> 0xFF757575.toInt()
            else -> 0xFF2E7D32.toInt()
        }
        b.text = when {
            flashing -> "✅"
            state == 1 -> "⏹"
            state == 2 -> "⏳"
            else -> "🎤"
        }
        val bg = GradientDrawable()
        bg.shape = GradientDrawable.OVAL
        bg.setColor(color)
        b.background = bg
    }

    /** 识别完成：麦克风先闪一下蓝色 ✅ 提醒你看一眼，2 秒后变回绿色。 */
    private fun flashDone() {
        flashing = true
        updateBubble()
        ui.postDelayed({
            flashing = false
            updateBubble()
        }, 2000)
    }

    /** 顶部通知栏发一条"识别完成"的提醒，不会像 Toast 几秒就消失，切到别的 App 也能看到。 */
    private fun notifyDone(text: String) {
        val preview = text.take(40) + (if (text.length > 40) "…" else "")
        val body = L.t("请到输入框长按粘贴：$preview", "Long-press the input box to paste: $preview")
        val n = Notification.Builder(this, CHANNEL_DONE_ID)
            .setContentTitle(L.t("语音识别完成，文字已复制", "Recognition done — text copied"))
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setAutoCancel(true)
            .build()
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_DONE_ID, n)
    }

    private fun toast(msg: String) {
        ui.post { Toast.makeText(this, msg, Toast.LENGTH_LONG).show() }
    }

    // ---------- 应用名单（用「使用情况访问权限」判断当前前台应用，不用无障碍服务）----------

    private fun hasUsageAccess(): Boolean {
        val ops = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = ops.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun currentForegroundPkg(): String? {
        if (!hasUsageAccess()) return null
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val end = System.currentTimeMillis()
        val begin = end - 10_000
        val events = usm.queryEvents(begin, end)
        var pkg: String? = null
        val ev = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(ev)
            if (ev.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND ||
                ev.eventType == UsageEvents.Event.ACTIVITY_RESUMED
            ) {
                pkg = ev.packageName
            }
        }
        return pkg
    }

    private fun isExcluded(pkg: String): Boolean {
        val p = Prefs(this)
        val set = p.pkgs(p.mode)
        return if (p.mode == "include") pkg !in set else pkg in set
    }

    private fun refreshVisibility() {
        if (!running) return
        val pkg = currentForegroundPkg()
        val hide = pkg != null && pkg != packageName && isExcluded(pkg)
        val b = bubble ?: return
        if (hide) {
            if (state == 1) cancelRecording()
            b.visibility = android.view.View.GONE
        } else {
            b.visibility = android.view.View.VISIBLE
        }
    }

    // ---------- 录音（与之前版本相同的逻辑）----------

    private fun onTap() {
        when (state) {
            0 -> startRecording()
            1 -> stopAndRecognize()
            else -> {}
        }
    }

    private fun startRecording() {
        val p = Prefs(this)
        if (p.geminiKey.isBlank() && p.groqKey.isBlank()) {
            toast(L.t("还没有填云端密钥，请先在「语音」应用里填写", "No cloud API key yet — please fill it in the Yuyin app"))
            return
        }
        val sr = Recognizer.SR
        val minBuf = AudioRecord.getMinBufferSize(sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec: AudioRecord = try {
            val r = AudioRecord(
                MediaRecorder.AudioSource.MIC, sr,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuf * 2, sr)
            )
            if (r.state != AudioRecord.STATE_INITIALIZED) {
                r.release()
                toast(L.t("麦克风打不开（可能被别的程序占用）", "Couldn't open the microphone (may be in use by another app)"))
                return
            }
            r.startRecording()
            if (r.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                r.release()
                toast(L.t("录音没能开始", "Recording did not start"))
                return
            }
            r
        } catch (e: SecurityException) {
            toast(L.t("还没有麦克风权限，请先在「语音」应用里允许", "No microphone permission yet — please allow it in the Yuyin app"))
            return
        } catch (e: Exception) {
            toast(L.t("录音失败：", "Recording failed: ") + (e.message ?: e.javaClass.simpleName))
            return
        }
        val out = ByteArrayOutputStream()
        pcmBuf = out
        recorder = rec
        recording = true
        state = 1
        updateBubble()
        recThread = Thread {
            val buf = ByteArray(3200)
            val start = SystemClock.elapsedRealtime()
            while (recording && SystemClock.elapsedRealtime() - start < 120_000) {
                val n = rec.read(buf, 0, buf.size)
                if (n > 0) {
                    synchronized(out) { out.write(buf, 0, n) }
                } else if (n < 0) {
                    break
                }
            }
            if (recording) ui.post { stopAndRecognize() }
        }.also { it.start() }
    }

    private fun releaseRecorder() {
        val rec = recorder
        recorder = null
        try {
            rec?.stop()
        } catch (e: Exception) {
        }
        try {
            rec?.release()
        } catch (e: Exception) {
        }
    }

    private fun cancelRecording() {
        if (state != 1) return
        recording = false
        val th = recThread
        Thread {
            try {
                th?.join(2000)
            } catch (e: Exception) {
            }
            releaseRecorder()
        }.start()
        state = 0
        updateBubble()
    }

    private fun stopAndRecognize() {
        if (state != 1) return
        recording = false
        state = 2
        updateBubble()
        val th = recThread
        val out = pcmBuf
        Thread {
            try {
                th?.join(2000)
            } catch (e: Exception) {
            }
            releaseRecorder()
            val pcm = if (out != null) synchronized(out) { out.toByteArray() } else ByteArray(0)
            try {
                if (pcm.size < Recognizer.SR) {
                    toast(L.t("说话时间太短", "Spoke for too short a time"))
                } else if (isSilent(pcm)) {
                    toast(L.t("录到的是静音，请检查麦克风权限或离麦克风近一点", "Recording was silent — check mic permission or speak closer to the phone"))
                } else {
                    val text = Recognizer(Prefs(this)).recognize(pcm)
                    ui.post {
                        if (Prefs(this).reviewBeforeCopy) showReview(text) else fill(text)
                    }
                }
            } catch (e: Exception) {
                toast(L.t("识别失败：", "Recognition failed: ") + (e.message ?: e.javaClass.simpleName))
            } finally {
                ui.post {
                    state = 0
                    updateBubble()
                }
            }
        }.start()
    }

    private fun isSilent(pcm: ByteArray): Boolean {
        var i = 0
        while (i + 1 < pcm.size) {
            val v = (pcm[i].toInt() and 0xFF) or (pcm[i + 1].toInt() shl 8)
            if (v.toShort().toInt() != 0) return false
            i += 2
        }
        return true
    }

    // ---------- 识别后先给你改一下（改过的地方自动学成替换规则）----------

    private var reviewBox: LinearLayout? = null

    private fun showReview(rawText: String) {
        if (rawText.isBlank()) {
            toast(L.t("没听到声音", "No speech was heard"))
            return
        }
        val container = LinearLayout(this)
        container.orientation = LinearLayout.VERTICAL
        container.setBackgroundColor(0xFFFFFFFF.toInt())
        container.setPadding(dp(16), dp(16), dp(16), dp(16))

        val label = TextView(this)
        label.text = L.t("可以直接改字，改完点「完成」：", "You can edit the text directly, then tap \"Done\":")
        label.setTextColor(0xFF424242.toInt())
        container.addView(label)

        val et = EditText(this)
        et.setText(rawText)
        et.setSelection(et.text?.length ?: 0)
        et.textSize = 16f
        et.setTextColor(Color.BLACK)
        val etBg = GradientDrawable()
        etBg.cornerRadius = dp(8).toFloat()
        etBg.setColor(0xFFF2F2F2.toInt())
        et.background = etBg
        et.setPadding(dp(10), dp(10), dp(10), dp(10))
        container.addView(et, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = dp(8) })

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.END
        val btn = Button(this)
        btn.text = L.t("✓ 完成", "✓ Done")
        btn.isAllCaps = false
        row.addView(btn)
        container.addView(row, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = dp(8) })

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            0,   // 不加 FLAG_NOT_FOCUSABLE：这个框就是要能打字、弹出键盘
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.BOTTOM
        lp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
            WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE

        btn.setOnClickListener {
            val edited = et.text?.toString() ?: rawText
            try {
                wm.removeView(container)
            } catch (e: Exception) {
            }
            reviewBox = null
            finishReview(rawText, edited)
        }

        try {
            wm.addView(container, lp)
            reviewBox = container
            et.requestFocus()
        } catch (e: Exception) {
            fill(rawText)
        }
    }

    private fun finishReview(original: String, edited: String) {
        val finalText = if (edited.isBlank()) original else edited
        if (finalText != original) {
            val learned = DiffLearn.learn(original, finalText)
            if (learned.isNotEmpty()) {
                val p = Prefs(this)
                val existing = Post.parseRules(p.rules).map { it.first }.toSet()
                val add = learned.filter { it.wrong !in existing }
                if (add.isNotEmpty()) {
                    val merged = (p.rules.trimEnd() + "\n" + add.joinToString("\n") { "${it.wrong} = ${it.right}" }).trim()
                    p.rules = merged
                    toast(L.t("已记住 ${add.size} 条修正，下次会自动套用", "Learned ${add.size} correction(s) — will apply automatically next time"))
                }
            }
        }
        fill(finalText)
    }

    private fun fill(text: String) {
        if (text.isBlank()) {
            toast(L.t("没听到声音", "No speech was heard"))
            return
        }
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("yuyin", text))
        flashDone()
        notifyDone(text)
    }
}
