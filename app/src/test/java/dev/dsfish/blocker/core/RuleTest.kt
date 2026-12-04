package dev.dsfish.blocker.core

import dev.dsfish.blocker.core.rule.Matcher
import dev.dsfish.blocker.core.rule.RuleFilter
import dev.dsfish.blocker.core.rule.RuleParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleParserTest {

    @Test
    fun `parses default keyword rule`() {
        val result = RuleParser.parse("肥鱼", RuleMode.KEYWORD, MatchField.ANY, VerdictSource.RULE, "t")
        assertEquals(1, result.rules.size)
        assertTrue(result.errors.isEmpty())
        assertEquals(setOf(MatchField.ANY), result.rules[0].fields)
        assertTrue(result.rules[0].matcher is Matcher.Keyword)
    }

    @Test
    fun `parses field and mode prefixes in any order`() {
        val result = RuleParser.parse(
            """
            name:鲸
            re:text:^\d+[.、]
            text:kw:本鲸
            """.trimIndent(),
            RuleMode.KEYWORD,
            MatchField.ANY,
            VerdictSource.RULE,
            "t",
        )
        assertEquals(3, result.rules.size)
        assertEquals(setOf(MatchField.NAME), result.rules[0].fields)
        assertEquals(setOf(MatchField.TEXT), result.rules[1].fields)
        assertTrue(result.rules[1].matcher is Matcher.RegexMatcher)
        assertTrue(result.rules[2].matcher is Matcher.Keyword)
    }

    @Test
    fun `skips comments and blank lines`() {
        val result = RuleParser.parse(
            "# 注释\n\n  \n肥鱼\n",
            RuleMode.KEYWORD,
            MatchField.TEXT,
            VerdictSource.RULE,
            "t",
        )
        assertEquals(1, result.rules.size)
    }

    @Test
    fun `reports invalid regex without dropping the rest`() {
        val result = RuleParser.parse(
            "re:[unclosed\n肥鱼",
            RuleMode.KEYWORD,
            MatchField.TEXT,
            VerdictSource.RULE,
            "t",
        )
        assertEquals(1, result.rules.size)
        assertEquals(1, result.errors.size)
    }

    @Test
    fun `rejects overly long regex`() {
        val longPattern = "a".repeat(201)
        val result = RuleParser.parse("re:$longPattern", RuleMode.KEYWORD, MatchField.TEXT, VerdictSource.RULE, "t")
        assertTrue(result.rules.isEmpty())
        assertEquals(1, result.errors.size)
    }
}

class RuleFilterTest {

    private fun filter(
        rules: String,
        exceptions: String = "",
        mode: RuleMode = RuleMode.KEYWORD,
    ): RuleFilter {
        val parsed = RuleParser.parse(rules, mode, MatchField.ANY, VerdictSource.RULE, "rule")
        val except = RuleParser.parse(exceptions, mode, MatchField.ANY, VerdictSource.RULE, "except")
        return RuleFilter(parsed.rules, except.rules)
    }

    @Test
    fun `keyword matches name and text`() {
        val f = filter("肥鱼")
        assertNotNull(f.match(CommentView(mid = 1, name = "某某的大肥鱼", message = "路过")))
        assertNotNull(f.match(CommentView(mid = 2, name = "路人", message = "这里有大肥鱼")))
        assertNull(f.match(CommentView(mid = 3, name = "路人", message = "今天天气不错")))
    }

    @Test
    fun `keyword survives zero width and full width bypass`() {
        val f = filter("肥鱼")
        assertNotNull(f.match(CommentView(mid = 1, name = "路\u200b人", message = "大\u200b肥鱼")))
        assertNotNull(f.match(CommentView(mid = 2, name = "路人", message = "ＡＩ大肥鱼")))
    }

    @Test
    fun `mid field is exact`() {
        val f = filter("mid:12345")
        assertNotNull(f.match(CommentView(mid = 12345, name = "x", message = "y")))
        assertNull(f.match(CommentView(mid = 123456, name = "x", message = "y")))
    }

    @Test
    fun `exception wins`() {
        val f = filter("肥鱼", exceptions = "name:官方")
        val comment = CommentView(mid = 1, name = "官方大肥鱼", message = "x")
        assertNotNull(f.exceptionFor(comment))
        assertNotNull(f.match(comment))
    }

    @Test
    fun `regex mode matches text`() {
        val f = filter("""^\d+[.、]\s""", mode = RuleMode.REGEX)
        assertNotNull(f.match(CommentView(mid = 1, name = "x", message = "1. 第一点\n2. 第二点")))
        assertNull(f.match(CommentView(mid = 2, name = "x", message = "第一点")))
    }
}
