package ru.joutak.sg.listener

import org.bukkit.Bukkit
import org.bukkit.Sound
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.player.PlayerRespawnEvent
import ru.joutak.sg.game.GameManager

class PlayerLifeListener : Listener {

    @EventHandler
    fun onDeath(event: PlayerDeathEvent) {
        val game = GameManager.getGame(event.player) ?: return

        Bukkit.getWorld(game.worldName)!!.strikeLightningEffect(event.player.location)

        for (uuid in game.participants + game.spectators - event.player.uniqueId) {
            val player = Bukkit.getPlayer(uuid) ?: continue

            player.playSound(player.location, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.5f, 1.0f)
        }

        val killer = event.player.killer

        if (killer != null) {
            game.kills[killer.uniqueId] = (game.kills[killer.uniqueId] ?: 0) + 1

            event.player.killer = null
        }
    }

    @EventHandler
    fun onRespawn(event: PlayerRespawnEvent) {
        val game = GameManager.getGame(event.player) ?: return

        val loc = game.participants.mapNotNull { Bukkit.getPlayer(it)?.location }.randomOrNull() ?: Bukkit.getWorld(game.worldName)!!.spawnLocation

        event.respawnLocation = loc

        game.handleDeath(event.player)
    }
}