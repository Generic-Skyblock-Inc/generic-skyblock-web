package dev.gsm.backend

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PriceCacheTest {
    private val json = Json

    private fun filler(prefix: String) = (1..1_000).joinToString(",") { "\"${prefix}_$it\": $it" }

    private val dir: Path = Files.createTempDirectory("gsm-prices")
    private val file: Path = dir.resolve("nested/lowestbin.json")

    @AfterTest
    fun cleanup() {
        dir.toFile().deleteRecursively()
    }

    private fun cache(responses: Map<String, Pair<HttpStatusCode, String>>, clock: Long = 42L): PriceCache {
        val engine = MockEngine { request ->
            val (status, body) = responses[request.url.toString()] ?: (HttpStatusCode.NotFound to "")
            respond(body, status, headersOf("Content-Type", "application/json"))
        }
        val sources = listOf(
            LowestBinSource("https://neu.test/a", LowestBinKeys.NEU),
            LowestBinSource("https://neu.test/b", LowestBinKeys.NEU),
            LowestBinSource("https://skyblocker.test/c", LowestBinKeys.SKYBLOCKER),
        )
        return PriceCache(HttpClient(engine), json, file, 300_000L, sources) { clock }
    }

    private fun PriceCache.prices(): JsonObject = json.parseToJsonElement(lowestBin!!.body).jsonObject

    @Test
    fun `serves the first source that answers with neu keys untouched`() = runBlocking {
        val cache = cache(mapOf(
            "https://neu.test/a" to (HttpStatusCode.BadGateway to ""),
            "https://neu.test/b" to (HttpStatusCode.OK to "{\"ENDER_DRAGON;4\": 400000000, \"BAD\": -1, ${filler("ITEM")}}"),
        ))
        assertTrue(cache.refresh())
        val snapshot = cache.lowestBin!!
        assertEquals("https://neu.test/b", snapshot.source)
        assertEquals(1_001, snapshot.items)
        assertEquals(400_000_000.0, cache.prices()["ENDER_DRAGON;4"]!!.jsonPrimitive.double)
        assertNull(cache.prices()["BAD"])
    }

    @Test
    fun `falls back to skyblocker keys converted to neu keys`() = runBlocking {
        val body = """
            {"LVL_1_LEGENDARY_ENDER_DRAGON": 390000000, "LVL_100_LEGENDARY_ENDER_DRAGON": 400000000,
             "LVL_200_LEGENDARY_GOLDEN_DRAGON": 759000000, "LVL_1_SPECIAL_HOUND": 5,
             "AXE_FADING_BLUE_RUNE_2": 12000, "SPEED_POTION_3": 900, "GOD_POTION_2": 1950000, "NEW_YEAR_CAKE_532": 4000000, "HYPERION": 1000000000, ${filler("ITEM")}}
        """.trimIndent()
        val cache = cache(mapOf("https://skyblocker.test/c" to (HttpStatusCode.OK to body)))
        assertTrue(cache.refresh())
        val prices = cache.prices()
        assertEquals("https://skyblocker.test/c", cache.lowestBin!!.source)
        assertEquals(390_000_000.0, prices["ENDER_DRAGON;4"]!!.jsonPrimitive.double)
        assertEquals(400_000_000.0, prices["ENDER_DRAGON;4+100"]!!.jsonPrimitive.double)
        assertEquals(759_000_000.0, prices["GOLDEN_DRAGON;4+200"]!!.jsonPrimitive.double)
        assertEquals(12_000.0, prices["AXE_FADING_BLUE_RUNE;2"]!!.jsonPrimitive.double)
        assertEquals(900.0, prices["POTION_SPEED;3"]!!.jsonPrimitive.double)
        assertEquals(1_950_000.0, prices["GOD_POTION_2"]!!.jsonPrimitive.double)
        assertEquals(4_000_000.0, prices["NEW_YEAR_CAKE+532"]!!.jsonPrimitive.double)
        assertEquals(1_000_000_000.0, prices["HYPERION"]!!.jsonPrimitive.double)
        assertEquals(5.0, prices["LVL_1_SPECIAL_HOUND"]!!.jsonPrimitive.double)
    }

    @Test
    fun `keeps the last good prices when every source fails or looks truncated`() = runBlocking {
        val responses = mutableMapOf("https://neu.test/a" to (HttpStatusCode.OK to "{${filler("ITEM")}}"))
        val cache = cache(responses)
        assertTrue(cache.refresh())
        val good = cache.lowestBin
        responses["https://neu.test/a"] = HttpStatusCode.OK to "{\"ONLY\": 1}"
        assertFalse(cache.refresh())
        assertEquals(good, cache.lowestBin)
    }

    @Test
    fun `stores fetched prices and serves them again after a restart`() = runBlocking {
        val cache = cache(mapOf("https://neu.test/a" to (HttpStatusCode.OK to "{\"HYPERION\": 1000000000, ${filler("ITEM")}}")), clock = 1_700L)
        assertTrue(cache.refresh())
        assertTrue(Files.isRegularFile(file))
        assertFalse(Files.exists(file.resolveSibling("lowestbin.json.tmp")))

        val restarted = cache(emptyMap())
        assertNull(restarted.lowestBin)
        restarted.load()
        val loaded = restarted.lowestBin!!
        assertEquals("https://neu.test/a", loaded.source)
        assertEquals(1_700L, loaded.fetchedAtMillis)
        assertEquals(1_001, loaded.items)
        assertEquals(1_000_000_000.0, restarted.prices()["HYPERION"]!!.jsonPrimitive.double)
    }

    @Test
    fun `ignores a corrupt or truncated stored file`() {
        Files.createDirectories(file.parent)
        Files.writeString(file, "{not json")
        val corrupt = cache(emptyMap())
        corrupt.load()
        assertNull(corrupt.lowestBin)

        Files.writeString(file, "{\"source\": \"x\", \"fetchedAtMillis\": 1, \"prices\": {\"ONLY\": 1}}")
        val truncated = cache(emptyMap())
        truncated.load()
        assertNull(truncated.lowestBin)
    }
}
