package com.jtliaw.yuyin

/** 识别后的纠错。第一版只移植了第 4、5 步（固定写法 + 自定义替换规则）。其余分批加。 */
object Post {
    private fun isAsciiAlnum(c: Char) = c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9'

    fun parseRules(text: String): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        val splitter = Regex("\\s*(?:=|＝|→|->)\\s*")
        for (raw in text.lines()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val m = line.split(splitter, 2)
            if (m.size == 2 && m[0].trim().isNotEmpty() && m[1].trim().isNotEmpty()) {
                out.add(Pair(m[0].trim(), m[1].trim()))
            }
        }
        return out
    }

    private fun subRule(s: String, wrong: String, right: String): String {
        var pat = Regex.escape(wrong)
        if (isAsciiAlnum(wrong.first())) pat = "(?<![A-Za-z0-9])" + pat
        if (isAsciiAlnum(wrong.last())) pat += "(?![A-Za-z0-9])"
        return Regex(pat, RegexOption.IGNORE_CASE).replace(s, Regex.escapeReplacement(right))
    }

    fun applyRules(input: String, lang: String, rules: String): String {
        var s = input
        val ic = RegexOption.IGNORE_CASE
        s = Regex("(?<![A-Za-z])sendirian\\s+berhad(?![A-Za-z])", ic).replace(s, "Sdn Bhd")
        s = Regex("(?<![A-Za-z])sdn\\.?\\s*bhd\\.?(?![A-Za-z])", ic).replace(s, "Sdn Bhd")
        s = Regex("(?<![A-Za-z])berhad(?![A-Za-z])", ic).replace(s, "Bhd")
        val words = if (lang == "en") "nombor|no" else "nombor|no|number"
        s = Regex("(?<![A-Za-z])(?:$words)\\.?\\s*[:：]?\\s*(?=\\d)", ic).replace(s, "No. ")
        for ((wrong, right) in parseRules(rules)) {
            s = subRule(s, wrong, right)
        }
        return s
    }

    fun conv(s: String, lang: String, rules: String): String = applyRules(s, lang, rules)
}
