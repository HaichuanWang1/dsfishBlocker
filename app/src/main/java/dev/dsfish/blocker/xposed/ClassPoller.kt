package dev.dsfish.blocker.xposed

/**
 * 轮询等待宿主类出现。
 *
 * 之前用 `ClassLoader.loadClass` 钩子做「类加载即挂 hook」，在 Android 14 + 旧框架上
 * 会让宿主拿到 null Class（HiltApplication / Cronet 直接崩），所以改成
 * `Class.forName(name, false, cl)` 轮询：不碰类加载器，代价只是最多几百毫秒。
 */
object ClassPoller {
    fun watch(
        classLoader: ClassLoader,
        names: List<String>,
        timeoutMs: Long = 60_000,
        onFound: (Class<*>) -> Unit,
    ) {
        val thread = Thread({
            val pending = LinkedHashSet(names)
            val deadline = System.currentTimeMillis() + timeoutMs
            while (pending.isNotEmpty() && System.currentTimeMillis() < deadline) {
                val iterator = pending.iterator()
                while (iterator.hasNext()) {
                    val name = iterator.next()
                    val clazz = runCatching { Class.forName(name, false, classLoader) }.getOrNull()
                    if (clazz != null) {
                        iterator.remove()
                        runCatching { onFound(clazz) }
                    }
                }
                if (pending.isEmpty()) break
                runCatching { Thread.sleep(500) }
            }
        }, "DSFish-Poller")
        thread.isDaemon = true
        thread.start()
    }
}
