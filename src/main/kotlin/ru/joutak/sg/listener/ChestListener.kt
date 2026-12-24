package ru.joutak.sg.listener

import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.Sound
import org.bukkit.block.Block
import org.bukkit.block.Container
import org.bukkit.block.DoubleChest
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.event.inventory.InventoryOpenEvent
import org.bukkit.inventory.InventoryHolder
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.java.JavaPlugin
import ru.joutak.sg.SGPlugin
import ru.joutak.sg.config.SGConfig
import ru.joutak.sg.game.GameManager
import ru.joutak.sg.loot.LootManager

class ChestListener(plugin: JavaPlugin) : Listener {

    private val processedKey = NamespacedKey(plugin, "processed")

    private val pools = mapOf(
        "CHEST" to "chest",
        "TRAPPED_CHEST" to "trapped_chest",
        "BARREL" to "barrel",
        "WAXED_COPPER_CHEST" to "waxed_copper_chest",
        "WAXED_OXIDIZED_COPPER_CHEST" to "waxed_oxidized_copper_chest"
    )

    @EventHandler
    fun onPlace(event: BlockPlaceEvent) {
        GameManager.getGame(event.player) ?: return

        val block = event.blockPlaced

        if (block.type.name !in pools) return

        markProcessed(block)
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onOpen(event: InventoryOpenEvent) {
        val player = event.player as? Player ?: return

        val game = GameManager.getGame(player) ?: return

        if (!game.gameStarted || player.uniqueId in game.spectators) {
            event.isCancelled = true

            return
        }

        val inventory = event.inventory

        val blocks = getContainerBlocks(inventory.holder, inventory.location?.block)

        if (blocks.isEmpty()) return

        val pool = pools[blocks.first().type.name] ?: return

        if (blocks.any(::isProcessed)) {
            blocks.filterNot(::isProcessed).forEach(::markProcessed)

            return
        }

        if (!LootManager.generate(inventory, pool)) return

        blocks.forEach(::markProcessed)

        if (blocks.any { it.type == Material.TRAPPED_CHEST }) {
            blocks.forEach { it.world.playSound(it.location, Sound.ENTITY_PARROT_IMITATE_CREEPER, 1.0f, 1.0f) }

            val locs = blocks.map { it.location.clone().add(0.5, 1.25, 0.5) }

            game.tasks.add(
                Bukkit.getScheduler().runTaskLater(
                    SGPlugin.instance,
                    Runnable {
                        inventory.clear()

                        locs.forEach {
                            it.world.createExplosion(
                                it,
                                SGConfig.explosionForce,
                                false,
                                true
                            )
                        }
                    },
                    SGConfig.timeBeforeTrapExplosion * 20L
                )
            )
        }
    }

    private fun getContainerBlocks(
        holder: InventoryHolder?,
        fallback: Block?
    ): List<Block> {
        val blocks = when (holder) {
            is Container -> listOf(holder.block)

            is DoubleChest -> listOfNotNull(
                (holder.getLeftSide(false) as? Container)?.block,
                (holder.getRightSide(false) as? Container)?.block
            )

            else -> emptyList()
        }

        if (blocks.isNotEmpty()) return blocks

        return listOfNotNull(
            fallback?.takeIf { it.state is Container }
        )
    }

    private fun isProcessed(block: Block): Boolean {
        val container = block.getState(false) as? Container ?: return false

        return container.persistentDataContainer.has(
            processedKey,
            PersistentDataType.BYTE
        )
    }

    private fun markProcessed(block: Block) {
        val container = block.getState(false) as? Container ?: return

        container.persistentDataContainer.set(
            processedKey,
            PersistentDataType.BYTE,
            1.toByte()
        )

        container.update()
    }
}