package ru.joutak.sg.game

import org.bukkit.entity.Player
import ru.joutak.sg.SGPlugin
import java.util.UUID

class Game(val participants: MutableList<UUID>) {

    val originalParticipants = participants.toList()

    var startedAtMs = 0L

    val leftAtMs = mutableMapOf<UUID, Long>()

    lateinit var worldName: String

    fun start() {
        startedAtMs = System.currentTimeMillis()

        SGPlugin.instance.logger.info("Начата игра $this!")
    }

    fun removePlayer(player: Player) {
        participants.remove(player.uniqueId)

        leftAtMs[player.uniqueId] = System.currentTimeMillis()
    }

    fun finish() {
        GameManager.finish(this)
    }
}