package ru.joutak.sg.world

import org.bukkit.Bukkit
import org.bukkit.ChunkSnapshot
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.plugin.java.JavaPlugin
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.PriorityQueue
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.roundToInt

object SurfaceMapBuilder {
    private const val CACHE_VERSION = 1
    private const val UNKNOWN = Int.MIN_VALUE
    private const val NEIGHBORS = 16
    private const val RADIUS = 16
    private const val MAX_CELLS = 4_194_304L
    private const val MAX_ENTRIES = 10_000

    private var plugin: JavaPlugin? = null
    private var executor: ExecutorService? = null

    private data class Bounds(
        val minX: Int,
        val minZ: Int,
        val width: Int,
        val depth: Int,
        val minTerrainY: Int
    ) {
        init {
            require(width > 0 && depth > 0)
            require(width.toLong() * depth <= MAX_CELLS)
            require(minX.toLong() + width - 1 <= Int.MAX_VALUE)
            require(minZ.toLong() + depth - 1 <= Int.MAX_VALUE)
        }
        val maxX: Int get() = (minX.toLong() + width - 1).toInt()
        val maxZ: Int get() = (minZ.toLong() + depth - 1).toInt()
        val size: Int get() = width * depth
    }

    private data class CacheEntry(
        val bounds: Bounds,
        val future: CompletableFuture<SurfaceMap>
    )

    private data class Point(val x: Int, val z: Int, val y: Int)
    private data class Offset(val x: Int, val z: Int, val d2: Int)
    private data class Sample(val y: Int, val d2: Long)

    private val cache = ConcurrentHashMap<String, CacheEntry>()

    private val surfaceMaterials = setOf(
        Material.GRASS_BLOCK,
        Material.PODZOL,
        Material.COARSE_DIRT,
        Material.MYCELIUM
    )

    private val offsets = buildList {
        for (dz in -RADIUS..RADIUS) {
            for (dx in -RADIUS..RADIUS) {
                val d2 = dx * dx + dz * dz
                if (d2 in 1..RADIUS * RADIUS) {
                    add(Offset(dx, dz, d2))
                }
            }
        }
    }.sortedBy { it.d2 }

    private val cacheFile: File
        get() = File(requireNotNull(plugin).dataFolder, "cache/surfaces.bin")

    fun load(plugin: JavaPlugin) {
        check(Bukkit.isPrimaryThread())
        check(this.plugin == null) { "SurfaceMapBuilder is already loaded" }

        this.plugin = plugin
        executor = Executors.newSingleThreadExecutor()

        try {
            loadCache()
            plugin.logger.info("Loaded ${cache.size} surface maps from cache")
        } catch (e: Exception) {
            cache.clear()
            plugin.logger.warning("Failed to load surface cache: ${e.message}")
        }
    }

    fun load(
        arenaId: String,
        world: World,
        minX: Int,
        minZ: Int,
        width: Int = 128,
        depth: Int = 128,
        minTerrainY: Int = world.minHeight
    ): CompletableFuture<SurfaceMap> {
        check(Bukkit.isPrimaryThread())
        val owner = requireNotNull(plugin) { "Call load(plugin) first" }
        val worker = requireNotNull(executor)
        require(arenaId.isNotBlank())

        val bounds = Bounds(minX, minZ, width, depth, minTerrainY)
        val minY = maxOf(world.minHeight, minTerrainY)
        val maxY = world.maxHeight - 1
        require(minY <= maxY)
        require(minY >= Short.MIN_VALUE.toInt())
        require(world.maxHeight <= Short.MAX_VALUE.toInt())

        cache[arenaId]?.let { entry ->
            if (entry.bounds == bounds &&
                !entry.future.isCompletedExceptionally &&
                !entry.future.isCancelled
            ) {
                return entry.future
            }
        }

        val future = build(world, bounds, minY, maxY, worker)
        val entry = CacheEntry(bounds, future)
        cache.put(arenaId, entry)?.future?.cancel(false)

        future.whenComplete { _, error ->
            if (error != null && cache.remove(arenaId, entry)) {
                owner.logger.warning("Failed to build surface for $arenaId: ${error.message}")
            }
        }
        return future
    }

    operator fun get(arenaId: String): SurfaceMap? {
        val future = cache[arenaId]?.future ?: return null
        return readySurface(future)
    }

    fun isReady(arenaId: String): Boolean = this[arenaId] != null

    fun invalidate(arenaId: String) {
        check(Bukkit.isPrimaryThread())
        cache.remove(arenaId)?.future?.cancel(false)
    }

    fun unload() {
        check(Bukkit.isPrimaryThread())
        val owner = plugin ?: return

        try {
            saveCache()
        } catch (e: Exception) {
            owner.logger.warning("Failed to save surface cache: ${e.message}")
        } finally {
            val pending = cache.values.toList()
            cache.clear()
            pending.forEach { it.future.cancel(false) }
            executor?.shutdownNow()
            executor = null
            plugin = null
        }
    }

    private fun readySurface(future: CompletableFuture<SurfaceMap>): SurfaceMap? {
        if (!future.isDone || future.isCompletedExceptionally || future.isCancelled) {
            return null
        }
        return future.getNow(null)
    }

    private fun build(
        world: World,
        bounds: Bounds,
        minY: Int,
        maxY: Int,
        worker: ExecutorService
    ): CompletableFuture<SurfaceMap> {
        val futures = mutableListOf<CompletableFuture<ChunkSnapshot>>()

        for (cx in (bounds.minX shr 4)..(bounds.maxX shr 4)) {
            for (cz in (bounds.minZ shr 4)..(bounds.maxZ shr 4)) {
                futures += world.getChunkAtAsync(cx, cz, false, false)
                    .thenApply { chunk ->
                        check(Bukkit.isPrimaryThread())
                        requireNotNull(chunk) { "Chunk $cx, $cz is missing" }
                        chunk.getChunkSnapshot(true, false, false)
                    }
            }
        }

        return CompletableFuture.allOf(*futures.toTypedArray())
            .thenApplyAsync({
                val snapshots = futures.map { it.join() }
                    .associateBy { it.x to it.z }
                val heights = IntArray(bounds.size) { UNKNOWN }

                for (lz in 0 until bounds.depth) {
                    checkInterrupted()
                    for (lx in 0 until bounds.width) {
                        val x = bounds.minX + lx
                        val z = bounds.minZ + lz
                        val snapshot = snapshots.getValue((x shr 4) to (z shr 4))

                        heights[lz * bounds.width + lx] = findSurface(
                            snapshot, x and 15, z and 15, minY, maxY
                        )
                    }
                }

                SurfaceMap(
                    bounds.minX, bounds.minZ, bounds.width, bounds.depth,
                    interpolate(heights, bounds.width, bounds.depth)
                )
            }, worker)
    }

    private fun findSurface(
        snapshot: ChunkSnapshot,
        x: Int,
        z: Int,
        minY: Int,
        maxY: Int
    ): Int {
        val highestY = minOf(snapshot.getHighestBlockYAt(x, z), maxY)
        for (y in highestY downTo minY) {
            if (snapshot.getBlockType(x, y, z) in surfaceMaterials) {
                return y + 1
            }
        }
        return UNKNOWN
    }

    private fun interpolate(heights: IntArray, width: Int, depth: Int): ShortArray {
        val points = buildList {
            for (index in heights.indices) {
                if (heights[index] != UNKNOWN) {
                    add(Point(index % width, index / width, heights[index]))
                }
            }
        }
        require(points.isNotEmpty()) { "No surface points found" }

        return ShortArray(heights.size) { index ->
            if (index % width == 0) checkInterrupted()
            val height = heights[index]
            if (height != UNKNOWN) {
                height.toShort()
            } else {
                interpolatePoint(index % width, index / width, heights, width, depth, points).toShort()
            }
        }
    }

    private fun interpolatePoint(
        x: Int,
        z: Int,
        heights: IntArray,
        width: Int,
        depth: Int,
        points: List<Point>
    ): Int {
        val samples = ArrayList<Sample>(NEIGHBORS)
        for (offset in offsets) {
            val nx = x + offset.x
            val nz = z + offset.z
            if (nx !in 0 until width || nz !in 0 until depth) continue
            val height = heights[nz * width + nx]
            if (height == UNKNOWN) continue
            samples += Sample(height, offset.d2.toLong())
            if (samples.size == NEIGHBORS) break
        }

        val nearest = if (samples.size == NEIGHBORS) samples else findNearest(x, z, points)
        var weightedHeight = 0.0
        var totalWeight = 0.0
        for (sample in nearest) {
            val weight = 1.0 / sample.d2
            weightedHeight += sample.y * weight
            totalWeight += weight
        }
        return (weightedHeight / totalWeight).roundToInt()
    }

    private fun findNearest(x: Int, z: Int, points: List<Point>): Collection<Sample> {
        val queue = PriorityQueue<Sample>(compareByDescending { it.d2 })
        for (point in points) {
            val dx = x.toLong() - point.x
            val dz = z.toLong() - point.z
            val d2 = dx * dx + dz * dz
            if (queue.size < NEIGHBORS) {
                queue.add(Sample(point.y, d2))
            } else if (d2 < queue.peek().d2) {
                queue.poll()
                queue.add(Sample(point.y, d2))
            }
        }
        return queue
    }

    private fun checkInterrupted() {
        if (Thread.currentThread().isInterrupted) throw InterruptedException()
    }

    private fun loadCache() {
        val file = cacheFile
        if (!file.exists()) return

        DataInputStream(BufferedInputStream(file.inputStream())).use { input ->
            val version = input.readInt()
            require(version == CACHE_VERSION) { "Unsupported cache version: $version" }
            val count = input.readInt()
            require(count in 0..MAX_ENTRIES)

            val loaded = HashMap<String, CacheEntry>()
            var remainingBytes = file.length() - 8
            repeat(count) {
                val arenaId = input.readUTF()
                require(arenaId.isNotBlank() && arenaId !in loaded)
                val bounds = Bounds(
                    input.readInt(), input.readInt(), input.readInt(),
                    input.readInt(), input.readInt()
                )
                remainingBytes -= 22 + 2L * bounds.size
                require(remainingBytes >= 0) { "Truncated cache" }
                val heights = ShortArray(bounds.size) { input.readShort() }
                val surface = SurfaceMap(
                    bounds.minX, bounds.minZ, bounds.width, bounds.depth, heights
                )
                loaded[arenaId] = CacheEntry(bounds, CompletableFuture.completedFuture(surface))
            }
            require(input.read() == -1) { "Unexpected trailing cache data" }
            cache.putAll(loaded)
        }
    }

    private fun saveCache() {
        val ready = cache.mapNotNull { (arenaId, entry) ->
            readySurface(entry.future)?.let { Triple(arenaId, entry.bounds, it) }
        }.sortedBy { it.first }
        require(ready.size <= MAX_ENTRIES)

        val file = cacheFile
        Files.createDirectories(file.parentFile.toPath())
        val temp = Files.createTempFile(file.parentFile.toPath(), "surfaces-", ".tmp")

        try {
            DataOutputStream(BufferedOutputStream(Files.newOutputStream(temp))).use { output ->
                output.writeInt(CACHE_VERSION)
                output.writeInt(ready.size)
                for ((arenaId, bounds, surface) in ready) {
                    output.writeUTF(arenaId)
                    output.writeInt(bounds.minX)
                    output.writeInt(bounds.minZ)
                    output.writeInt(bounds.width)
                    output.writeInt(bounds.depth)
                    output.writeInt(bounds.minTerrainY)
                    for (height in surface.copyHeights()) {
                        output.writeShort(height.toInt())
                    }
                }
            }

            try {
                Files.move(temp, file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temp, file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(temp)
        }
        plugin?.logger?.info("Saved ${ready.size} surface maps to cache")
    }
}
