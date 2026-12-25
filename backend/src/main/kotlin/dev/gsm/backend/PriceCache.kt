package dev.gsm.backend

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import org.slf4j.LoggerFactory
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

enum class LowestBinKeys { NEU, SKYBLOCKER }

data class LowestBinSource(val url: String, val keys: LowestBinKeys)

@Serializable
private data class StoredLowestBin(val source: String, val fetchedAtMillis: Long, val prices: Map<String, Double>)

class PriceCache(
    private val http: HttpClient,
    private val json: Json,
    private val file: Path,
    private val refreshMillis: Long,
    private val sources: List<LowestBinSource> = DEFAULT_SOURCES,
    private val clockMillis: () -> Long = System::currentTimeMillis,
) {
    data class Snapshot(val body: String, val source: String, val fetchedAtMillis: Long, val items: Int)

    private val logger = LoggerFactory.getLogger(PriceCache::class.java)

    @Volatile
    var lowestBin: Snapshot? = null
        private set

    fun start(scope: CoroutineScope): Job = scope.launch {
        load()
        lowestBin?.let { stored -> delay((stored.fetchedAtMillis + refreshMillis - clockMillis()).coerceIn(0, refreshMillis)) }
        while (isActive) {
            val refreshed = refresh()
            delay(if (refreshed) refreshMillis else minOf(RETRY_MILLIS, refreshMillis))
        }
    }

    fun load() {
        if (!Files.isRegularFile(file)) return
        try {
            val stored = json.decodeFromString<StoredLowestBin>(Files.readString(file))
            check(stored.prices.size >= MIN_ITEMS) { "only ${stored.prices.size} prices" }
            lowestBin = snapshot(stored)
            logger.info("Loaded {} stored lowest BIN prices from {}", stored.prices.size, file)
        } catch (failure: Exception) {
            logger.warn("Ignoring stored lowest BIN prices in {}: {}", file, failure.message)
        }
    }

    suspend fun refresh(): Boolean {
        val failures = mutableListOf<String>()
        for (source in sources) {
            try {
                val stored = StoredLowestBin(source.url, clockMillis(), fetch(source))
                lowestBin = snapshot(stored)
                store(stored)
                return true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                failures += "${source.url}: ${failure.message}"
            }
        }
        logger.warn("Could not refresh lowest BIN prices: {}", failures.joinToString("; "))
        return false
    }

    private fun snapshot(stored: StoredLowestBin) =
        Snapshot(json.encodeToString(stored.prices), stored.source, stored.fetchedAtMillis, stored.prices.size)

    private fun store(stored: StoredLowestBin) {
        try {
            file.toAbsolutePath().parent?.let(Files::createDirectories)
            val temp = file.resolveSibling("${file.fileName}.tmp")
            Files.writeString(temp, json.encodeToString(stored))
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (failure: IOException) {
            logger.warn("Could not store lowest BIN prices in {}: {}", file, failure.message)
        }
    }

    private suspend fun fetch(source: LowestBinSource): Map<String, Double> {
        val response = http.get(source.url) { header(HttpHeaders.UserAgent, "gsm-backend/1.0") }
        check(response.status.isSuccess()) { "HTTP ${response.status.value}" }
        val root = json.parseToJsonElement(response.bodyAsText()) as? JsonObject ?: error("expected a JSON object")
        val prices = buildMap {
            for ((id, value) in root) {
                val price = (value as? JsonPrimitive)?.doubleOrNull ?: continue
                if (price > 0.0 && price.isFinite()) put(id, price)
            }
        }
        check(prices.size >= MIN_ITEMS) { "only ${prices.size} prices" }
        return when (source.keys) {
            LowestBinKeys.NEU -> prices
            LowestBinKeys.SKYBLOCKER -> skyblockerToNeu(prices)
        }
    }

    companion object {
        const val MAX_AGE_SECONDS = 60
        private const val RETRY_MILLIS = 60_000L
        private const val MIN_ITEMS = 1_000

        val DEFAULT_SOURCES = listOf(
            LowestBinSource("https://hysky.de/api/auctions/lowestbins", LowestBinKeys.SKYBLOCKER),
            LowestBinSource("https://api.eliteskyblock.com/resources/auctions/neu", LowestBinKeys.NEU),
            LowestBinSource("https://moulberry.codes/lowestbin.json", LowestBinKeys.NEU),
        )

        const val AVERAGE_REFRESH_MILLIS = 3_600_000L

        val AVERAGE_SOURCES = listOf(
            LowestBinSource("https://hysky.de/api/auctions/lowestbins/average/3day.json", LowestBinKeys.SKYBLOCKER),
        )

        private val PET_RARITIES = listOf("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC")
        private val PET = Regex("""^LVL_(\d+)_([A-Z]+)_(.+)$""")
        private val RUNE = Regex("""^(.+_RUNE)_(\d+)$""")
        private val CAKE = Regex("""^NEW_YEAR_CAKE_(\d+)$""")
        private val POTION = Regex("""^(?!GOD_POTION_)(.+)_POTION_(\d+)$""")

        fun skyblockerToNeu(prices: Map<String, Double>): Map<String, Double> = buildMap {
            for ((id, price) in prices) {
                val key = neuKey(id) ?: id
                val existing = get(key)
                if (existing == null || price < existing) put(key, price)
            }
        }

        private fun neuKey(id: String): String? {
            PET.matchEntire(id)?.let { pet ->
                val (level, rarity, type) = pet.destructured
                val tier = PET_RARITIES.indexOf(rarity).takeIf { it >= 0 } ?: return null
                return if (level == "1") "$type;$tier" else "$type;$tier+$level"
            }
            RUNE.matchEntire(id)?.let { return "${it.groupValues[1]};${it.groupValues[2]}" }
            CAKE.matchEntire(id)?.let { return "NEW_YEAR_CAKE+${it.groupValues[1]}" }
            POTION.matchEntire(id)?.let { return "POTION_${it.groupValues[1]};${it.groupValues[2]}" }
            return null
        }
    }
}
