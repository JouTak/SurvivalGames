package ru.joutak.sg.world

import org.bukkit.Bukkit
import org.bukkit.GameRules
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.WorldCreator
import org.bukkit.scheduler.BukkitRunnable
import ru.joutak.sg.SGPlugin
import ru.joutak.sg.config.SGConfig
import ru.joutak.sg.game.Game
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.BasicFileAttributes

object WorldManager {

    var count = 0L

    val worldNameByGame = mutableMapOf<Game, String>()

    val excluded = setOf("data", "poi")

    var surfaceGame: Game? = null

    fun getLobbyWorld(): World {
        val file = Bukkit.getServer().levelDirectory
            .resolve("dimensions")
            .resolve("minecraft")
            .resolve(SGConfig.lobbyWorldName)
            .toFile()

        var world: World? = null

        if (file.exists()) {
            world = Bukkit.createWorld(WorldCreator(SGConfig.lobbyWorldName))
        }

        if (world == null) {
            world = Bukkit.getWorlds()[0]
        }

        world.setGameRule(GameRules.ADVANCE_TIME, false)
        world.setGameRule(GameRules.ADVANCE_WEATHER, false)
        world.setGameRule(GameRules.SPAWN_MOBS, false)
        world.setGameRule(GameRules.SPAWN_MONSTERS, false)
        world.setGameRule(GameRules.SPAWN_PATROLS, false)
        world.setGameRule(GameRules.SPAWN_WARDENS, false)
        world.setGameRule(GameRules.SPAWN_PHANTOMS, false)
        world.setGameRule(GameRules.IMMEDIATE_RESPAWN, true)

        return world
    }

    fun isAvailable(): Boolean {
        val file = Bukkit.getServer().levelDirectory
            .resolve("dimensions")
            .resolve("minecraft")
            .resolve(SGConfig.templateWorldName)
            .toFile()

        if (!file.exists()) return false

        val world = Bukkit.createWorld(WorldCreator(SGConfig.templateWorldName))

        if (world != null) {
            Bukkit.unloadWorld(world, false)

            return true
        }

        return false
    }

    fun loadSurface() {
        if (SurfaceMapBuilder.isReady(SGConfig.templateWorldName)) return

        val worldName = "${SGConfig.templateWorldName}_${count++}"

        val source = Bukkit.getServer().levelDirectory
            .resolve("dimensions")
            .resolve("minecraft")
            .resolve(SGConfig.templateWorldName)

        val target = Bukkit.getServer().levelDirectory
            .resolve("dimensions")
            .resolve("minecraft")
            .resolve(worldName)

        copy(source, target)

        val world = WorldCreator(worldName)
            .generator(VoidGenerator())
            .forcedSpawnPosition(Location(null, 0.0, 0.0, 0.0), 0f, 0f)
            .createWorld()!!

        val lowest = -(SGConfig.borderPhases.last().first / 2).toInt()

        val size = SGConfig.borderPhases.last().first.toInt()

        val game = Game(mutableListOf())

        game.worldName = worldName

        SurfaceMapBuilder.load(
            SGConfig.templateWorldName,
            world,
            lowest,
            lowest,
            size,
            size
        )

        surfaceGame = game

        worldNameByGame[game] = worldName

        SGPlugin.instance.logger.info("Начато построение поверхности.")
    }

    fun unloadSurface() {
        if (surfaceGame != null) {
            delete(surfaceGame!!)

            surfaceGame = null
        }
    }

    fun generate(game: Game) {
        val worldName = "${SGConfig.templateWorldName}_${count++}"

        val source = Bukkit.getServer().levelDirectory
            .resolve("dimensions")
            .resolve("minecraft")
            .resolve(SGConfig.templateWorldName)

        val target = Bukkit.getServer().levelDirectory
            .resolve("dimensions")
            .resolve("minecraft")
            .resolve(worldName)

        copy(source, target)

        val world = WorldCreator(worldName)
            .generator(VoidGenerator())
            .forcedSpawnPosition(Location(null, 0.0, 0.0, 0.0), 0f, 0f)
            .createWorld()!!

        world.spawnLocation = Location(world, 0.0, 0.0, 0.0, 0f, 0f)

        world.setGameRule(GameRules.PVP, false)
        world.setGameRule(GameRules.LOCATOR_BAR, false)
        world.setGameRule(GameRules.SHOW_ADVANCEMENT_MESSAGES, false)
        world.setGameRule(GameRules.ADVANCE_TIME, false)
        world.setGameRule(GameRules.ADVANCE_WEATHER, false)
        world.setGameRule(GameRules.IMMEDIATE_RESPAWN, true)
        world.setGameRule(GameRules.SPAWN_MOBS, false)
        world.setGameRule(GameRules.SPAWN_MONSTERS, false)
        world.setGameRule(GameRules.SPAWN_PATROLS, false)
        world.setGameRule(GameRules.SPAWN_WARDENS, false)
        world.setGameRule(GameRules.SPAWN_PHANTOMS, false)

        val border = world.worldBorder

        border.center.set(SGConfig.borderCenter.x, SGConfig.borderCenter.y, SGConfig.borderCenter.z)

        border.changeSize(SGConfig.borderMaxSize, 0L)

        worldNameByGame[game] = worldName

        game.worldName = worldName

        if (SurfaceMapBuilder.isReady(SGConfig.templateWorldName)) {
            unloadSurface()

            game.start()
        } else {
            SGPlugin.instance.logger.info("Ожидание подготовки поверхности.")

            object : BukkitRunnable() {
                override fun run() {
                    if (SurfaceMapBuilder.isReady(SGConfig.templateWorldName)) {
                        cancel()

                        unloadSurface()

                        game.start()
                    }
                }
            }.runTaskTimer(SGPlugin.instance, 20L, 20L)
        }
    }

    fun delete(game: Game) {
        val worldName = worldNameByGame.remove(game) ?: return

        Bukkit.unloadWorld(worldName, false)

        val target = Bukkit.getServer().levelDirectory
            .resolve("dimensions")
            .resolve("minecraft")
            .resolve(worldName)
            .toFile()

        target.deleteRecursively()
    }

    fun copy(source: Path, target: Path) {
        Files.walkFileTree(source, object : SimpleFileVisitor<Path>() {
            override fun preVisitDirectory(
                dir: Path,
                attrs: BasicFileAttributes
            ): FileVisitResult {
                val relative = source.relativize(dir)

                if (relative.toString() in excluded) {
                    return FileVisitResult.SKIP_SUBTREE
                }

                Files.createDirectories(target.resolve(relative))
                return FileVisitResult.CONTINUE
            }

            override fun visitFile(
                file: Path,
                attrs: BasicFileAttributes
            ): FileVisitResult {
                val relative = source.relativize(file)

                if (relative.toString() !in excluded) {
                    Files.copy(
                        file,
                        target.resolve(relative),
                        StandardCopyOption.REPLACE_EXISTING
                    )
                }

                return FileVisitResult.CONTINUE
            }
        })
    }

    fun clearOnStartUp() {
        val regex = Regex("${SGConfig.templateWorldName}_\\d+")

        val worldsFolder = Bukkit.getServer().levelDirectory
            .resolve("dimensions")
            .resolve("minecraft")
            .toFile()

        worldsFolder.listFiles().filter { f -> regex.matches(f.name) }.forEach { file -> file.deleteRecursively() }
    }
}