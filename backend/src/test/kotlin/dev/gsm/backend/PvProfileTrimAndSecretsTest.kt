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

    @Test
    fun `trim keeps the overview fields and drops the rest`() {
        val uuid = "0123456789abcdef0123456789abcdef"
        val raw = json.parseToJsonElement(
            """
            {
              "profiles": [
                {
                  "profile_id": "p1",
                  "members": {
                    "$uuid": {
                      "skill_tree": {
                        "experience": { "mining": 400000, "foraging": 1200 },
                        "nodes": { "mining": { "mining_speed": 50 }, "foraging": { "sweep": 3 } },
                        "refund_ability_free": true
                      },
                      "mining_core": {
                        "powder_mithril": 500000,
                        "powder_spent_mithril": 4000000,
                        "powder_gemstone": 2000000,
                        "powder_spent_glacite": 3000,
                        "powder_mithril_total": 9,
                        "crystals": { "jade_crystal": { "state": "FOUND" } }
                      },
                      "accessory_bag_storage": { "highest_magical_power": 1731, "selected_power": "sighted", "sort": "tier" },
                      "fairy_soul": { "total_collected": 242, "unspent_souls": 2 },
                      "nether_island_player_data": {
                        "selected_faction": "mages",
                        "mages_reputation": 12000,
                        "kuudra_completed_tiers": { "none": 50, "infernal": 45, "highest_wave_infernal": 30 },
                        "dojo": { "dojo_points_snake": 1000 }
                      }
                    }
                  }
                }
              ]
            }
            """.trimIndent(),
        ).jsonObject

        val member = PvProfileTrim.trim(raw, uuid)[0].jsonObject["members"]!!.jsonObject[uuid]!!.jsonObject

        assertEquals(
            """{"experience":{"mining":400000},"nodes":{"mining":{"mining_speed":50}}}""",
            member["skill_tree"].toString(),
        )
        assertEquals(
            setOf("powder_mithril", "powder_spent_mithril", "powder_gemstone", "powder_spent_glacite", "crystals"),
            member["mining_core"]!!.jsonObject.keys,
        )
        assertEquals("""{"highest_magical_power":1731,"selected_power":"sighted"}""", member["accessory_bag_storage"].toString())
        assertEquals("""{"total_collected":242}""", member["fairy_soul"].toString())
        assertEquals(
            """{"selected_faction":"mages","mages_reputation":12000,"kuudra_completed_tiers":{"none":50,"infernal":45}}""",
            member["nether_island_player_data"].toString(),
        )
    }

    @Test
    fun `trim keeps loadouts, bags, rift, garden and museum`() {
        val uuid = "0123456789abcdef0123456789abcdef"
        val raw = json.parseToJsonElement(
            """
            {
              "profiles": [
                {
                  "profile_id": "p1",
                  "members": {
                    "$uuid": {
                      "currencies": { "coin_purse": 5, "motes_purse": 7, "essence": { "WITHER": { "current": 3 } }, "other": 1 },
                      "profile": { "bank_account": 12, "first_join": 1 },
                      "loadout": { "armor": { "1": { "id": 1, "HELMET": { "type": 0, "data": "helm" } } } },
                      "objectives": { "tutorial": ["commission_milestone_reward_mining_xp_tier_2", "talk_to_jerry"] },
                      "rift": {
                        "enigma": { "found_souls": ["RIFT_1"], "bought_cloak": true },
                        "inventory": { "inv_armor": { "type": 0, "data": "rift" }, "ender_chest_page_icons": [] }
                      },
                      "inventory": {
                        "bag_contents": { "sacks_bag": { "type": 0, "data": "sacks" }, "unknown": { "data": "x" } },
                        "backpack_icons": { "0": { "type": 0, "data": "icon" } }
                      }
                    }
                  }
                }
              ]
            }
            """.trimIndent(),
        ).jsonObject
        val garden = json.parseToJsonElement(
            """{"garden_experience":10,"resources_collected":{"WHEAT":4},"greenhouse_slots":[],"commission_data":{"total_completed":3}}""",
        ).jsonObject
        val museum = json.parseToJsonElement(
            """
            {
              "$uuid": { "value": 1, "items": { "HYPERION": { "donated_time": 1, "borrowing": true, "items": { "data": "hype" } } } },
              "ffffffffffffffffffffffffffffffff": { "items": {} }
            }
            """.trimIndent(),
        ).jsonObject

        val profile = PvProfileTrim.trim(raw, uuid, mapOf("p1" to garden), mapOf("p1" to museum))[0].jsonObject
        val member = profile["members"]!!.jsonObject[uuid]!!.jsonObject

        assertEquals("""{"coin_purse":5,"motes_purse":7,"essence":{"WITHER":{"current":3}}}""", member["currencies"].toString())
        assertEquals("""{"bank_account":12}""", member["profile"].toString())
        assertEquals("helm", member["loadout"]!!.jsonObject["armor"]!!.jsonObject["1"]!!.jsonObject["HELMET"]!!.jsonObject["data"]!!.jsonPrimitive.content)
        assertEquals("""{"tutorial":["commission_milestone_reward_mining_xp_tier_2"]}""", member["objectives"].toString())
        assertEquals("""{"enigma":{"found_souls":["RIFT_1"]},"inventory":{"inv_armor":{"data":"rift"}}}""", member["rift"].toString())
        assertEquals(
            """{"backpack_icons":{"0":{"data":"icon"}},"bag_contents":{"sacks_bag":{"data":"sacks"}}}""",
            member["inventory"].toString(),
        )
        assertEquals(
            """{"garden_experience":10,"resources_collected":{"WHEAT":4},"commission_data":{"total_completed":3}}""",
            profile["garden"].toString(),
        )
        assertEquals("""{"items":{"HYPERION":{"items":{"data":"hype"},"borrowing":true}}}""", profile["museum"].toString())
    }

    @Test
    fun `trim keeps small totals the mod cannot work out from one member`() {
        val uuid = "0123456789abcdef0123456789abcdef"
        val raw = json.parseToJsonElement(
            """
            {"profiles":[{"profile_id":"p1","members":{
              "$uuid":{
                "player_data":{"experience":{"SKILL_FARMING":10,"SKILL_SOCIAL":100}},
                "jacobs_contest":{"contests":{
                  "1:1_1:WHEAT":{"collected":99},
                  "2:1_1:WHEAT":{"collected":100},
                  "3:1_1:INK_SACK:3":{"collected":700},
                  "4:1_1:INK_SACK:3":{"collected":500}
                }},
                "pets_data":{"pets":[{"type":"PRECURSOR_DRONE","tier":"EPIC","exp":1,"extra":{"mining_off_camera_mod":true,"other":1}}]},
                "nether_island_player_data":{"abiphone":{"active_contacts":["dean","elle"],"games":{}}},
                "shards":{"owned":[{"type":"CHAMELEON","amount_owned":3,"captured":1}],"traps":{}}
              },
              "b":{"player_data":{"experience":{"SKILL_SOCIAL":50}},"profile":{"coop_invitation":{"confirmed":true}}},
              "c":{"profile":{"deletion_notice":{"timestamp":1}}},
              "d":{"profile":{"coop_invitation":{"confirmed":false}}}
            }}]}
            """.trimIndent(),
        ).jsonObject
        val profile = PvProfileTrim.trim(raw, uuid).single().jsonObject
        assertEquals("2", profile["coop_size"]!!.jsonPrimitive.content)
        val member = profile["members"]!!.jsonObject[uuid]!!.jsonObject
        assertEquals(150.0, member["player_data"]!!.jsonObject["experience"]!!.jsonObject["SKILL_SOCIAL"]!!.jsonPrimitive.content.toDouble())
        val stats = member["jacobs_contest"]!!.jsonObject["contest_stats"]!!.jsonObject
        assertEquals("3", stats["joined"]!!.jsonPrimitive.content)
        assertEquals(mapOf("WHEAT" to "100", "INK_SACK:3" to "700"), stats["best"]!!.jsonObject.mapValues { it.value.jsonPrimitive.content })
        val pet = member["pets_data"]!!.jsonObject["pets"]!!.jsonArray.single().jsonObject
        assertEquals(setOf("mining_off_camera_mod"), pet["extra"]!!.jsonObject.keys)
        assertEquals(json.parseToJsonElement("""{"owned":[{"type":"CHAMELEON","amount_owned":3}]}"""), member["shards"])
        assertEquals(json.parseToJsonElement("""{"active_contacts":["dean","elle"]}"""), member["nether_island_player_data"]!!.jsonObject["abiphone"])
    }

    @Test
    fun `trim sends unlocked collection tiers only when a coop member hides collections`() {
        val uuid = "0123456789abcdef0123456789abcdef"
        fun tiers(coop: String) = PvProfileTrim.trim(
            json.parseToJsonElement(
                """
                {"profiles":[{"profile_id":"p1","members":{
                  "$uuid":{"collection":{"WHEAT":10},"player_data":{"unlocked_coll_tiers":["WHEAT_1","INK_SACK:3_2","INK_SACK:3_1","LOG_-1"]}},
                  "removed":{"profile":{"deletion_notice":{"timestamp":1}},"player_data":{"unlocked_coll_tiers":["CARROT_ITEM_9"]}},
                  "b":{$coop}
                }}]}
                """.trimIndent(),
            ).jsonObject,
            uuid,
        ).single().jsonObject["collection_tiers"]
        assertEquals(null, tiers(""""collection":{"WHEAT":5},"player_data":{"unlocked_coll_tiers":["WHEAT_4"]}"""))
        assertEquals(null, tiers(""))
        assertEquals(
            json.parseToJsonElement("""{"WHEAT":4,"INK_SACK:3":2}"""),
            tiers(""""player_data":{"unlocked_coll_tiers":["WHEAT_4"]}"""),
        )
    }
}
