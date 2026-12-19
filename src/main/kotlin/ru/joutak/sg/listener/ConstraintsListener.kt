package ru.joutak.sg.listener

import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.event.player.PlayerPortalEvent
import org.bukkit.event.player.PlayerTeleportEvent
import ru.joutak.sg.config.SGConfig
import ru.joutak.sg.game.GameManager

class ConstraintsListener : Listener {

    @EventHandler
    fun onMove(event: PlayerMoveEvent) {
        val game = GameManager.getGame(event.player) ?: return

        if (!game.ceremonyStarted) return

        if (SGConfig.constraints.any { (left, right) ->
                left.x <= event.to.x && event.to.x <= right.x &&
                        left.y <= event.to.y && event.to.y <= right.y &&
                        left.z <= event.to.z && event.to.z <= right.z
            }) return

        event.isCancelled = true
    }

    @EventHandler
    fun onSpectate(event: PlayerTeleportEvent) {
        val game = GameManager.getGame(event.player) ?: return

        if (event.player.gameMode != GameMode.SPECTATOR || event.cause != PlayerTeleportEvent.TeleportCause.SPECTATE) return

        if (Bukkit.getWorld(game.worldName)!! != event.to.world) event.isCancelled = true
    }

    @EventHandler
    fun onPortal(event: PlayerPortalEvent) {
        GameManager.getGame(event.player) ?: return

        event.isCancelled = true
    }
}