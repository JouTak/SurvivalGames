package ru.joutak.sg.config

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.file.YamlConfiguration
import ru.joutak.sg.SGPlugin
import ru.joutak.sg.world.SpawnPoint
import java.io.File
import kotlin.math.max
import kotlin.math.min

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
        private set

    var timeBeforePVP = 30
        private set

    var timeBetweenPVPandaBorder = 30
        private set

    var borderCenter = SpawnPoint(0.0, 0.0, 0.0)
        private set

    var borderMaxSize = 512.0
        private set

    val ceremonySpawns = mutableMapOf<Int, SpawnPoint>()

    var timeFinishAfterCeremony = 15
        private set

    var countDownBeforeGame = 10
        private set

    var explosionForce = 8.0f
        private set

    var ceremonyOthersSpawn = SpawnPoint(0.0, 0.0, 0.0)
        private set

    var constraints = mutableSetOf<Pair<SpawnPoint, SpawnPoint>>()
        private set

    var timeBeforeTrapExplosion = 3
        private set

    val borderPhases = mutableListOf<Pair<Double, Int>>()

    var surfaceTpAfterBorder = 15
        private set

    var waitBeforeTp = 4
        private set

    var startFinishCountdownAfterTp = 30
        private set

    var timeUntilFinish = 30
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

        explosionForce = config.getDouble("default.explosionForce", 8.0).toFloat()

        timeBeforeTrapExplosion = config.getInt("default.timeBeforeTrapExplosion", 3)

        timeBeforePVP = config.getInt("timings.before_pvp", 30)

        surfaceTpAfterBorder = config.getInt("timings.surfaceTpAfterBorder", 15)

        waitBeforeTp = config.getInt("timings.waitBeforeTp", 4)

        timeBetweenPVPandaBorder = config.getInt("timings.between_pvp_and_border", 30)

        countDownBeforeGame = config.getInt("timings.countDownBeforeGame", 10)

        timeFinishAfterCeremony = config.getInt("timings.finish_after_ceremony", 15)

        startFinishCountdownAfterTp = config.getInt("timings.startFinishCountdownAfterTp", 30)

        timeUntilFinish = config.getInt("timings.timeUntilFinish", 30)

        borderCenter = SpawnPoint(
            config.getDouble("border.center.x", 0.0),
            config.getDouble("border.center.y", 0.0),
            config.getDouble("border.center.z", 0.0)
        )

        borderMaxSize = config.getDouble("border.max_size", 512.0)

        loadSpawns()

        loadCeremonySpawns(config.getConfigurationSection("ceremony.podiums"))

        val x = config.getDouble("ceremony.others.x", 0.0)
        val y = config.getDouble("ceremony.others.y", 0.0)
        val z = config.getDouble("ceremony.others.z", 0.0)
        val yaw = config.getDouble("ceremony.others.yaw", 0.0).toFloat()
        val pitch = config.getDouble("ceremony.others.pitch", 0.0).toFloat()

        ceremonyOthersSpawn = SpawnPoint(x, y, z, yaw, pitch)

        val p1x = config.getDouble("ceremony.constraints.point_one.x", -16.0)
        val p1y = config.getDouble("ceremony.constraints.point_one.y", -16.0)
        val p1z = config.getDouble("ceremony.constraints.point_one.z", -16.0)
        val p2x = config.getDouble("ceremony.constraints.point_two.x", 16.0)
        val p2y = config.getDouble("ceremony.constraints.point_two.y", 16.0)
        val p2z = config.getDouble("ceremony.constraints.point_two.z", 16.0)

        constraints.add(
            Pair(
                SpawnPoint(min(p1x, p2x), min(p1y, p2y), min(p1z, p2z)),
                SpawnPoint(max(p1x, p2x), max(p1y, p2y), max(p1z, p2z))
            )
        )

        loadBorderPhases(config.getConfigurationSection("border.phases"))
    }

    fun loadSpawns() {
        val file = File(SGPlugin.instance.dataFolder, "spawns.json")

        if (!file.exists()) {
            SGPlugin.instance.saveResource("spawns.json", true)
        }

        spawns = json.decodeFromString<Map<String, SpawnPoint>>(file.readText()).toMutableMap()
    }

    fun loadCeremonySpawns(config: ConfigurationSection?) {
        if (config == null) return

        for (id in config.getKeys(false)) {
            val place = id.toInt()

            val x = config.getDouble("$id.x", 0.0)
            val y = config.getDouble("$id.y", 0.0)
            val z = config.getDouble("$id.z", 0.0)
            val yaw = config.getDouble("$id.yaw", 0.0).toFloat()
            val pitch = config.getDouble("$id.pitch", 0.0).toFloat()

            ceremonySpawns[place] = SpawnPoint(x, y, z, yaw, pitch)

            val p1x = config.getDouble("$id.constraints.point_one.x", -16.0)
            val p1y = config.getDouble("$id.constraints.point_one.y", -16.0)
            val p1z = config.getDouble("$id.constraints.point_one.z", -16.0)
            val p2x = config.getDouble("$id.constraints.point_two.x", 16.0)
            val p2y = config.getDouble("$id.constraints.point_two.y", 16.0)
            val p2z = config.getDouble("$id.constraints.point_two.z", 16.0)

            constraints.add(
                Pair(
                    SpawnPoint(min(p1x, p2x), min(p1y, p2y), min(p1z, p2z)),
                    SpawnPoint(max(p1x, p2x), max(p1y, p2y), max(p1z, p2z))
                )
            )
        }
    }

    fun loadBorderPhases(config: ConfigurationSection?) {
        if (config == null) return

        for (id in config.getKeys(false)) {
            val size = config.getDouble("$id.final-size", 128.0)

            val time = config.getInt("$id.time", 30)

            borderPhases.add(Pair(size, time))
        }
    }

    fun saveSpawns() {
        val file = File(SGPlugin.instance.dataFolder, "spawns.json")

        if (!file.exists()) {
            SGPlugin.instance.saveResource("spawns.json", true)
        }

        file.writeText(json.encodeToString(spawns))
    }
}