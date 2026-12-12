package ru.joutak.sg

import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents
import org.bukkit.Bukkit
import org.bukkit.plugin.java.JavaPlugin
import ru.joutak.minigames.MiniGamesCore
import ru.joutak.minigames.managers.MatchmakingManager
import ru.joutak.sg.command.SGCommand
import ru.joutak.sg.config.SGConfig
import ru.joutak.sg.game.GameManager
import ru.joutak.sg.listener.ChestListener
import ru.joutak.sg.listener.ConstraintsListener
import ru.joutak.sg.listener.FreezeListener
import ru.joutak.sg.listener.PlayerLifeListener
import ru.joutak.sg.listener.PlayerSessionListener
import ru.joutak.sg.loot.LootManager
import ru.joutak.sg.world.SurfaceMapBuilder
import ru.joutak.sg.world.WorldManager

class SGPlugin : JavaPlugin() {
    companion object {
        lateinit var instance: JavaPlugin
    }

    override fun onEnable() {
        instance = this

        SGConfig.load()

        WorldManager.clearOnStartUp()

        registerEvents()

        registerCommands()

        MiniGamesCore.initialize(instance)

        GameManager.load()

        LootManager.load(instance)

        SurfaceMapBuilder.load(instance)

        Bukkit.getScheduler().runTask(instance, Runnable { WorldManager.loadSurface() })

        Bukkit.getScheduler().runTaskTimer(instance, Runnable {
            val gInstance = MatchmakingManager.pollReady()

            if (gInstance != null) {
                GameManager.createGame(gInstance)
            }
        }, 20L, 20L)

        instance.logger.info("Плагин ${instance.pluginMeta.name} версии ${instance.pluginMeta.version} включён!")
    }

    fun registerEvents() {
        Bukkit.getPluginManager().registerEvents(PlayerSessionListener(), instance)
        Bukkit.getPluginManager().registerEvents(PlayerLifeListener(), instance)
        Bukkit.getPluginManager().registerEvents(ChestListener(instance), instance)
        Bukkit.getPluginManager().registerEvents(FreezeListener(), instance)
        Bukkit.getPluginManager().registerEvents(ConstraintsListener(), instance)
    }

    fun registerCommands() {
        lifecycleManager.registerEventHandler(LifecycleEvents.COMMANDS) {
            it.registrar().register(
                SGCommand.create(),
                "SG commands"
            )
        }
    }

    override fun onDisable() {
        GameManager.shutdown()

        SurfaceMapBuilder.unload()
    }
}