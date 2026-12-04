package dev.dsfish.blocker.core.rule

import dev.dsfish.blocker.core.CommentView
import dev.dsfish.blocker.core.MatchField
import dev.dsfish.blocker.core.TextNorm

/**
 * 规则匹配器。一次判定只归一化一次昵称/正文/@对象，规则再多也不重复做字符串处理。
 */
class RuleFilter(
    private val rules: List<Rule>,
    private val exceptions: List<Rule>,
) {
    private class Subject(view: CommentView) {
        val name: String = TextNorm.normalize(view.name)
        val text: String = TextNorm.normalize(view.message)
        val ats: List<String> = view.atNames.map(TextNorm::normalize)
        val mid: String = view.mid.toString()
    }

    fun exceptionFor(view: CommentView): Rule? {
        if (exceptions.isEmpty()) return null
        val subject = Subject(view)
        return exceptions.firstOrNull { hits(it, subject) }
    }

    fun match(view: CommentView): Rule? {
        if (rules.isEmpty()) return null
        val subject = Subject(view)
        return rules.firstOrNull { hits(it, subject) }
    }

    private fun hits(rule: Rule, s: Subject): Boolean {
        for (field in rule.fields) {
            when (field) {
                MatchField.NAME -> if (test(rule.matcher, s.name, false)) return true
                MatchField.TEXT -> if (test(rule.matcher, s.text, false)) return true
                MatchField.AT -> if (s.ats.any { test(rule.matcher, it, false) }) return true
                MatchField.MID -> if (test(rule.matcher, s.mid, true)) return true
                MatchField.ANY ->
                    if (test(rule.matcher, s.name, false) ||
                        test(rule.matcher, s.text, false) ||
                        s.ats.any { test(rule.matcher, it, false) }
                    ) return true
            }
        }
        return false
    }

    private fun test(matcher: Matcher, haystack: String, exact: Boolean): Boolean {
        if (haystack.isEmpty()) return false
        return when (matcher) {
            is Matcher.Keyword -> {
                if (matcher.needle.isEmpty()) false
                else if (exact) haystack == matcher.needle
                else haystack.contains(matcher.needle)
            }
            is Matcher.RegexMatcher -> matcher.pattern.matcher(haystack).find()
        }
    }
}
