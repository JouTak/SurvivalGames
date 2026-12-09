package ru.joutak.sg.listener

import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerMoveEvent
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
}