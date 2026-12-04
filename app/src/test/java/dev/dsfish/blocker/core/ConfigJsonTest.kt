package dev.dsfish.blocker.core

import dev.dsfish.blocker.core.config.ConfigJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConfigJsonTest {

    @Test
    fun `round trip keeps every field`() {
        val config = FilterConfig(
            ruleEnabled = false,
            ruleText = "肥鱼\nname:鲸",
            exceptionText = "name:官方",
            ruleMode = RuleMode.REGEX,
            defaultField = MatchField.TEXT,
            presetIds = setOf("p1", "p3"),
            scoreEnabled = true,
            fastPath = FastPathConfig(
                fp1NameFish = true,
                fp2NameFishWithAt = false,
                fp3Summon = true,
                fp4AnyAt = true,
            ),
            threshold = 77,
            protectLevel5 = false,
            protectOfficial = true,
            protectUp = false,
            ruleHonorsGuards = true,
            keepPinned = false,
            maxAutoDropRatio = 0.5,
            markOnly = true,
            whitelist = setOf(1L, 2L),
            blocklist = setOf(3L),
        )

        val decoded = ConfigJson.decode(ConfigJson.encode(config))
        assertEquals(config, decoded)
    }

    @Test
    fun `invalid payload returns null`() {
        assertNull(ConfigJson.decode("not json"))
        assertNull(ConfigJson.decode("{}"))
    }
}
