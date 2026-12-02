package ru.joutak.sg.listener

import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import ru.joutak.sg.game.GameManager

class PlayerSessionListener : Listener {

    @EventHandler
    fun onJoin(event: PlayerJoinEvent) {
        GameManager.handleJoin(event.player)
    }

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) {
        GameManager.handleQuit(event.player)
    }
}