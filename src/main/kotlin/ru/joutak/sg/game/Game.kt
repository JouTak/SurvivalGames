package ru.joutak.sg.game

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.title.Title
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.GameRules
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.scheduler.BukkitRunnable
import org.bukkit.scheduler.BukkitTask
import ru.joutak.sg.SGPlugin
import java.util.UUID

class Game(val participants: MutableList<UUID>) {

    val originalParticipants = participants.toList()

    var startedAtMs = 0L

    val leftAtMs = mutableMapOf<UUID, Long>()

    val tasks = mutableSetOf<BukkitTask>()

    lateinit var worldName: String

    fun start() {
        startedAtMs = System.currentTimeMillis()

        registerTasks()

        for (uuid in participants) {
            val player = Bukkit.getPlayer(uuid) ?: continue

            resetStats(player)
        }

        SGPlugin.instance.logger.info("Начата игра $this!")
    }

    fun resetStats(player: Player) {
        player.health = 20.0
        player.saturation = 20.0f
        player.foodLevel = 20

        player.isInvulnerable = false

        player.gameMode = GameMode.SURVIVAL

        player.inventory.clear()
    }

    fun registerTasks() {
        tasks.add(taskEnablePVP().runTaskLater(SGPlugin.instance, 15 * 20L))
    }

    fun taskEnablePVP() = object : BukkitRunnable() {
        override fun run() {
            val world = Bukkit.getWorld(worldName)!!

            world.setGameRule(GameRules.PVP, true)
            world.setGameRule(GameRules.LOCATOR_BAR, true)

            val title = Title.title(
                Component.text("ПВП ВКЛЮЧЕНО", NamedTextColor.RED),
                Component.text(""),
                10,
                40,
                10
            )

            for (uuid in participants) {
                val player = Bukkit.getPlayer(uuid) ?: continue

                player.showTitle(title)

                player.playSound(player.location, Sound.BLOCK_BEACON_ACTIVATE, 0.75f, 1.0f)
            }
        }
    }

    fun removePlayer(player: Player) {
        participants.remove(player.uniqueId)

        leftAtMs[player.uniqueId] = System.currentTimeMillis()
    }

    fun finish() {
        for (task in tasks) {
            try {
                task.cancel()
            } catch (_: Exception) {}
        }

        GameManager.finish(this)
    }
}