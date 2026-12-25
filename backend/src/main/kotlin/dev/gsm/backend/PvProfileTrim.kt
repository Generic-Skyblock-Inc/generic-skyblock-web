package dev.gsm.backend

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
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
    private val PET_FIELDS = listOf("uniqueId", "type", "tier", "exp", "active", "heldItem", "skin", "candyUsed")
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
    private val MINING_CORE_FIELD = Regex("powder_(spent_)?(mithril|gemstone|glacite)(_\\d+)?")
    private val MINING_TREE_KEY = Regex("(mining|mountain)(_\\d+)?")
    private const val COMMISSION_MILESTONE = "commission_milestone_reward_mining_xp_tier_"
    private val GLACITE_FIELDS = listOf("fossils_donated", "fossil_dust", "corpses_looted", "mineshafts_entered")
    private val ACCESSORY_BAG_FIELDS = listOf("highest_magical_power", "selected_power", "tuning")
    private val JACOB_FIELDS = listOf("medals_inv", "unique_brackets", "personal_bests")
    private val GARDEN_PLAYER_FIELDS = listOf(
        "copper",
        "larva_consumed",
        "analyzed_greenhouse_crops",
        "discovered_greenhouse_crops",
        "farming_toolkit",
    )
    private val GARDEN_FIELDS = listOf(
        "garden_experience",
        "resources_collected",
        "crop_upgrade_levels",
        "unlocked_plots_ids",
        "garden_upgrades",
        "unlocked_barn_skins",
        "selected_barn_skin",
    )
    private val COMPOSTER_FIELDS = listOf("organic_matter", "fuel_units", "compost_items", "upgrades")
    private val VISITOR_FIELDS = listOf("visits", "completed", "total_completed", "unique_npcs_served")
    private val RIFT_STAT_FIELDS = listOf("visits", "lifetime_motes_earned", "motes_orb_pickup")
    private val RIFT_INVENTORIES = listOf("inv_contents", "inv_armor", "equipment_contents", "ender_chest_contents")
    private val BAGS = listOf("talisman_bag", "sacks_bag", "potion_bag", "fishing_bag", "quiver")
    private val SHARED_INVENTORIES = listOf("candy_inventory_contents", "carnival_mask_inventory_contents")
    private val CURRENCY_FIELDS = listOf("coin_purse", "motes_purse", "essence")
    private val CRIMSON_FIELDS = listOf("selected_faction", "mages_reputation", "barbarians_reputation")
    private val KUUDRA_TIERS = listOf("none", "hot", "burning", "fiery", "infernal")
    private val MEDAL_RANK = mapOf("diamond" to 3, "platinum" to 2, "gold" to 1)
    private const val MAX_MEDALS = 1_000
    private const val MIN_CONTEST_CROPS = 100L
    private const val SOCIAL_SKILL = "SKILL_SOCIAL"
    private val SINGLE_DATA_INVENTORIES = listOf(
        "inv_contents",
        "inv_armor",
        "equipment_contents",
        "wardrobe_contents",
        "ender_chest_contents",
        "personal_vault_contents",
    )

    fun trim(
        root: JsonObject,
        targetUuid: String,
        gardens: Map<String, JsonObject> = emptyMap(),
        museums: Map<String, JsonObject> = emptyMap(),
    ): JsonArray {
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

            val profileId = (profile["profile_id"] as? JsonPrimitive)?.content
            gardens[profileId]?.let(::trimGarden)?.let { trimmedProfile["garden"] = it }
            museums[profileId]?.let { trimMuseum(it, normalizedUuid) }?.let { trimmedProfile["museum"] = it }

            trimmedProfile["coop_size"] = JsonPrimitive(members.values.count(::isActiveMember).coerceAtLeast(1))
            hiddenCollectionTiers(members)?.let { trimmedProfile["collection_tiers"] = it }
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
        pickFields(member["currencies"], CURRENCY_FIELDS)?.let { out["currencies"] = it }
        singleFieldObject(member["profile"], "bank_account")?.let { out["profile"] = it }
        trimPlayerData(member["player_data"] as? JsonObject, coopSocialXp(allMembers))?.let { out["player_data"] = it }
        trimJacobsContest(member["jacobs_contest"] as? JsonObject)?.let { out["jacobs_contest"] = it }
        trimPetsData(member["pets_data"] as? JsonObject)?.let { out["pets_data"] = it }
        trimSkillTree(member["skill_tree"] as? JsonObject)?.let { out["skill_tree"] = it }
        trimMiningCore(member["mining_core"] as? JsonObject)?.let { out["mining_core"] = it }
        singleFieldObject(member["forge"], "forge_processes")?.let { out["forge"] = it }
        trimShards(member["shards"] as? JsonObject)?.let { out["shards"] = it }
        pickFields(member["glacite_player_data"], GLACITE_FIELDS)?.let { out["glacite_player_data"] = it }
        trimObjectives(member["objectives"] as? JsonObject)?.let { out["objectives"] = it }
        pickFields(member["garden_player_data"], GARDEN_PLAYER_FIELDS)?.let { out["garden_player_data"] = it }
        singleFieldObject(member["foraging"], "hunting_toolkit")?.let { out["foraging"] = it }
        trimRift(member["rift"] as? JsonObject)?.let { out["rift"] = it }
        pickFields((member["player_stats"] as? JsonObject)?.get("rift"), RIFT_STAT_FIELDS)?.let {
            out["player_stats"] = JsonObject(mapOf("rift" to it))
        }
        (member["loadout"] as? JsonObject)?.takeIf { it.isNotEmpty() }?.let { out["loadout"] = it }
        trimDataFields(member["shared_inventory"], SHARED_INVENTORIES)?.let { out["shared_inventory"] = it }
        pickFields(member["accessory_bag_storage"], ACCESSORY_BAG_FIELDS)?.let { out["accessory_bag_storage"] = it }
        singleFieldObject(member["fairy_soul"], "total_collected")?.let { out["fairy_soul"] = it }
        trimCrimson(member["nether_island_player_data"] as? JsonObject)?.let { out["nether_island_player_data"] = it }
        trimSlayer(member["slayer"] as? JsonObject)?.let { out["slayer"] = it }
        trimDungeons(member["dungeons"] as? JsonObject)?.let { out["dungeons"] = it }
        mergeCoopCollections(allMembers)?.let { out["collection"] = it }
        trimInventory(member["inventory"] as? JsonObject)?.let { out["inventory"] = it }

        return JsonObject(out)
    }

    private fun trimShards(shards: JsonObject?): JsonObject? {
        val owned = (shards?.get("owned") as? JsonArray).orEmpty().mapNotNull { pickFields(it, listOf("type", "amount_owned")) }
        return owned.takeIf { it.isNotEmpty() }?.let { JsonObject(mapOf("owned" to JsonArray(it))) }
    }

    private fun trimSkillTree(skillTree: JsonObject?): JsonObject? {
        if (skillTree == null) return null
        val out = linkedMapOf<String, JsonElement>()
        for (key in listOf("experience", "nodes", "tokens_spent", "selected_ability", "selected_skill_tree_slot")) {
            val fields = (skillTree[key] as? JsonObject)?.filterKeys(MINING_TREE_KEY::matches).orEmpty()
            if (fields.isNotEmpty()) out[key] = JsonObject(fields)
        }
        return out.takeIf { it.isNotEmpty() }?.let(::JsonObject)
    }

    private fun trimMiningCore(miningCore: JsonObject?): JsonObject? {
        if (miningCore == null) return null
        return JsonObject(miningCore.filter { (key, value) ->
            value !is JsonNull && (key == "crystals" || MINING_CORE_FIELD.matches(key))
        }).takeIf { it.isNotEmpty() }
    }

    private fun trimObjectives(objectives: JsonObject?): JsonObject? {
        val milestones = (objectives?.get("tutorial") as? JsonArray)?.filter { element ->
            (element as? JsonPrimitive)?.content?.startsWith(COMMISSION_MILESTONE) == true
        }.orEmpty()
        return if (milestones.isEmpty()) null else JsonObject(mapOf("tutorial" to JsonArray(milestones)))
    }

    private fun trimRift(rift: JsonObject?): JsonObject? {
        if (rift == null) return null
        val out = linkedMapOf<String, JsonElement>()
        singleFieldObject(rift["gallery"], "secured_trophies")?.let { out["gallery"] = it }
        singleFieldObject(rift["enigma"], "found_souls")?.let { out["enigma"] = it }
        singleFieldObject(rift["castle"], "grubber_stacks")?.let { out["castle"] = it }
        singleFieldObject(rift["wither_cage"], "killed_eyes")?.let { out["wither_cage"] = it }
        singleFieldObject(rift["dead_cats"], "found_cats")?.let { out["dead_cats"] = it }
        putNonNull(out, "lifetime_purchased_boundaries", rift["lifetime_purchased_boundaries"])
        trimDataFields(rift["inventory"], RIFT_INVENTORIES)?.let { out["inventory"] = it }
        return out.takeIf { it.isNotEmpty() }?.let(::JsonObject)
    }

    private fun trimGarden(garden: JsonObject): JsonObject? {
        val out = linkedMapOf<String, JsonElement>()
        pickFields(garden, GARDEN_FIELDS)?.let(out::putAll)
        pickFields(garden["composter_data"], COMPOSTER_FIELDS)?.let { out["composter_data"] = it }
        pickFields(garden["commission_data"], VISITOR_FIELDS)?.let { out["commission_data"] = it }
        return out.takeIf { it.isNotEmpty() }?.let(::JsonObject)
    }

    private fun trimMuseum(members: JsonObject, normalizedUuid: String): JsonObject? {
        val member = findMember(members, normalizedUuid) ?: return null
        val out = linkedMapOf<String, JsonElement>()
        val items = (member["items"] as? JsonObject)?.mapNotNull { (id, donation) ->
            pickFields(donation, listOf("items", "borrowing"))?.let { id to it }
        }.orEmpty().toMap()
        if (items.isNotEmpty()) out["items"] = JsonObject(items)
        val special = (member["special"] as? JsonArray)?.mapNotNull { singleFieldObject(it, "items") }.orEmpty()
        if (special.isNotEmpty()) out["special"] = JsonArray(special)
        return out.takeIf { it.isNotEmpty() }?.let(::JsonObject)
    }

    private fun trimDataFields(element: JsonElement?, fields: List<String>): JsonObject? {
        val obj = element as? JsonObject ?: return null
        val out = fields.mapNotNull { key -> singleFieldObject(obj[key], "data")?.let { key to it } }.toMap()
        return out.takeIf { it.isNotEmpty() }?.let(::JsonObject)
    }

    private fun trimCrimson(crimson: JsonObject?): JsonObject? {
        if (crimson == null) return null
        val out = linkedMapOf<String, JsonElement>()
        for (key in CRIMSON_FIELDS) {
            putNonNull(out, key, crimson[key])
        }
        pickFields(crimson["kuudra_completed_tiers"], KUUDRA_TIERS)?.let { out["kuudra_completed_tiers"] = it }
        singleFieldObject(crimson["abiphone"], "active_contacts")?.let { out["abiphone"] = it }
        return out.takeIf { it.isNotEmpty() }?.let(::JsonObject)
    }

    private fun isActiveMember(member: JsonElement): Boolean {
        val status = (member as? JsonObject)?.get("profile") as? JsonObject ?: return true
        val confirmed = (status["coop_invitation"] as? JsonObject)?.get("confirmed") as? JsonPrimitive
        return status["deletion_notice"] !is JsonObject && confirmed?.booleanOrNull != false
    }

    private fun coopSocialXp(allMembers: JsonObject): Double = allMembers.values.sumOf { member ->
        val playerData = (member as? JsonObject)?.get("player_data") as? JsonObject
        ((playerData?.get("experience") as? JsonObject)?.get(SOCIAL_SKILL) as? JsonPrimitive)?.doubleOrNull ?: 0.0
    }

    private fun trimPlayerData(playerData: JsonObject?, coopSocialXp: Double): JsonObject? {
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
            if (coopSocialXp > 0) skills[SOCIAL_SKILL] = JsonPrimitive(coopSocialXp)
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
        putNonNull(out, "garden_chips", playerData["garden_chips"])
        return out.takeIf { it.isNotEmpty() }?.let(::JsonObject)
    }

    private fun trimJacobsContest(jacobs: JsonObject?): JsonObject? {
        if (jacobs == null) return null
        val out = linkedMapOf<String, JsonElement>()
        pickFields(jacobs, JACOB_FIELDS)?.let(out::putAll)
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
            trimContestStats(contestsObj)?.let { out["contest_stats"] = it }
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

    private fun trimContestStats(contests: JsonObject): JsonObject? {
        val harvests = contests.mapNotNull { (key, value) ->
            val collected = ((value as? JsonObject)?.get("collected") as? JsonPrimitive)?.longOrNull ?: return@mapNotNull null
            if (collected < MIN_CONTEST_CROPS) null else key.substringAfter(':').substringAfter(':') to collected
        }
        if (harvests.isEmpty()) return null
        val best = harvests.groupBy({ it.first }, { it.second }).mapValues { JsonPrimitive(it.value.max()) }
        return JsonObject(mapOf("joined" to JsonPrimitive(harvests.size), "best" to JsonObject(best)))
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
                val mods = (pet["extra"] as? JsonObject)?.filterKeys { it.endsWith("_mod") }.orEmpty()
                if (mods.isNotEmpty()) fields["extra"] = JsonObject(mods)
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

    private fun hiddenCollectionTiers(allMembers: JsonObject): JsonObject? {
        val unlocked = allMembers.values.filter(::isActiveMember).filterIsInstance<JsonObject>().map { member ->
            member to ((member["player_data"] as? JsonObject)?.get("unlocked_coll_tiers") as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.content }
        }
        if (unlocked.none { (member, tiers) -> (member["collection"] as? JsonObject).isNullOrEmpty() && tiers.isNotEmpty() }) return null
        val highest = unlocked.flatMap { it.second }.groupBy({ it.substringBeforeLast('_') }, { it.substringAfterLast('_').toIntOrNull() ?: 0 })
        return JsonObject(highest.mapValues { (_, tiers) -> tiers.max() }.filterValues { it > 0 }.mapValues { JsonPrimitive(it.value) })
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

        for (key in listOf("backpack_contents", "backpack_icons")) {
            val slots = inventory[key] as? JsonObject ?: continue
            trimDataFields(slots, slots.keys.toList())?.let { out[key] = it }
        }

        trimDataFields(inventory["bag_contents"], BAGS)?.let { out["bag_contents"] = it }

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
