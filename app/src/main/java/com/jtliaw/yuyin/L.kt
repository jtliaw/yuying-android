package com.jtliaw.yuyin

import java.util.Locale

/**
 * 界面语言：跟手机系统语言走，不需要用户手动选。
 * 系统是中文就用中文，其他任何语言（马来文、英文……）一律用英文。
 */
object L {
    val zh: Boolean = Locale.getDefault().language == "zh"

    /** t("中文", "English") → 按系统语言挑一个。 */
    fun t(zhText: String, en: String): String = if (zh) zhText else en
}
