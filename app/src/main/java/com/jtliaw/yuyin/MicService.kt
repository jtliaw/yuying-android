package com.jtliaw.yuyin

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.TextView
import android.widget.Toast
import java.io.ByteArrayOutputStream

/**
 * 无障碍服务：检测输入法（Gboard）窗口出现 → 在键盘上方显示悬浮麦克风；
 * 点一下录音，再点一下识别，文字填入当前输入框。
 */
class MicService : AccessibilityService() {

    private val ui = Handler(Looper.getMainLooper())
    private var wm: WindowManager? = null
    private var bubble: TextView? = null
    private var shown = false

    // 0 空闲，1 录音中，2 识别中
    private var state = 0
    @Volatile private var recording = false
    private var recorder: AudioRecord? = null
    private var recThread: Thread? = null
    private var pcmBuf: ByteArrayOutputStream? = null

    private val refreshRun = Runnable { refresh() }

    override fun onServiceConnected() {
        super.onServiceConnected()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        ui.removeCallbacks(refreshRun)
        ui.postDelayed(refreshRun, 120)
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        cancelRecording()
        hide()
        super.onDestroy()
    }

    // ---------- 跟随键盘 ----------

    private fun refresh() {
        try {
            var ime: Rect? = null
            val ws = windows
            if (ws != null) {
                for (w in ws) {
                    if (w.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD) {
                        val r = Rect()
                        w.getBoundsInScreen(r)
                        ime = r
                    }
                }
            }
            if (ime == null || ime.height() < 100) {
                if (state == 1) cancelRecording()
                hide()
                return
            }
            val root = rootInActiveWindow
            val focus = root?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            if (focus != null && focus.isPassword) {      // 密码框：不显示，也不读取任何内容
                if (state == 1) cancelRecording()
                hide()
                return
            }
            val pkg = (focus?.packageName ?: root?.packageName)?.toString()
            if (pkg == null || isExcluded(pkg)) {
                if (state == 1) cancelRecording()
                hide()
                return
            }
            show(ime.top)
        } catch (e: Exception) {
            // 窗口信息偶尔取不到，下一次事件会再试
        }
    }

    private fun isExcluded(pkg: String): Boolean {
        val p = Prefs(this)
        val set = p.pkgs(p.mode)
        return if (p.mode == "include") pkg !in set else pkg in set
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

    private fun show(imeTop: Int) {
        val size = dp(52)
        val x = resources.displayMetrics.widthPixels - size - dp(12)
        val y = imeTop - size - dp(8)
        if (bubble == null) {
            val tv = TextView(this)
            tv.gravity = Gravity.CENTER
            tv.textSize = 24f
            tv.setTextColor(Color.WHITE)
            tv.elevation = dp(6).toFloat()
            tv.setOnClickListener { onTap() }
            bubble = tv
            updateBubble()
        }
        val lp = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = x
        lp.y = y
        val b = bubble ?: return
        if (!shown) {
            wm?.addView(b, lp)
            shown = true
        } else {
            wm?.updateViewLayout(b, lp)
        }
    }

    private fun hide() {
        val b = bubble
        if (shown && b != null) {
            try {
                wm?.removeView(b)
            } catch (e: Exception) {
            }
        }
        shown = false
    }

    private fun updateBubble() {
        val b = bubble ?: return
        val color = when (state) {
            1 -> 0xFFD32F2F.toInt()
            2 -> 0xFF757575.toInt()
            else -> 0xFF2E7D32.toInt()
        }
        b.text = when (state) {
            1 -> "⏹"
            2 -> "⏳"
            else -> "🎤"
        }
        val bg = GradientDrawable()
        bg.shape = GradientDrawable.OVAL
        bg.setColor(color)
        b.background = bg
    }

    private fun toast(msg: String) {
        ui.post { Toast.makeText(this, msg, Toast.LENGTH_LONG).show() }
    }

    private fun openApp() {
        val i = Intent(this, MainActivity::class.java)
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(i)
    }

    // ---------- 录音 ----------

    private fun onTap() {
        when (state) {
            0 -> startRecording()
            1 -> stopAndRecognize()
            else -> {}
        }
    }

    private fun startRecording() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            toast("还没有麦克风权限，请先在「语音」应用里允许")
            openApp()
            return
        }
        val p = Prefs(this)
        if (p.geminiKey.isBlank() && p.groqKey.isBlank()) {
            toast("还没有填云端密钥，请先在「语音」应用里填写")
            openApp()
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
                toast("麦克风打不开（可能被别的程序占用）")
                return
            }
            r.startRecording()
            if (r.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                r.release()
                toast("录音没能开始（可能被系统限制了后台录音）")
                return
            }
            r
        } catch (e: Exception) {
            toast("录音失败：" + (e.message ?: e.javaClass.simpleName))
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
            if (recording) ui.post { stopAndRecognize() }   // 超过 2 分钟自动结束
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
                if (pcm.size < Recognizer.SR) {               // 少于 0.5 秒
                    toast("说话时间太短")
                } else if (isSilent(pcm)) {
                    toast("录到的是静音。可能是系统限制了后台录音，或麦克风被关闭")
                } else {
                    val text = Recognizer(Prefs(this)).recognize(pcm)
                    ui.post { fill(text) }
                }
            } catch (e: Exception) {
                toast("识别失败：" + (e.message ?: e.javaClass.simpleName))
            } finally {
                ui.post {
                    state = 0
                    updateBubble()
                    refresh()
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

    // ---------- 填入文字 ----------

    private fun fill(text: String) {
        if (text.isBlank()) {
            toast("没听到声音")
            return
        }
        val focus = rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (focus == null) {
            copyToClipboard(text)
            toast("找不到输入框，文字已复制，请手动粘贴")
            return
        }
        if (focus.isPassword) return
        val cur = if (focus.isShowingHintText) "" else (focus.text?.toString() ?: "")
        var s = focus.textSelectionStart
        var e = focus.textSelectionEnd
        if (s < 0 || e < 0) {
            s = cur.length
            e = cur.length
        }
        if (s > e) {
            val t = s
            s = e
            e = t
        }
        s = s.coerceIn(0, cur.length)
        e = e.coerceIn(0, cur.length)
        val newText = cur.substring(0, s) + text + cur.substring(e)
        val args = Bundle()
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, newText)
        val ok = focus.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (ok) {
            val sel = Bundle()
            sel.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, s + text.length)
            sel.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, s + text.length)
            focus.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, sel)
        } else {
            copyToClipboard(text)
            if (!focus.performAction(AccessibilityNodeInfo.ACTION_PASTE)) {
                toast("这个输入框不接受自动填入，文字已复制，请手动粘贴")
            }
        }
    }

    private fun copyToClipboard(text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("yuyin", text))
    }
}
