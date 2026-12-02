package ru.joutak.sg.config

import org.bukkit.configuration.file.YamlConfiguration
import ru.joutak.sg.SGPlugin
import java.io.File

object SGConfig {

    var lobbyWorldName: String = "lobby"
        private set

    var maxPlayers: Int = 4
        private set

    var templateWorldName: String = "template"
        private set

    fun load() {
        val file = File(SGPlugin.instance.dataFolder, "config.yml")

        if (!file.exists()) {
            SGPlugin.instance.saveResource("config.yml", true)
        }

        val config = YamlConfiguration.loadConfiguration(file)

        maxPlayers = config.getInt("default.maxPlayers", 4)

        lobbyWorldName = config.getString("default.lobbyWorldName") ?: "lobby"

        templateWorldName = config.getString("default.templateWorldName") ?: "template"
    }
}