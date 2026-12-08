package ru.joutak.sg.util

import org.bukkit.attribute.Attribute
import org.bukkit.entity.Player
import java.util.UUID

object Freezer {

    val states = mutableMapOf<UUID, Boolean>()

    fun freeze(player: Player) {
        states[player.uniqueId] = true

        player.getAttribute(Attribute.MOVEMENT_SPEED)?.baseValue = 0.0

        player.getAttribute(Attribute.JUMP_STRENGTH)?.baseValue = 0.0
    }

    fun unfreeze(player: Player) {
        states[player.uniqueId] = false

        player.getAttribute(Attribute.MOVEMENT_SPEED)?.baseValue = 0.1

        player.getAttribute(Attribute.JUMP_STRENGTH)?.baseValue = 0.42
    }
}