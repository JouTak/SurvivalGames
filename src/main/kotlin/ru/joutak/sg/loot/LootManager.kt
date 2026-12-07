package ru.joutak.sg.loot

import org.bukkit.Material
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.java.JavaPlugin
import java.io.File
import kotlin.random.Random

object LootManager {

    private data class LootItem(
        val material: Material,
        val weight: Int,
        val min: Int,
        val max: Int
    )

    private data class LootPool(
        val minRolls: Int,
        val maxRolls: Int,
        val items: List<LootItem>
    )

    private var pools = emptyMap<String, LootPool>()

    fun load(plugin: JavaPlugin): Boolean {
        val file = File(plugin.dataFolder, "loot.yml")

        if (!file.exists()) {
            plugin.saveResource("loot.yml", false)
        }

        val config = YamlConfiguration.loadConfiguration(file)
        val poolsSection = config.getConfigurationSection("pools") ?: return false

        val loadedPools = mutableMapOf<String, LootPool>()

        for (poolName in poolsSection.getKeys(false)) {
            val section = poolsSection.getConfigurationSection(poolName) ?: continue
            val rolls = section.getConfigurationSection("rolls") ?: continue

            val minRolls = rolls.getInt("min")
            val maxRolls = rolls.getInt("max")

            if (minRolls !in 0..maxRolls) continue

            val items = mutableListOf<LootItem>()

            for (entry in section.getMapList("items")) {
                val material = Material.matchMaterial(entry["material"]?.toString() ?: "") ?: continue
                val weight = (entry["weight"] as? Number)?.toInt() ?: continue
                val min = (entry["min"] as? Number)?.toInt() ?: continue
                val max = (entry["max"] as? Number)?.toInt() ?: continue

                if (!material.isItem || weight <= 0 || min < 1 || max < min) continue

                items.add(LootItem(material, weight, min, max))
            }

            if (items.isEmpty()) continue

            loadedPools[poolName] = LootPool(minRolls, maxRolls, items)
        }

        pools = loadedPools

        plugin.logger.info("Загружено ${pools.size} лут пулов.")

        return pools.isNotEmpty()
    }

    fun generate(inventory: Inventory, pool: String): Boolean {
        val lootPool = pools[pool] ?: return false

        repeat(Random.nextInt(lootPool.minRolls, lootPool.maxRolls + 1)) {
            val item = weightedRandom(lootPool.items) ?: return@repeat
            val amount = Random.nextInt(item.min, item.max + 1)

            inventory.addItem(ItemStack(item.material, amount))
        }

        shuffle(inventory)

        return true
    }

    fun shuffle(inventory: Inventory) {
        val contents = inventory.contents.toMutableList()
        contents.shuffle()
        inventory.contents = contents.toTypedArray()
    }

    private fun weightedRandom(items: List<LootItem>): LootItem? {
        val totalWeight = items.sumOf { it.weight.toLong() }

        if (totalWeight <= 0) return null

        var random = Random.nextLong(totalWeight)

        for (item in items) {
            random -= item.weight
            if (random < 0) return item
        }

        return null
    }
}