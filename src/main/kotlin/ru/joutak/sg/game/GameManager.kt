package ru.joutak.sg.game

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.entity.Player
import ru.joutak.minigames.command.ready.ReadyCommand
import ru.joutak.minigames.domain.GameInstance
import ru.joutak.minigames.domain.GameInstanceConfig
import ru.joutak.minigames.domain.MatchmakingMode
import ru.joutak.minigames.managers.MatchmakingManager
import ru.joutak.sg.SGPlugin
import ru.joutak.sg.config.SGConfig
import ru.joutak.sg.util.Freezer
import ru.joutak.sg.world.WorldManager
import java.util.UUID

object GameManager {

    val games = mutableSetOf<Game>()

    val gameByPlayer = mutableMapOf<UUID, Game>()

    var shutdownFlag = false

    fun handleJoin(player: Player) {
        sendToLobby(player)
    }

    fun handleQuit(player: Player) {
        sendToLobby(player)

        val game = gameByPlayer.remove(player.uniqueId) ?: return

        game.removePlayer(player)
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

    fun createGame(gInstance: GameInstance) {
        val everyone = gInstance.teams.flatten()

        if (!WorldManager.isAvailable()) {
            SGPlugin.instance.logger.severe("Template world is not available! Game won't start...")

            everyone.forEach { retry(it) }

            return
        } else if (SGConfig.spawns.isEmpty()) {
            SGPlugin.instance.logger.severe("No spawns were added! Game won't start...")

            everyone.forEach { retry(it) }

            return
        }

        gInstance.teams.forEach { it.clear() }

        val participants = gInstance.getActivePlayerIds().toMutableList()

        val game = Game(participants)

        games.add(game)

        participants.forEach { gameByPlayer[it] = game }

        WorldManager.generate(game)
    }

    fun retry(player: Player) {
        MatchmakingManager.removePlayer(player)

        player.sendMessage(Component.text("Не удалось создать игру. Повторяем попытку...", NamedTextColor.RED))

        Bukkit.getScheduler().runTask(SGPlugin.instance, Runnable {
            if (player.isOnline) {
                ReadyCommand.performReady(player)
            }
        })
    }

    fun shutdown() {
        shutdownFlag = true

        games.forEach { it.finish() }
    }

    fun finish(game: Game) {
        games.remove(game)

        for (uuid in game.participants.toList().plus(game.spectators.toList())) {
            gameByPlayer.remove(uuid)

            val player = Bukkit.getPlayer(uuid) ?: continue

            sendToLobby(player)

            if (!shutdownFlag) {
                MatchmakingManager.removePlayer(player)
            }
        }

        WorldManager.delete(game)

        SGPlugin.instance.logger.info("Завершена игра $game!")
    }

    fun getGame(player: Player) = gameByPlayer[player.uniqueId]

    fun sendToLobby(player: Player) {
        val lobby = WorldManager.getLobbyWorld()

        player.health = 20.0
        player.saturation = 20.0f
        player.foodLevel = 20

        player.isInvulnerable = true

        player.gameMode = GameMode.ADVENTURE

        player.inventory.clear()

        Freezer.unfreeze(player)

        player.activePotionEffects.forEach { player.removePotionEffect(it.type) }

        player.fireTicks = 0

        player.level = 0
        player.exp = 0.0f

        player.teleport(lobby.spawnLocation)
    }
}