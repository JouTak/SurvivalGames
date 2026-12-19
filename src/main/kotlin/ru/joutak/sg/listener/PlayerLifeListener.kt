package ru.joutak.sg.listener

import com.destroystokyo.paper.event.player.PlayerPostRespawnEvent
import org.bukkit.Bukkit
import org.bukkit.Sound
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.player.PlayerRespawnEvent
import ru.joutak.sg.game.GameManager
import ru.joutak.sg.world.WorldManager

class PlayerLifeListener : Listener {

    @EventHandler
    fun onDeath(event: PlayerDeathEvent) {
        val game = GameManager.getGame(event.player) ?: return

        if (game.startedAtMs == 0L) return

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

        game.handleDeath(event.player)
    }

    @EventHandler
    fun onRespawn(event: PlayerRespawnEvent) {
        val game = GameManager.getGame(event.player) ?: return

        val loc = if (game.startedAtMs == 0L) {
            WorldManager.getLobbyWorld().spawnLocation
        } else {
            Bukkit.getWorld(game.worldName)!!.spawnLocation
        }

        event.respawnLocation = loc
    }

    @EventHandler
    fun postRespawn(event: PlayerPostRespawnEvent) {
        val game = GameManager.getGame(event.player) ?: return

        game.setSpectator(event.player)
    }
}