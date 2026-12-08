package ru.joutak.sg.listener

import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerMoveEvent
import ru.joutak.sg.util.Freezer

class FreezeListener : Listener {

    @EventHandler
    fun onMove(event: PlayerMoveEvent) {
        if (Freezer.states[event.player.uniqueId] ?: false) {
            if (event.from.x != event.to.x || event.from.z != event.to.z || event.from.y != event.to.y) {
                event.isCancelled = true
            }
        }
    }
}