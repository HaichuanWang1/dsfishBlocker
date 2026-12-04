package dev.dsfish.blocker.core.rule

import dev.dsfish.blocker.core.MatchField
import dev.dsfish.blocker.core.VerdictSource
import java.util.regex.Pattern

sealed interface Matcher {
    data class Keyword(val needle: String) : Matcher
    data class RegexMatcher(val pattern: Pattern, val source: String) : Matcher
}

data class Rule(
    val id: String,
    val fields: Set<MatchField>,
    val matcher: Matcher,
    val source: VerdictSource,
    val label: String,
)
