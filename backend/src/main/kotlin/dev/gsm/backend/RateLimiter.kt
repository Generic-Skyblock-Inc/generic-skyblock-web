package dev.gsm.backend

sealed interface RateLimitResult {
    data object Allowed : RateLimitResult
    data class Denied(val retryAfterSeconds: Long) : RateLimitResult
}

class RateLimiter(
    private val maxRequests: Int,
    private val windowMillis: Long = 60_000L,
    private val maxKeys: Int = 8_192,
    private val clockMillis: () -> Long = System::currentTimeMillis,
) {
    init {
        require(maxRequests > 0) { "maxRequests must be positive" }
        require(windowMillis > 0) { "windowMillis must be positive" }
        require(maxKeys > 0) { "maxKeys must be positive" }
    }

    private val lock = Any()
    private val buckets = LinkedHashMap<String, ArrayDeque<Long>>(64, 0.75f, true)

    fun tryAcquire(key: String): RateLimitResult = synchronized(lock) {
        val now = clockMillis()
        val cutoff = now - windowMillis

        var deque = buckets[key]
        if (deque == null) {
            if (buckets.size >= maxKeys) {
                pruneExpired(cutoff)
                while (buckets.size >= maxKeys) {
                    val oldest = buckets.entries.iterator().next()
                    buckets.remove(oldest.key)
                }
            }
            deque = ArrayDeque()
            buckets[key] = deque
        } else {
            while (deque.isNotEmpty() && deque.first() <= cutoff) {
                deque.removeFirst()
            }
        }

        if (deque.size >= maxRequests) {
            val waitMillis = (deque.first() + windowMillis) - now
            val retryAfterSeconds = ((waitMillis + 999L) / 1000L).coerceAtLeast(1L)
            return RateLimitResult.Denied(retryAfterSeconds)
        }

        deque.addLast(now)
        RateLimitResult.Allowed
    }

    private fun pruneExpired(cutoff: Long) {
        val iter = buckets.entries.iterator()
        while (iter.hasNext()) {
            val deque = iter.next().value
            while (deque.isNotEmpty() && deque.first() <= cutoff) {
                deque.removeFirst()
            }
            if (deque.isEmpty()) {
                iter.remove()
            }
        }
    }
}
