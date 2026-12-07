package com.jtliaw.yuyin

/**
 * 把"识别出来的文字"和"你手动改过的文字"做比较，找出哪一小段被换掉了，
 * 自动变成一条「错的 = 对的」替换规则，不用你自己再去设置里打字。
 */
object DiffLearn {
    data class Rule(val wrong: String, val right: String)

    // 英文/数字连成一个词算一个单位，中文和标点一个字算一个单位（中文没有空格分词）
    private fun tokenize(s: String): List<String> {
        val out = ArrayList<String>()
        val re = Regex("[A-Za-z0-9]+|[^\\sA-Za-z0-9]")
        for (m in re.findAll(s)) out.add(m.value)
        return out
    }

    /** original：AI 识别出的原文；edited：你手动改完的版本。返回能学到的替换规则（可能是空列表）。 */
    fun learn(original: String, edited: String): List<Rule> {
        if (original == edited) return emptyList()
        val a = tokenize(original)
        val b = tokenize(edited)
        val n = a.size
        val m = b.size
        if (n == 0 || m == 0) return emptyList()
        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) {
            for (j in m - 1 downTo 0) {
                dp[i][j] = if (a[i] == b[j]) dp[i + 1][j + 1] + 1 else maxOf(dp[i + 1][j], dp[i][j + 1])
            }
        }
        val rules = ArrayList<Rule>()
        var delBuf = StringBuilder()
        var insBuf = StringBuilder()
        fun flush() {
            val wrong = delBuf.toString().trim()
            val right = insBuf.toString().trim()
            delBuf = StringBuilder()
            insBuf = StringBuilder()
            if (wrong.isNotEmpty() && right.isNotEmpty() && wrong != right &&
                wrong.length in 1..30 && right.length in 1..30 &&
                !wrong.all { it.isDigit() }   // 纯数字（比如电话号码里改一个数字）多半是一次性的，不学
            ) {
                rules.add(Rule(wrong, right))
            }
        }
        var i = 0
        var j = 0
        while (i < n && j < m) {
            if (a[i] == b[j]) {
                flush()
                i++
                j++
            } else if (dp[i + 1][j] >= dp[i][j + 1]) {
                delBuf.append(a[i]); i++
            } else {
                insBuf.append(b[j]); j++
            }
        }
        while (i < n) { delBuf.append(a[i]); i++ }
        while (j < m) { insBuf.append(b[j]); j++ }
        flush()
        return rules
    }
}
