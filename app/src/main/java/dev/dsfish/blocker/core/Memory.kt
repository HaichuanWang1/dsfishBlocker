package dev.dsfish.blocker.core

/** 跨批次的账号记忆：白名单、自动黑名单、已确认的鱼名。实现可以是内存或 SharedPreferences。 */
interface Memory {
    fun isWhitelisted(mid: Long): Boolean
    fun isBlocked(mid: Long): Boolean
    fun blockedMids(): Set<Long>
    fun fishNames(): Set<String>
    fun rememberBlock(mid: Long, name: String, score: Int)
}

class InMemoryMemory(
    whitelist: Set<Long> = emptySet(),
    blocklist: Set<Long> = emptySet(),
) : Memory {
    private val white = whitelist.toMutableSet()
    private val blocked = blocklist.toMutableSet()
    private val names = HashSet<String>()

    override fun isWhitelisted(mid: Long): Boolean = mid in white
    override fun isBlocked(mid: Long): Boolean = mid in blocked
    override fun blockedMids(): Set<Long> = blocked
    override fun fishNames(): Set<String> = names

    override fun rememberBlock(mid: Long, name: String, score: Int) {
        blocked.add(mid)
        val normalized = TextNorm.normalize(name)
        if (normalized.isNotEmpty()) names.add(normalized)
    }
}
