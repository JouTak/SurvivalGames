package ru.joutak.sg.game

import org.bukkit.entity.Player
import ru.joutak.minigames.domain.GameInstanceConfig
import ru.joutak.minigames.domain.MatchmakingMode
import ru.joutak.minigames.managers.MatchmakingManager
import ru.joutak.sg.config.SGConfig
import ru.joutak.sg.world.WorldManager

object GameManager {

    fun handleJoin(player: Player) {
        sendToLobby(player)
    }

    fun handleQuit(player: Player) {
        sendToLobby(player)
    }

    fun load() {
        MatchmakingManager.loadInstances(
            listOf(
                GameInstanceConfig(
                    "default",
                    SGConfig.maxPlayers,
                    1,
                    meta = mapOf("matchmaking_mode" to "SOLO"),
                    matchmakingMode = MatchmakingMode.SOLO
                )
            )
        )
    }

    fun sendToLobby(player: Player) {
        val lobby = WorldManager.getLobbyWorld()

        player.health = 20.0
        player.saturation = 20.0f
        player.foodLevel = 20

        player.isInvulnerable = true

        player.teleport(lobby.spawnLocation)
    }
}