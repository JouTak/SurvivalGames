package ru.joutak.sg.listeners

import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.Container
import org.bukkit.Chunk
import org.bukkit.NamespacedKey
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockExplodeEvent
import org.bukkit.event.world.ChunkLoadEvent
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.event.entity.EntityExplodeEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.persistence.PersistentDataType
import ru.joutak.sg.arenas.ArenaManager
import ru.joutak.sg.loot.ChestManager
import ru.joutak.sg.loot.LootContainerType
import ru.joutak.sg.utils.PluginManager

object ChestListener : Listener {
    private data class LootContainer(val type: LootContainerType, var generated: Boolean = false)
    private data class BlockPosition(val x: Int, val y: Int, val z: Int)
    private data class ChunkPosition(val x: Int, val z: Int)
    private val arenaContainers = mutableMapOf<String, MutableMap<BlockPosition, LootContainer>>()
    private val initializedChunks = mutableMapOf<String, MutableSet<ChunkPosition>>()
    private val mapLootKey by lazy { NamespacedKey(PluginManager.survivalGames, "map_loot_container") }

    fun prepareArena(world: World) {
        arenaContainers[world.name] = mutableMapOf()
        initializedChunks[world.name] = mutableSetOf()
        // Only the spawn region is normally loaded here. All other chunks are handled lazily.
        world.loadedChunks.forEach(::registerMapContainers)
    }

    fun clearLootedChests(world: World) {
        arenaContainers.remove(world.name)
        initializedChunks.remove(world.name)
    }

    @EventHandler
    fun onChunkLoad(event: ChunkLoadEvent) {
        if (!ArenaManager.isArena(event.world)) return
        registerMapContainers(event.chunk)
    }

    @EventHandler(ignoreCancelled = true)
    fun onContainerOpen(event: PlayerInteractEvent) {
        val block = event.clickedBlock ?: return
        if (!ArenaManager.isArena(block.world) || !event.action.isRightClick) return
        generate(block)
    }

    @EventHandler(ignoreCancelled = true)
    fun onContainerBreak(event: BlockBreakEvent) = generate(event.block)

    @EventHandler(ignoreCancelled = true)
    fun onExplosion(event: EntityExplodeEvent) = event.blockList().forEach(::generate)

    @EventHandler(ignoreCancelled = true)
    fun onExplosion(event: BlockExplodeEvent) = event.blockList().forEach(::generate)

    @EventHandler(ignoreCancelled = true)
    fun onContainerPlace(event: BlockPlaceEvent) {
        if (ArenaManager.isArena(event.blockPlaced.world)) {
            arenaContainers[event.blockPlaced.world.name]?.remove(position(event.blockPlaced))
        }
    }

    private fun generate(block: Block) {
        val entry = arenaContainers[block.world.name]?.get(position(block)) ?: return
        if (entry.generated) return
        val state = block.state as? Container ?: return
        if (!state.persistentDataContainer.has(mapLootKey, PersistentDataType.BYTE)) return
        ChestManager.fillContainer(state.inventory, entry.type)
        entry.generated = true
    }
    
    private fun registerMapContainers(chunk: Chunk) {
        val worldName = chunk.world.name
        val containers = arenaContainers[worldName] ?: return
        val chunkPosition = ChunkPosition(chunk.x, chunk.z)
        if (!initializedChunks[worldName]!!.add(chunkPosition)) return

        chunk.tileEntities.forEach { state ->
            val type = LootContainerType.from(state.type) ?: return@forEach
            val container = state as? Container ?: return@forEach
            container.persistentDataContainer.set(mapLootKey, PersistentDataType.BYTE, 1.toByte())
            container.update()
            containers[position(container.block)] = LootContainer(type)
        }
    }

    private fun position(block: Block) = BlockPosition(block.x, block.y, block.z)
}
