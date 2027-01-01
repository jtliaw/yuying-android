package com.jtliaw.yuyin

import android.content.Context

class Prefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("yuyin", Context.MODE_PRIVATE)

    private fun str(k: String, d: String): String = sp.getString(k, d) ?: d
    private fun put(k: String, v: String) {
        sp.edit().putString(k, v).apply()
    }

    var consented: Boolean
        get() = sp.getBoolean("consented", false)
        set(v) {
            sp.edit().putBoolean("consented", v).apply()
        }

    var floatOn: Boolean
        get() = sp.getBoolean("float_on", false)
        set(v) {
            sp.edit().putBoolean("float_on", v).apply()
        }

    /** 识别完先弹小框给你改一下，再复制；改过的地方会自动学成替换规则。 */
    var reviewBeforeCopy: Boolean
        get() = sp.getBoolean("review_before_copy", true)
        set(v) {
            sp.edit().putBoolean("review_before_copy", v).apply()
        }

    /** zh 华语 / ms 马来文 / en 英文 / auto 华+马 / zhen 华+英 / mix 三语 */
    var lang: String
        get() = str("lang", "auto")
        set(v) {
            put("lang", v)
        }

    /** gemini 或 groq：先试哪个 */
    var provider: String
        get() = str("provider", "gemini")
        set(v) {
            put("provider", v)
        }

    var geminiKey: String
        get() = str("key_gemini", "")
        set(v) {
            put("key_gemini", v.trim())
        }

    var groqKey: String
        get() = str("key_groq", "")
        set(v) {
            put("key_groq", v.trim())
        }

    var geminiModel: String
        get() = str("model_gemini", "")
        set(v) {
            put("model_gemini", v)
        }

    var groqModel: String
        get() = str("model_groq", "whisper-large-v3")
        set(v) {
            put("model_groq", v)
        }

    var hint: String
        get() = str("hint", "")
        set(v) {
            put("hint", v)
        }

    var rules: String
        get() = str("rules", "")
        set(v) {
            put("rules", v)
        }

    /** exclude = 这些软件里不要弹出麦克风；include = 只在这些软件里显示 */
    var mode: String
        get() = str("mode", "exclude")
        set(v) {
            put("mode", v)
        }

    fun pkgs(mode: String): MutableSet<String> =
        HashSet(sp.getStringSet("pkgs_$mode", emptySet()) ?: emptySet())

    fun setPkgs(mode: String, s: Set<String>) {
        sp.edit().putStringSet("pkgs_$mode", HashSet(s)).apply()
    }

    fun key(p: String): String = if (p == "gemini") geminiKey else groqKey
}
