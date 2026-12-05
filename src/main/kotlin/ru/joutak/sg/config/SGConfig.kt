package ru.joutak.sg.config

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.bukkit.configuration.file.YamlConfiguration
import ru.joutak.sg.SGPlugin
import ru.joutak.sg.world.SpawnPoint
import java.io.File

object SGConfig {

    val json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    var lobbyWorldName: String = "lobby"
        private set

    var maxPlayers: Int = 4
        private set

    var templateWorldName: String = "template"
        private set

    var spawns = mutableMapOf<String, SpawnPoint>()

    fun load() {
        val file = File(SGPlugin.instance.dataFolder, "config.yml")

        if (!file.exists()) {
            SGPlugin.instance.saveResource("config.yml", true)
        }

        val config = YamlConfiguration.loadConfiguration(file)

        maxPlayers = config.getInt("default.maxPlayers", 4)

        lobbyWorldName = config.getString("default.lobbyWorldName") ?: "lobby"

        templateWorldName = config.getString("default.templateWorldName") ?: "template"

        loadSpawns()
    }

    fun loadSpawns() {
        val file = File(SGPlugin.instance.dataFolder, "spawns.json")

        if (!file.exists()) {
            SGPlugin.instance.saveResource("spawns.json", true)
        }

        spawns = json.decodeFromString<Map<String, SpawnPoint>>(file.readText()).toMutableMap()
    }

    fun saveSpawns() {
        val file = File(SGPlugin.instance.dataFolder, "spawns.json")

        if (!file.exists()) {
            SGPlugin.instance.saveResource("spawns.json", true)
        }

        file.writeText(json.encodeToString(spawns))
    }
}