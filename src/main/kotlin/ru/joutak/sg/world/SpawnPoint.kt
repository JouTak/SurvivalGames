package ru.joutak.sg.world

import kotlinx.serialization.Serializable

@Serializable
data class SpawnPoint(val x: Double, val y: Double, val z: Double, val yaw: Float = 0f, val pitch: Float = 0f)
