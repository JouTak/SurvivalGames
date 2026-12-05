package ru.joutak.sg.game

import java.util.UUID

class Game(val participants: MutableList<UUID>) {

    val originalParticipants = participants.toList()

    var startedAtMs = 0L

    val leftAtMs = mutableMapOf<UUID, Long>()

    lateinit var worldName: String

    fun start() {
        startedAtMs = System.currentTimeMillis()
    }
}