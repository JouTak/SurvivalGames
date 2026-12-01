package ru.joutak.sg

import org.bukkit.plugin.java.JavaPlugin
import ru.joutak.minigames.MiniGamesCore

class SGPlugin : JavaPlugin() {
    companion object {
        lateinit var instance: JavaPlugin
    }

    override fun onEnable() {
        instance = this

        MiniGamesCore.initialize(instance)

        instance.logger.info("Плагин ${instance.pluginMeta.name} версии ${instance.pluginMeta.version} включён!")
    }

    override fun onDisable() {

    }
}