package dev.gsm.backend

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

object PvProfileTrim {
    private val SLAYER_BOSSES = listOf("zombie", "spider", "wolf", "enderman", "blaze", "vampire")
    private val SLAYER_FIELDS = listOf(
        "xp",
        "boss_kills_tier_0",
        "boss_kills_tier_1",
        "boss_kills_tier_2",
        "boss_kills_tier_3",
        "boss_kills_tier_4",
    )
    private val DUNGEON_CLASSES = listOf("healer", "mage", "berserk", "archer", "tank")
    private val DUNGEON_TYPES = listOf("catacombs", "master_catacombs")
    private val DUNGEON_TYPE_MAP_FIELDS = listOf(
        "tier_completions",
        "fastest_time",
        "fastest_time_s",
        "fastest_time_s_plus",
    )
    private val PET_FIELDS = listOf("type", "tier", "exp", "active", "heldItem", "skin")
    private val FARMING_T12_MINIONS = setOf(
        "WHEAT_12",
        "CARROT_12",
        "POTATO_12",
        "PUMPKIN_12",
        "MELON_12",
        "MUSHROOM_12",
        "COCOA_12",
        "CACTUS_12",
        "SUGAR_CANE_12",
        "NETHER_WARTS_12",
    )
    private val MINING_POWDER_FIELDS = listOf("mithril", "gemstone", "glacite").flatMap { listOf("powder_$it", "powder_spent_$it") }
    private val ACCESSORY_BAG_FIELDS = listOf("highest_magical_power", "selected_power")
    private val CRIMSON_FIELDS = listOf("selected_faction", "mages_reputation", "barbarians_reputation")
    private val KUUDRA_TIERS = listOf("none", "hot", "burning", "fiery", "infernal")
    private val MEDAL_RANK = mapOf("diamond" to 3, "platinum" to 2, "gold" to 1)
    private const val MAX_MEDALS = 1_000
    private val SINGLE_DATA_INVENTORIES = listOf(
        "inv_contents",
        "inv_armor",
        "equipment_contents",
        "wardrobe_contents",
        "ender_chest_contents",
        "personal_vault_contents",
    )

    fun trim(root: JsonObject, targetUuid: String): JsonArray {
        val normalizedUuid = targetUuid.replace("-", "").lowercase()
        val profiles = root["profiles"] as? JsonArray ?: return JsonArray(emptyList())
        val result = mutableListOf<JsonElement>()

        for (element in profiles) {
            val profile = element as? JsonObject ?: continue
            val members = profile["members"] as? JsonObject ?: continue
            val member = findMember(members, normalizedUuid) ?: continue

            val trimmedProfile = linkedMapOf<String, JsonElement>()
            putNonNull(trimmedProfile, "profile_id", profile["profile_id"])
            putNonNull(trimmedProfile, "cute_name", profile["cute_name"])
            putNonNull(trimmedProfile, "game_mode", profile["game_mode"])
            putNonNull(trimmedProfile, "selected", profile["selected"])

            (profile["banking"] as? JsonObject)?.get("balance")?.takeIf { it !is JsonNull }?.let { balance ->
                trimmedProfile["banking"] = JsonObject(mapOf("balance" to balance))
            }

            val trimmedMember = trimMember(member, members)
            trimmedProfile["members"] = JsonObject(mapOf(normalizedUuid to trimmedMember))
            result.add(JsonObject(trimmedProfile))
        }

        return JsonArray(result)
    }

    private fun findMember(members: JsonObject, normalizedUuid: String): JsonObject? {
        (members[normalizedUuid] as? JsonObject)?.let { return it }
        return members.entries
            .firstOrNull { (k, _) -> k.replace("-", "").lowercase() == normalizedUuid }
            ?.value as? JsonObject
    }

    private fun trimMember(member: JsonObject, allMembers: JsonObject): JsonObject {
        val out = linkedMapOf<String, JsonElement>()

        singleFieldObject(member["leveling"], "experience")?.let { out["leveling"] = it }
        singleFieldObject(member["currencies"], "coin_purse")?.let { out["currencies"] = it }
        trimPlayerData(member["player_data"] as? JsonObject)?.let { out["player_data"] = it }
        trimJacobsContest(member["jacobs_contest"] as? JsonObject)?.let { out["jacobs_contest"] = it }
        trimPetsData(member["pets_data"] as? JsonObject)?.let { out["pets_data"] = it }
        trimSkillTree(member["skill_tree"] as? JsonObject)?.let { out["skill_tree"] = it }
        pickFields(member["mining_core"], MINING_POWDER_FIELDS)?.let { out["mining_core"] = it }
        pickFields(member["accessory_bag_storage"], ACCESSORY_BAG_FIELDS)?.let { out["accessory_bag_storage"] = it }
        singleFieldObject(member["fairy_soul"], "total_collected")?.let { out["fairy_soul"] = it }
        trimCrimson(member["nether_island_player_data"] as? JsonObject)?.let { out["nether_island_player_data"] = it }
        trimSlayer(member["slayer"] as? JsonObject)?.let { out["slayer"] = it }
        trimDungeons(member["dungeons"] as? JsonObject)?.let { out["dungeons"] = it }
        mergeCoopCollections(allMembers)?.let { out["collection"] = it }
        trimInventory(member["inventory"] as? JsonObject)?.let { out["inventory"] = it }

        return JsonObject(out)
    }

    private fun trimSkillTree(skillTree: JsonObject?): JsonObject? {
        val mining = singleFieldObject(skillTree?.get("experience"), "mining") ?: return null
        return JsonObject(mapOf("experience" to mining))
    }

    private fun trimCrimson(crimson: JsonObject?): JsonObject? {
        if (crimson == null) return null
        val out = linkedMapOf<String, JsonElement>()
        for (key in CRIMSON_FIELDS) {
            putNonNull(out, key, crimson[key])
        }
        pickFields(crimson["kuudra_completed_tiers"], KUUDRA_TIERS)?.let { out["kuudra_completed_tiers"] = it }
        return out.takeIf { it.isNotEmpty() }?.let(::JsonObject)
    }

    private fun trimPlayerData(playerData: JsonObject?): JsonObject? {
        if (playerData == null) return null
        val out = linkedMapOf<String, JsonElement>()
        val exp = playerData["experience"] as? JsonObject
        if (exp != null) {
            val skills = linkedMapOf<String, JsonElement>()
            for ((key, value) in exp) {
                if (key.startsWith("SKILL_") && value !is JsonNull) {
                    skills[key] = value
                }
            }
            if (skills.isNotEmpty()) {
                out["experience"] = JsonObject(skills)
            }
        }
        val generators = playerData["crafted_generators"] as? JsonArray
        if (generators != null) {
            val farmingT12 = generators.mapNotNull { el ->
                val name = (el as? JsonPrimitive)?.takeIf { it.isString }?.content
                name?.takeIf { it in FARMING_T12_MINIONS }?.let(::JsonPrimitive)
            }
            if (farmingT12.isNotEmpty()) {
                out["crafted_generators"] = JsonArray(farmingT12)
            }
        }
        return out.takeIf { it.isNotEmpty() }?.let(::JsonObject)
    }

    private fun trimJacobsContest(jacobs: JsonObject?): JsonObject? {
        if (jacobs == null) return null
        val out = linkedMapOf<String, JsonElement>()
        val perksObj = jacobs["perks"] as? JsonObject
        if (perksObj != null) {
            val perks = linkedMapOf<String, JsonElement>()
            putNonNull(perks, "farming_level_cap", perksObj["farming_level_cap"])
            putNonNull(perks, "double_drops", perksObj["double_drops"])
            if (perks.isNotEmpty()) {
                out["perks"] = JsonObject(perks)
            }
        }
        val contestsObj = jacobs["contests"] as? JsonObject
        if (contestsObj != null) {
            val ranked = contestsObj.entries.mapNotNull { (key, value) ->
                val medal = ((value as? JsonObject)?.get("claimed_medal") as? JsonPrimitive)
                    ?.takeIf { it.isString }?.content?.lowercase()
                val rank = medal?.let { MEDAL_RANK[it] } ?: return@mapNotNull null
                Triple(rank, key, medal)
            }.sortedByDescending { it.first }.take(MAX_MEDALS)
            if (ranked.isNotEmpty()) {
                val trimmedContests = linkedMapOf<String, JsonElement>()
                for ((_, key, medal) in ranked) {
                    trimmedContests[key] = JsonObject(mapOf("claimed_medal" to JsonPrimitive(medal)))
                }
                out["contests"] = JsonObject(trimmedContests)
            }
        }
        return out.takeIf { it.isNotEmpty() }?.let(::JsonObject)
    }

    fun extractSecrets(profiles: JsonArray, targetUuid: String): Long? {
        val normalizedUuid = targetUuid.replace("-", "").lowercase()
        var best: Long? = null
        var selectedSecrets: Long? = null
        for (element in profiles) {
            val profile = element as? JsonObject ?: continue
            val members = profile["members"] as? JsonObject ?: continue
            val member = findMember(members, normalizedUuid) ?: continue
            val dungeons = member["dungeons"] as? JsonObject ?: continue
            val secrets = (dungeons["secrets"] as? JsonPrimitive)
                ?.let { it.longOrNull ?: it.doubleOrNull?.toLong() }
                ?.coerceAtLeast(0L)
                ?: continue
            if ((profile["selected"] as? JsonPrimitive)?.content == "true") {
                selectedSecrets = secrets
            }
            if (best == null || secrets > best) best = secrets
        }
        return selectedSecrets ?: best
    }

    private fun trimPetsData(petsData: JsonObject?): JsonObject? {
        if (petsData == null) return null
        val out = linkedMapOf<String, JsonElement>()

        val sacrificed = (petsData["pet_care"] as? JsonObject)?.get("pet_types_sacrificed") as? JsonArray
        if (sacrificed != null && sacrificed.isNotEmpty()) {
            out["pet_care"] = JsonObject(mapOf("pet_types_sacrificed" to sacrificed))
        }

        val pets = petsData["pets"] as? JsonArray
        if (pets != null) {
            val trimmedPets = mutableListOf<JsonElement>()
            for (petEl in pets) {
                val pet = petEl as? JsonObject ?: continue
                val fields = linkedMapOf<String, JsonElement>()
                for (key in PET_FIELDS) {
                    putNonNull(fields, key, pet[key])
                }
                if (fields.isNotEmpty()) {
                    trimmedPets.add(JsonObject(fields))
                }
            }
            if (trimmedPets.isNotEmpty()) {
                out["pets"] = JsonArray(trimmedPets)
            }
        }

        return out.takeIf { it.isNotEmpty() }?.let(::JsonObject)
    }

    private fun trimSlayer(slayer: JsonObject?): JsonObject? {
        val bosses = slayer?.get("slayer_bosses") as? JsonObject ?: return null
        val trimmedBosses = linkedMapOf<String, JsonElement>()

        for (bossName in SLAYER_BOSSES) {
            val boss = bosses[bossName] as? JsonObject ?: continue
            val fields = linkedMapOf<String, JsonElement>()
            for (key in SLAYER_FIELDS) {
                putNonNull(fields, key, boss[key])
            }
            if (fields.isNotEmpty()) {
                trimmedBosses[bossName] = JsonObject(fields)
            }
        }

        if (trimmedBosses.isEmpty()) return null
        return JsonObject(mapOf("slayer_bosses" to JsonObject(trimmedBosses)))
    }

    private fun trimDungeons(dungeons: JsonObject?): JsonObject? {
        if (dungeons == null) return null
        val out = linkedMapOf<String, JsonElement>()

        putNonNull(out, "selected_dungeon_class", dungeons["selected_dungeon_class"])
        putNonNull(out, "secrets", dungeons["secrets"])

        val playerClasses = dungeons["player_classes"] as? JsonObject
        if (playerClasses != null) {
            val trimmedClasses = linkedMapOf<String, JsonElement>()
            for (cls in DUNGEON_CLASSES) {
                singleFieldObject(playerClasses[cls], "experience")?.let { trimmedClasses[cls] = it }
            }
            if (trimmedClasses.isNotEmpty()) {
                out["player_classes"] = JsonObject(trimmedClasses)
            }
        }

        val dungeonTypes = dungeons["dungeon_types"] as? JsonObject
        if (dungeonTypes != null) {
            val trimmedTypes = linkedMapOf<String, JsonElement>()
            for (typeName in DUNGEON_TYPES) {
                val typeObj = dungeonTypes[typeName] as? JsonObject ?: continue
                val fields = linkedMapOf<String, JsonElement>()
                putNonNull(fields, "experience", typeObj["experience"])
                for (mapKey in DUNGEON_TYPE_MAP_FIELDS) {
                    val mapObj = typeObj[mapKey] as? JsonObject
                    if (mapObj != null && mapObj.isNotEmpty()) {
                        fields[mapKey] = mapObj
                    }
                }
                if (fields.isNotEmpty()) {
                    trimmedTypes[typeName] = JsonObject(fields)
                }
            }
            if (trimmedTypes.isNotEmpty()) {
                out["dungeon_types"] = JsonObject(trimmedTypes)
            }
        }

        return out.takeIf { it.isNotEmpty() }?.let(::JsonObject)
    }

    private fun mergeCoopCollections(allMembers: JsonObject): JsonObject? {
        val totals = linkedMapOf<String, Long>()
        for ((_, memberEl) in allMembers) {
            val memberObj = memberEl as? JsonObject ?: continue
            val col = memberObj["collection"] as? JsonObject ?: continue
            for ((itemKey, valEl) in col) {
                val primitive = valEl as? JsonPrimitive ?: continue
                val amount = primitive.longOrNull ?: primitive.doubleOrNull?.toLong() ?: continue
                totals[itemKey] = (totals[itemKey] ?: 0L) + amount
            }
        }
        if (totals.isEmpty()) return null
        return JsonObject(totals.mapValues { JsonPrimitive(it.value) })
    }

    private fun trimInventory(inventory: JsonObject?): JsonObject? {
        if (inventory == null) return null
        val out = linkedMapOf<String, JsonElement>()

        for (key in SINGLE_DATA_INVENTORIES) {
            singleFieldObject(inventory[key], "data")?.let { out[key] = it }
        }

        val backpacks = inventory["backpack_contents"] as? JsonObject
        if (backpacks != null) {
            val trimmedBackpacks = linkedMapOf<String, JsonElement>()
            for ((slot, slotEl) in backpacks) {
                singleFieldObject(slotEl, "data")?.let { trimmedBackpacks[slot] = it }
            }
            if (trimmedBackpacks.isNotEmpty()) {
                out["backpack_contents"] = JsonObject(trimmedBackpacks)
            }
        }

        val talismanBag = singleFieldObject(
            (inventory["bag_contents"] as? JsonObject)?.get("talisman_bag"),
            "data",
        )
        if (talismanBag != null) {
            out["bag_contents"] = JsonObject(mapOf("talisman_bag" to talismanBag))
        }

        putNonNull(out, "wardrobe_equipped_slot", inventory["wardrobe_equipped_slot"])

        val sacks = inventory["sacks_counts"] as? JsonObject
        if (sacks != null && sacks.isNotEmpty()) {
            out["sacks_counts"] = sacks
        }

        return out.takeIf { it.isNotEmpty() }?.let(::JsonObject)
    }

    private fun pickFields(element: JsonElement?, fields: List<String>): JsonObject? {
        val obj = element as? JsonObject ?: return null
        val out = linkedMapOf<String, JsonElement>()
        for (key in fields) {
            putNonNull(out, key, obj[key])
        }
        return out.takeIf { it.isNotEmpty() }?.let(::JsonObject)
    }

    private fun singleFieldObject(element: JsonElement?, fieldName: String): JsonObject? {
        val obj = element as? JsonObject ?: return null
        val value = obj[fieldName]?.takeIf { it !is JsonNull } ?: return null
        return JsonObject(mapOf(fieldName to value))
    }

    private fun putNonNull(target: MutableMap<String, JsonElement>, key: String, value: JsonElement?) {
        if (value != null && value !is JsonNull) {
            target[key] = value
        }
    }
}
