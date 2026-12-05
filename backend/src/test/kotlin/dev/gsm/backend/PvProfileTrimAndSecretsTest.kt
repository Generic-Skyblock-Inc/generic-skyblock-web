package dev.gsm.backend

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

class PvProfileTrimAndSecretsTest {
    private val json = Json

    @Test
    fun `trim preserves farming weight fields and extracts secrets`() {
        val uuid = "0123456789abcdef0123456789abcdef"
        val raw = json.parseToJsonElement(
            """
            {
              "success": true,
              "profiles": [
                {
                  "profile_id": "p1",
                  "cute_name": "Apple",
                  "selected": true,
                  "members": {
                    "$uuid": {
                      "player_data": {
                        "experience": { "SKILL_FARMING": 60000000 },
                        "crafted_generators": ["WHEAT_12", "WHEAT_11", "COBBLESTONE_12", "CACTUS_12"]
                      },
                      "jacobs_contest": {
                        "perks": { "farming_level_cap": 10, "double_drops": 15, "personal_bests": true },
                        "contests": {
                          "100:1_1:WHEAT": { "claimed_medal": "diamond", "collected": 50000 },
                          "101:1_1:CARROT": { "claimed_medal": "bronze", "collected": 100 },
                          "102:1_1:POTATO": { "claimed_medal": "gold", "collected": 20000 }
                        }
                      },
                      "dungeons": { "secrets": 42123 }
                    }
                  }
                }
              ]
            }
            """.trimIndent(),
        ).jsonObject

        val trimmed = PvProfileTrim.trim(raw, uuid)
        val member = trimmed[0].jsonObject["members"]!!.jsonObject[uuid]!!.jsonObject
        val generators = member["player_data"]!!.jsonObject["crafted_generators"]!!.jsonArray.map { it.jsonPrimitive.content }
        assertEquals(listOf("WHEAT_12", "CACTUS_12"), generators)

        val jacob = member["jacobs_contest"]!!.jsonObject
        val perks = jacob["perks"]!!.jsonObject
        assertEquals("10", perks["farming_level_cap"]!!.jsonPrimitive.content)
        assertEquals("15", perks["double_drops"]!!.jsonPrimitive.content)
        assertEquals(null, perks["personal_bests"])

        val contests = jacob["contests"]!!.jsonObject
        assertEquals(setOf("100:1_1:WHEAT", "102:1_1:POTATO"), contests.keys)
        assertEquals("diamond", contests["100:1_1:WHEAT"]!!.jsonObject["claimed_medal"]!!.jsonPrimitive.content)
        assertEquals(42123L, PvProfileTrim.extractSecrets(trimmed, uuid))
    }
}
