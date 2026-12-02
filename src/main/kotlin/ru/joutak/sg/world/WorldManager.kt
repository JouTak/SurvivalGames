package ru.joutak.sg.world

import org.bukkit.Bukkit
import org.bukkit.GameRules
import org.bukkit.World
import org.bukkit.WorldCreator
import ru.joutak.sg.config.SGConfig

object WorldManager {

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
}