package ru.joutak.sg.config

import org.bukkit.configuration.file.YamlConfiguration
import ru.joutak.sg.SGPlugin
import java.io.File

object SGConfig {

    fun load() {
        val file = File(SGPlugin.instance.dataFolder, "config.yml")

        if (!file.exists()) {
            SGPlugin.instance.saveResource("config.yml", true)
        }

        val config = YamlConfiguration.loadConfiguration(file)
    }
}