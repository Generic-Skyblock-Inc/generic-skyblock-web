package dev.gsm.backend

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class PvServiceTest {
    private val uuid = "0123456789abcdef0123456789abcdef"
    private val profileId = "aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee"
    private val requested = ConcurrentHashMap.newKeySet<String>()

    private val profiles = """{"success":true,"profiles":[{"profile_id":"$profileId","selected":true,"members":{"$uuid":{"leveling":{"experience":5}}}}]}"""
    private val garden = """{"success":true,"garden":{"garden_experience":10}}"""
    private val museum = """{"success":true,"members":{"$uuid":{"items":{"HYPERION":{"items":{"data":"hype"}}}}}}"""

    private fun profile(responses: Map<String, String>, detailed: Boolean = true) = runBlocking {
        val engine = MockEngine { request ->
            requested += request.url.toString()
            val body = responses[request.url.encodedPath]
            val headers = headersOf("X-Player-Uuid" to listOf(uuid), "X-Player-Name" to listOf("Player"))
            if (body == null) respond("", HttpStatusCode.NotFound) else respond(body, HttpStatusCode.OK, headers)
        }
        val config = Config.fromEnv(mapOf("SKY_API_BASE" to "https://sky.test"))
        val result = PvService(HttpClient(engine), config, Json, this).getProfile("Player", "key", detailed = detailed)
        assertIs<PvResult.Success>(result).response.profiles[0].jsonObject
    }

    @Test
    fun `garden and museum come from the sky api with its key`() {
        val profile = profile(mapOf("/Player/skyblock" to profiles, "/garden/$profileId" to garden, "/museum/$profileId" to museum))
        assertEquals("""{"garden_experience":10}""", profile["garden"].toString())
        assertEquals("""{"items":{"HYPERION":{"items":{"data":"hype"}}}}""", profile["museum"].toString())
        assertEquals(
            setOf("Player/skyblock", "garden/$profileId", "museum/$profileId").map { "https://sky.test/$it?apiKey=key" }.toSet(),
            requested.toSet(),
        )
    }

    @Test
    fun `profile still loads when the sky api has no garden or museum`() {
        val profile = profile(mapOf("/Player/skyblock" to profiles))
        assertNull(profile["garden"])
        assertNull(profile["museum"])
        assertEquals(profileId, profile["profile_id"].toString().trim('"'))
    }

    @Test
    fun `basic lookups skip garden and museum`() {
        profile(mapOf("/Player/skyblock" to profiles), detailed = false)
        assertEquals(setOf("https://sky.test/Player/skyblock?apiKey=key"), requested.toSet())
    }
}
