package com.jtliaw.yuyin

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Random

class HttpErr(val code: Int, message: String) : Exception(message)

/** 云端识别：Gemini 和 Groq，先试首选，失败换另一家。移植自电脑版 yuyin.py。 */
class Recognizer(private val p: Prefs) {

    companion object {
        const val SR = 16000
        const val GEMINI_URL = "https://generativelanguage.googleapis.com/v1beta/models"
        val GEMINI_FIRST = listOf("gemini-flash-lite-latest", "gemini-flash-latest")
        const val GROQ_URL = "https://api.groq.com/openai/v1/audio/transcriptions"
        const val GROQ_LIST_URL = "https://api.groq.com/openai/v1/models"
        const val UA = "yuyin/1.0"
        private val thinkOk = HashMap<String, Boolean>()

        const val MALAY_WORDS = "Jalan, Lorong, Persiaran, Lebuh, Lebuhraya, Taman, Bandar, Kampung, Seksyen, " +
            "Bukit, Kuala Lumpur, Petaling Jaya, Shah Alam, Subang Jaya, Klang, Johor Bahru, " +
            "Pulau Pinang, George Town, Ipoh, Melaka, Seremban, Kuching, Kota Kinabalu, " +
            "Selangor, Wilayah Persekutuan, Negeri Sembilan, Perak, Kedah, Pahang, " +
            "Terengganu, Kelantan, Sarawak, Sabah."
        private const val SCR = "简体中文"

        fun why(e: Throwable): String = when {
            e is HttpErr -> when (e.code) {
                400 -> L.t("请求被拒绝(400)", "Request rejected (400)")
                401, 403 -> L.t("密钥不对或没有权限(${e.code})", "Wrong key or no permission (${e.code})")
                404 -> L.t("找不到模型(404)", "Model not found (404)")
                429 -> L.t("额度用完或太频繁(429)", "Quota used up or too frequent (429)")
                in 500..599 -> L.t("服务器繁忙(${e.code})", "Server busy (${e.code})")
                else -> L.t("错误 ${e.code}", "Error ${e.code}")
            }
            e is UnknownHostException || e is SocketTimeoutException || e is ConnectException ->
                L.t("没网或连不上", "No network or can't connect")
            else -> e.message?.take(40) ?: e.javaClass.simpleName
        }
    }

    // ---------- 声音 ----------

    /** 输入：16 kHz 单声道 16 位小端 PCM。音量归一化后封成 WAV。 */
    private fun normalizedWav(pcm: ByteArray): ByteArray {
        val src = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN)
        val n = pcm.size / 2
        var peak = 0
        for (i in 0 until n) {
            val v = Math.abs(src.getShort(i * 2).toInt())
            if (v > peak) peak = v
        }
        val scale = if (peak > 0) minOf(0.9 * 32768.0 / peak, 8.0) else 1.0
        val out = ByteBuffer.allocate(44 + n * 2).order(ByteOrder.LITTLE_ENDIAN)
        out.put("RIFF".toByteArray())
        out.putInt(36 + n * 2)
        out.put("WAVE".toByteArray())
        out.put("fmt ".toByteArray())
        out.putInt(16)
        out.putShort(1)
        out.putShort(1)
        out.putInt(SR)
        out.putInt(SR * 2)
        out.putShort(2)
        out.putShort(16)
        out.put("data".toByteArray())
        out.putInt(n * 2)
        for (i in 0 until n) {
            val v = (src.getShort(i * 2) * scale).toInt().coerceIn(-32768, 32767)
            out.putShort(v.toShort())
        }
        return out.array()
    }

    // ---------- 网络 ----------

    private fun http(url: String, method: String, headers: Map<String, String>, body: ByteArray?, timeoutMs: Int): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 20000
            c.readTimeout = timeoutMs
            c.setRequestProperty("User-Agent", UA)
            for ((k, v) in headers) c.setRequestProperty(k, v)
            if (body != null) {
                c.doOutput = true
                c.outputStream.use { it.write(body) }
            }
            val code = c.responseCode
            val stream = if (code >= 400) c.errorStream else c.inputStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code >= 400) throw HttpErr(code, text.take(200))
            return text
        } finally {
            c.disconnect()
        }
    }

    // ---------- 提示词 ----------

    private fun hintWords(): String = p.hint

    private fun promptText(lang: String): String {
        val l = p.lang
        val hint = hintWords()
        if (l == "zhen") {
            return "以下是华语和英文夹杂的日常说话（马来西亚华人常见），各种语言保持原样，" +
                "例如：我明天下午 3 点有个 meeting，然后要 submit 那份 report。 $hint"
        }
        if (l == "auto") {
            return "Alamat di Malaysia: No. 12, Jalan Bunga Raya, Taman Desa, 58100 Kuala Lumpur. " +
                "门牌是 12 号。$MALAY_WORDS $hint"
        }
        if (lang == "en") return "The following is spoken English, with proper punctuation. $hint"
        if (lang == "ms") {
            return "Alamat di Malaysia: No. 12, Jalan Bunga Raya, Taman Desa, 58100 Kuala Lumpur, " +
                "Wilayah Persekutuan. $MALAY_WORDS Nombor: kosong, satu, dua, tiga, empat, lima, " +
                "enam, tujuh, lapan, sembilan, sepuluh, sebelas, enam belas, dua puluh, " +
                "empat puluh lapan, seratus, seribu. $hint"
        }
        return "以下是普通话的句子，使用${SCR}和标点符号。$hint"
    }

    private fun geminiAsk(): String {
        val hint = hintWords()
        var ask = when (p.lang) {
            "ms" -> "请逐字转写这段音频里的马来西亚马来文（Bahasa Melayu）语音，用马来文拼写输出，" +
                "不要翻译成中文或英文。地址里的数字请写成阿拉伯数字，例如 No. 12、50450。" +
                "数字即使是用华语说的，也写成阿拉伯数字，其余内容保持马来文。" +
                "常见地址用词：$MALAY_WORDS"
            "zhen" -> "这段音频是马来西亚华人说的，华语和英文可能夹杂在同一句话里（例如一句华语里夹着英文单词）。" +
                "请逐字转写：华语部分用$SCR，英文部分用英文拼写；每种语言保持它原本说的样子，" +
                "不要翻译，不要把它们统一成同一种语言。电话、金额、日期里的数字写成阿拉伯数字，其余按习惯书写。"
            "en" -> "请逐字转写这段音频里的英文语音，使用英文拼写和标点符号，不要翻译成其他语言。"
            "auto" -> "Transcribe this audio from a Malaysian speaker. " +
                "It may be Mandarin, Malay, or a mix of both. Rules: " +
                "1) Malay words are ALWAYS written in Malay (Latin letters), never translated or written as Chinese characters. " +
                "2) A Chinese number does NOT make the sentence Chinese. In an address, write numbers as digits, " +
                "for example 'Jalan Mawar 十二号' becomes 'No. 12, Jalan Mawar'. " +
                "3) Mandarin sentences are written in Simplified Chinese. Do not output English. " +
                "Common address words: $MALAY_WORDS "
            else -> "请逐字转写这段音频里的普通话语音，使用${SCR}和标点符号。"
        }
        ask += "只输出转写出的文字，不要添加任何解释、说明或引号。如果没有人说话，什么都不要输出。"
        if (hint.isNotBlank()) ask += "可能出现的词语：$hint。"
        return ask
    }

    // ---------- Gemini ----------

    private fun discoverGemini(): String {
        val txt = http("$GEMINI_URL?pageSize=200", "GET", mapOf("x-goog-api-key" to p.geminiKey), null, 20000)
        val arr = JSONObject(txt).optJSONArray("models") ?: JSONArray()
        val names = ArrayList<String>()
        for (i in 0 until arr.length()) {
            val m = arr.getJSONObject(i)
            val methods = m.optJSONArray("supportedGenerationMethods") ?: continue
            var ok = false
            for (j in 0 until methods.length()) if (methods.getString(j) == "generateContent") ok = true
            if (ok) names.add(m.optString("name").replace("models/", ""))
        }
        for (pref in GEMINI_FIRST) if (pref in names) return pref
        val re = Regex("gemini-\\d+(\\.\\d+)?-flash")
        val stable = names.filter { re.matches(it) }
        if (stable.isNotEmpty()) {
            return stable.maxWithOrNull(Comparator { a, b -> compareVersion(a, b) })!!
        }
        throw RuntimeException(L.t("找不到可用的 Gemini 模型", "No usable Gemini model found"))
    }

    private fun compareVersion(a: String, b: String): Int {
        val va = Regex("\\d+").findAll(a).map { it.value.toInt() }.toList()
        val vb = Regex("\\d+").findAll(b).map { it.value.toInt() }.toList()
        for (i in 0 until maxOf(va.size, vb.size)) {
            val x = va.getOrElse(i) { 0 }
            val y = vb.getOrElse(i) { 0 }
            if (x != y) return x.compareTo(y)
        }
        return 0
    }

    private fun geminiPost(model: String, body: JSONObject): JSONObject {
        val url = "$GEMINI_URL/$model:generateContent"
        val headers = mapOf("x-goog-api-key" to p.geminiKey, "Content-Type" to "application/json")
        val b = JSONObject(body.toString())
        if (thinkOk[model] != false) {
            b.getJSONObject("generationConfig").put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
        }
        fun once(x: JSONObject): JSONObject =
            JSONObject(http(url, "POST", headers, x.toString().toByteArray(Charsets.UTF_8), 40000))
        for (attempt in 0..1) {
            try {
                return once(b)
            } catch (e: HttpErr) {
                if (e.code == 400 && b.getJSONObject("generationConfig").has("thinkingConfig")) {
                    thinkOk[model] = false          // 这个型号不支持关闭思考：去掉再试
                    b.getJSONObject("generationConfig").remove("thinkingConfig")
                    return once(b)
                }
                if ((e.code == 500 || e.code == 503) && attempt == 0) {
                    Thread.sleep(1500)
                    continue
                }
                throw e
            }
        }
        throw RuntimeException(L.t("Gemini 没有返回", "Gemini returned nothing"))
    }

    private fun geminiText(model: String, body: JSONObject): String {
        val data = geminiPost(model, body)
        return try {
            val parts = data.getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts")
            val sb = StringBuilder()
            for (i in 0 until parts.length()) sb.append(parts.getJSONObject(i).optString("text", ""))
            sb.toString().trim()
        } catch (e: Exception) {
            ""
        }
    }

    private fun recognizeGemini(wav: ByteArray): String {
        val b64 = Base64.encodeToString(wav, Base64.NO_WRAP)
        val parts = JSONArray()
            .put(JSONObject().put("text", geminiAsk()))
            .put(JSONObject().put("inline_data", JSONObject().put("mime_type", "audio/wav").put("data", b64)))
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("parts", parts)))
            .put("generationConfig", JSONObject().put("temperature", 0))

        val models = ArrayList<String>()
        if (p.geminiModel.isNotEmpty()) models.add(p.geminiModel)
        for (m in GEMINI_FIRST) if (m !in models) models.add(m)

        var last: HttpErr? = null
        val tried = ArrayList<String>()

        fun attempt(m: String): String? {
            tried.add(m)
            try {
                val text = geminiText(m, body)
                if (p.geminiModel != m) p.geminiModel = m
                return text
            } catch (e: HttpErr) {
                last = e
                if (e.code in listOf(400, 404, 429, 500, 503)) return null   // 这个型号现在不行：换下一个
                throw e
            }
        }

        for (m in models) {
            val t = attempt(m)
            if (t != null) return t
        }
        if (last?.code == 404) {          // 别名都不存在：向谷歌查一次现在有哪些模型
            val m = try { discoverGemini() } catch (e: Exception) { null }
            if (m != null && m !in tried) {
                val t = attempt(m)
                if (t != null) return t
            }
        }
        throw last ?: RuntimeException(L.t("Gemini 失败", "Gemini failed"))
    }

    // ---------- Groq ----------

    private fun discoverGroq(): String {
        val txt = http(GROQ_LIST_URL, "GET", mapOf("Authorization" to "Bearer " + p.groqKey), null, 20000)
        val arr = JSONObject(txt).optJSONArray("data") ?: JSONArray()
        val ids = ArrayList<String>()
        for (i in 0 until arr.length()) {
            val id = arr.getJSONObject(i).optString("id")
            if (id.contains("whisper") && !id.contains("distil")) ids.add(id)
        }
        for (want in listOf("whisper-large-v3", "whisper-large-v3-turbo")) if (want in ids) return want
        if (ids.isNotEmpty()) return ids.sorted().last()
        throw RuntimeException(L.t("找不到可用的 Groq 语音模型", "No usable Groq speech model found"))
    }

    private fun groqCall(model: String, wav: ByteArray): String {
        val l = p.lang
        val fields = LinkedHashMap<String, String>()
        fields["model"] = model
        fields["temperature"] = "0"
        fields["response_format"] = "json"
        fields["prompt"] = promptText(if (l == "ms" || l == "en") l else "zh")
        if (l == "zh" || l == "ms" || l == "en") fields["language"] = l   // 夹杂模式不指定语言
        val boundary = "----yuyin" + java.lang.Long.toHexString(Random().nextLong())
        val out = java.io.ByteArrayOutputStream()
        for ((k, v) in fields) {
            out.write(("--$boundary\r\nContent-Disposition: form-data; name=\"$k\"\r\n\r\n$v\r\n").toByteArray(Charsets.UTF_8))
        }
        out.write(("--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"a.wav\"\r\n" +
            "Content-Type: audio/wav\r\n\r\n").toByteArray())
        out.write(wav)
        out.write("\r\n--$boundary--\r\n".toByteArray())
        val txt = http(
            GROQ_URL, "POST",
            mapOf("Authorization" to "Bearer " + p.groqKey, "Content-Type" to "multipart/form-data; boundary=$boundary"),
            out.toByteArray(), 30000
        )
        return JSONObject(txt).optString("text", "").trim()
    }

    private fun recognizeGroq(wav: ByteArray): String {
        val model = if (p.groqModel.isNotEmpty()) p.groqModel else pickGroq()
        try {
            return groqCall(model, wav)
        } catch (e: HttpErr) {
            if (e.code == 404) {
                val nm = pickGroq()
                if (nm != model) return groqCall(nm, wav)
            }
            throw e
        }
    }

    private fun pickGroq(): String {
        val m = discoverGroq()
        p.groqModel = m
        return m
    }

    // ---------- 入口 ----------

    /** 在后台线程调用。返回识别并纠错后的文字；全部失败抛出带说明的异常。 */
    fun recognize(pcm: ByteArray): String {
        val wav = normalizedWav(pcm)
        val order = listOf(p.provider) + listOf("gemini", "groq").filter { it != p.provider }
        val fails = ArrayList<String>()
        for (name in order) {
            if (p.key(name).isBlank()) continue
            val label = if (name == "gemini") "Gemini" else "Groq"
            try {
                val raw = if (name == "gemini") recognizeGemini(wav) else recognizeGroq(wav)
                return Post.conv(raw, p.lang, p.rules)
            } catch (e: Exception) {
                fails.add("$label " + L.t("失败：", "failed: ") + why(e))
            }
        }
        throw RuntimeException(if (fails.isEmpty()) L.t("没有可用的密钥", "No usable key") else fails.joinToString(L.t("；", "; ")))
    }
}
