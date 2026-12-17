package dev.gsm.backend

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MojangAuthServiceTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val nonce = "00112233445566778899aabbccddeeff00112233"
    private val hasJoinedServerIds = mutableListOf<String>()

    private fun service(): MojangAuthService {
        val engine = MockEngine { request ->
            hasJoinedServerIds += request.url.parameters["serverId"].orEmpty()
            respond(
                """{"id":"0123456789abcdef0123456789abcdef","name":"PlayerOne"}""",
                HttpStatusCode.OK,
                headersOf("Content-Type", "application/json"),
            )
        }
        return MojangAuthService(HttpClient(engine), JwtService("test-secret"), json, mojangBaseUrl = "https://mojang.test")
    }

    @Test
    fun `join server id matches the shared test vector`() {
        assertEquals(
            "8563c9510150628318f97e9ed1df5f20c55d336b",
            MojangAuthService.joinServerId(nonce, "0123456789abcdef0123456789abcdef01234567"),
        )
    }

    @Test
    fun `verify with a nonce asks mojang for the derived server id`() = runBlocking {
        val auth = service()
        val challenge = auth.issueChallenge().serverId

        val result = auth.verify("PlayerOne", challenge, nonce)

        assertIs<AuthVerifyResult.Success>(result)
        assertEquals("PlayerOne", result.response.name)
        val asked = hasJoinedServerIds.single()
        assertEquals(MojangAuthService.joinServerId(nonce, challenge), asked)
        assertNotEquals(challenge, asked)
    }

    @Test
    fun `verify without a nonce keeps the old flow for released clients`() = runBlocking {
        val auth = service()
        val challenge = auth.issueChallenge().serverId

        assertIs<AuthVerifyResult.Success>(auth.verify("PlayerOne", challenge))
        assertEquals(challenge, hasJoinedServerIds.single())
    }

    @Test
    fun `malformed nonces are rejected without spending the challenge`() = runBlocking<Unit> {
        val auth = service()
        val challenge = auth.issueChallenge().serverId
        val bad = listOf("", nonce.uppercase(), nonce.dropLast(1), nonce + "0", " $nonce", "g" + nonce.drop(1), "-" + nonce.drop(1))

        for (value in bad) {
            assertEquals(AuthVerifyResult.InvalidRequest, auth.verify("PlayerOne", challenge, value), value)
        }

        assertTrue(hasJoinedServerIds.isEmpty())
        assertEquals(1, auth.pendingChallengeCount())
        assertIs<AuthVerifyResult.Success>(auth.verify("PlayerOne", challenge, nonce))
    }

    @Test
    fun `a challenge works once with or without a nonce`() = runBlocking {
        val auth = service()
        val challenge = auth.issueChallenge().serverId

        assertIs<AuthVerifyResult.Success>(auth.verify("PlayerOne", challenge, nonce))
        assertEquals(AuthVerifyResult.InvalidChallenge, auth.verify("PlayerOne", challenge, nonce))
        assertEquals(AuthVerifyResult.InvalidChallenge, auth.verify("PlayerOne", challenge))
        assertEquals(1, hasJoinedServerIds.size)
    }

    @Test
    fun `verify request decodes with and without a nonce`() {
        val challenge = "0123456789abcdef0123456789abcdef01234567"
        val legacy = json.decodeFromString<AuthVerifyRequest>("""{"username":"PlayerOne","serverId":"$challenge"}""")
        val current = json.decodeFromString<AuthVerifyRequest>(
            """{"username":"PlayerOne","serverId":"$challenge","nonce":"$nonce"}""",
        )

        assertNull(legacy.nonce)
        assertEquals(nonce, current.nonce)
        assertEquals(challenge, current.serverId)
    }
}
