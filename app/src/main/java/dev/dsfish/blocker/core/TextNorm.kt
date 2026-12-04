package dev.dsfish.blocker.core

import java.text.Normalizer
import java.util.Locale

/**
 * 匹配前的统一归一化：NFKC（全角转半角、兼容字符折叠）+ 去零宽 + 折叠空白 + 小写。
 * 目的是让「鲸 鱼」「鲸\u200b鱼」「ＡＩ」这类绕过手段失效。
 */
object TextNorm {
    private val ZERO_WIDTH = Regex("[\\u200b-\\u200f\\u2060\\ufeff]")
    private val SPACES = Regex("[\\u00a0\\u3000\\s]+")

    fun normalize(raw: String): String {
        if (raw.isEmpty()) return ""
        val folded = Normalizer.normalize(raw, Normalizer.Form.NFKC)
        return SPACES.replace(ZERO_WIDTH.replace(folded, ""), " ")
            .trim()
            .lowercase(Locale.ROOT)
    }
}
