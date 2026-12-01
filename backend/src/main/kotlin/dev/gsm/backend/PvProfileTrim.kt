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
        singleFieldObject(member["mining_core"], "experience")?.let { out["mining_core"] = it }
        singleFieldObject(member["accessory_bag_storage"], "highest_magical_power")?.let {
            out["accessory_bag_storage"] = it
        }
        trimSlayer(member["slayer"] as? JsonObject)?.let { out["slayer"] = it }
        trimDungeons(member["dungeons"] as? JsonObject)?.let { out["dungeons"] = it }
        mergeCoopCollections(allMembers)?.let { out["collection"] = it }
        trimInventory(member["inventory"] as? JsonObject)?.let { out["inventory"] = it }

        return JsonObject(out)
    }

    private fun trimPlayerData(playerData: JsonObject?): JsonObject? {
        val exp = playerData?.get("experience") as? JsonObject ?: return null
        val skills = linkedMapOf<String, JsonElement>()
        for ((key, value) in exp) {
            if (key.startsWith("SKILL_") && value !is JsonNull) {
                skills[key] = value
            }
        }
        if (skills.isEmpty()) return null
        return JsonObject(mapOf("experience" to JsonObject(skills)))
    }

    private fun trimJacobsContest(jacobs: JsonObject?): JsonObject? {
        val perks = singleFieldObject(jacobs?.get("perks"), "farming_level_cap") ?: return null
        return JsonObject(mapOf("perks" to perks))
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
