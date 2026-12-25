package ru.joutak.sg.game

import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.datacomponent.item.DeathProtection
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor
import org.bukkit.Bukkit
import org.bukkit.EntityEffect
import org.bukkit.GameMode
import org.bukkit.GameRules
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerTeleportEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.scheduler.BukkitRunnable
import org.bukkit.scheduler.BukkitTask
import org.bukkit.util.Vector
import ru.joutak.minigames.MiniGamesAPI
import ru.joutak.minigames.config.ConfigKeys
import ru.joutak.minigames.results.model.CompletionStatus
import ru.joutak.minigames.results.model.MatchContext
import ru.joutak.minigames.results.model.MatchResult
import ru.joutak.minigames.results.model.Metric
import ru.joutak.minigames.results.model.PlayerResult
import ru.joutak.minigames.results.model.ResultPlacementResolver
import ru.joutak.minigames.results.model.TeamResult
import ru.joutak.sg.SGPlugin
import ru.joutak.sg.config.SGConfig
import ru.joutak.sg.ui.ScoreBoardManager
import ru.joutak.sg.util.Freezer
import ru.joutak.sg.util.LimitedRunnable
import ru.joutak.sg.world.SpawnPoint
import ru.joutak.sg.world.SurfaceMap
import ru.joutak.sg.world.SurfaceMapBuilder
import java.util.UUID
import kotlin.math.abs
import kotlin.math.ceil

class Game(val participants: MutableList<UUID>) {

    val originalParticipants = participants.toList()

    var startedAtMs = 0L

    val leftAtMs = mutableMapOf<UUID, Long>()

    val tasks = mutableSetOf<BukkitTask>()

    val spectators = mutableSetOf<UUID>()

    var ceremonyStarted = false

    var gameStarted = false

    lateinit var places: Map<UUID, Int>

    val diedAt = mutableMapOf<UUID, Long>()

    val kills = mutableMapOf<UUID, Int>()

    var endedAtMs = 0L

    var resultRecorded = false

    var borderPhasePointer = 0

    var shrinkState = Triple(false, false, false)

    var shrinkSeconds = 0

    private var borderCountdownTask: BukkitTask? = null

    var finishTime = -1

    var forceFinish = false

    private var draw = false

    val scoreBoardManager = ScoreBoardManager(this)

    lateinit var worldName: String

    fun start() {
        startedAtMs = System.currentTimeMillis()

        setPlayers()

        tasks.add(taskCountdown().runTaskTimer(SGPlugin.instance, 2L, 2L))

        SGPlugin.instance.logger.info("Начата игра $this!")
    }

    fun resetStats(player: Player) {
        player.health = 20.0
        player.saturation = 20.0f
        player.foodLevel = 20

        player.isInvulnerable = false

        player.gameMode = GameMode.ADVENTURE

        player.level = SGConfig.countDownBeforeGame
        player.exp = 1.0f

        player.activePotionEffects.forEach { player.removePotionEffect(it.type) }

        player.fireTicks = 0

        player.inventory.clear()
    }

    fun setPlayers() {
        val spawns = SGConfig.spawns.values.toSet()

        val usedSpawns = mutableSetOf<SpawnPoint>()

        for (uuid in participants) {
            val player = Bukkit.getPlayer(uuid) ?: continue

            resetStats(player)

            Freezer.freeze(player)

            scoreBoardManager.add(player)

            if (usedSpawns.size == spawns.size) usedSpawns.clear()

            val spawn = (spawns - usedSpawns).random()

            usedSpawns.add(spawn)

            player.teleport(Location(Bukkit.getWorld(worldName), spawn.x, spawn.y, spawn.z, spawn.yaw, spawn.pitch))
        }
    }

    fun beginGame() {
        gameStarted = true

        val bar = gradient("Игра началась", 0xFF758C, 0xFFB199)

        for (uuid in participants) {
            val player = Bukkit.getPlayer(uuid) ?: continue

            player.gameMode = GameMode.SURVIVAL

            player.level = 0

            player.exp = 0.0f

            tasks.add(
                LimitedRunnable(
                    {if (player.isOnline && player.uniqueId in participants) player.sendActionBar(bar)},
                    3
                ).runTaskTimer(SGPlugin.instance, 0L, 20L)
            )

            player.playSound(player.location, Sound.ITEM_GOAT_HORN_SOUND_1, 0.75f, 1.0f)

            Freezer.unfreeze(player)
        }

        tasks.add(taskEnablePVP().runTaskLater(SGPlugin.instance, SGConfig.timeBeforePVP * 20L))
    }

    fun taskCountdown() = object : BukkitRunnable() {
        override fun run() {
            val players = participants.mapNotNull { Bukkit.getPlayer(it) }

            if (players.any { it.level == 1 && it.exp < 0.1f }) {
                cancel()

                beginGame()

                return
            }

            for (player in players) {
                if (player.exp < 0.1f) {
                    player.level--

                    player.exp = 1.0f

                    player.playSound(player.location, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.0f)
                } else {
                    player.exp -= 0.1f
                }
            }
        }
    }

    fun taskDoBorder(): BukkitRunnable = object : BukkitRunnable() {
        override fun run() {
            borderCountdownTask?.cancel()

            if (borderPhasePointer >= SGConfig.borderPhases.size) {
                tasks.add(taskPrepareTeleport().runTaskLater(SGPlugin.instance, SGConfig.surfaceTpAfterBorder * 20L))

                shrinkState = Triple(true, true, true)

                scoreBoardManager.updateAll()

                return
            }

            val phase = SGConfig.borderPhases[borderPhasePointer++]

            shrinkState = Triple(true, phase.component1() != Bukkit.getWorld(worldName)!!.worldBorder.size, false)

            shrinkSeconds = phase.component2()

            scoreBoardManager.updateAll()

            Bukkit.getWorld(worldName)!!.worldBorder.changeSize(phase.component1(), phase.component2() * 20L)

            tasks.add(taskDoBorder().runTaskLater(SGPlugin.instance, phase.component2() * 20L))

            val countdown = taskBorderCountdown().runTaskTimer(SGPlugin.instance, 20L, 20L)
            borderCountdownTask = countdown
            tasks.add(countdown)
        }
    }

    fun taskBorderCountdown() = object : BukkitRunnable() {
        override fun run() {
            if (shrinkSeconds-- <= 0) {
                cancel()

                return
            }

            scoreBoardManager.updateAll()
        }
    }

    fun taskPrepareTeleport() = object : BukkitRunnable() {
        override fun run() {
            val surface = SurfaceMapBuilder[SGConfig.templateWorldName] ?: return

            val bar = gradient("Вы будете телепортированы на поверхность", 0xF7971E, 0xFFD200)

            for (uuid in participants) {
                val player = Bukkit.getPlayer(uuid) ?: continue

                val loc = player.location

                if (
                    surface.isOutsideSurface(
                        loc.blockX,
                        loc.y,
                        loc.blockZ,
                        8.0,
                        8.0
                    )
                ) {
                    tasks.add(
                        LimitedRunnable(
                            {if (!ceremonyStarted && player.isOnline && player.uniqueId in participants) player.sendActionBar(bar)},
                            3
                        ).runTaskTimer(SGPlugin.instance, 0L, 20L)
                    )

                    playItemEffect(player, ItemStack(Material.SKELETON_SKULL), Triple(Sound.BLOCK_ANVIL_FALL, 0.5f, 1.0f))

                    tasks.add(
                        Bukkit.getScheduler().runTaskLater(
                            SGPlugin.instance,
                            Runnable {
                                if (!ceremonyStarted && player.isOnline && player.uniqueId in participants) {
                                    teleportToSurface(
                                        player,
                                        surface,
                                        8,
                                        8,
                                        8
                                    )
                                }
                            },
                            SGConfig.waitBeforeTp * 20L
                        )
                    )
                }
            }

            tasks.add(
                Bukkit.getScheduler().runTaskLater(
                    SGPlugin.instance,
                    Runnable {
                        finishTime = SGConfig.timeUntilFinish

                        val bar = gradient("Время было ограничено", 0xFC466B, 0x3F5EFB)

                        for (uuid in participants) {
                            val player = Bukkit.getPlayer(uuid) ?: continue

                            tasks.add(
                                LimitedRunnable(
                                    {if (!ceremonyStarted && player.isOnline && player.uniqueId in participants) player.sendActionBar(bar)},
                                    3
                                ).runTaskTimer(SGPlugin.instance, 0L, 20L)
                            )

                            playItemEffect(player, ItemStack(Material.CLOCK), Triple(Sound.ENTITY_ENDERMAN_TELEPORT, 0.5f, 1.0f))
                        }

                        tasks.add(taskFinishCountdown().runTaskTimer(SGPlugin.instance, 20L, 20L))
                    },
                    SGConfig.startFinishCountdownAfterTp * 20L
                )
            )
        }
    }

    fun taskFinishCountdown() = object : BukkitRunnable() {
        override fun run() {
            if (finishTime-- <= 0) {
                cancel()

                forceFinish = true

                startCeremonyIfPossible()

                return
            }

            scoreBoardManager.updateAll()
        }
    }

    fun teleportToSurface(
        player: Player,
        surface: SurfaceMap,
        radius: Int = 5,
        below: Int = 3,
        above: Int = 5
    ): Boolean {
        check(Bukkit.isPrimaryThread())
        require(radius >= 0 && below >= 0 && above >= 0)

        val loc = player.location
        val world = player.world

        val allowedMaterials = setOf(
            Material.SHORT_GRASS,
            Material.TALL_GRASS,
            Material.FERN,
            Material.LARGE_FERN
        )

        val verticalOffsets = (-below..above)
            .sortedBy { abs(it) }

        for (r in 0..radius) {
            for (dx in -r..r) {
                for (dz in -r..r) {
                    if (maxOf(abs(dx), abs(dz)) != r) continue

                    val x = loc.blockX + dx
                    val z = loc.blockZ + dz

                    val surfaceY = surface[x, z] ?: continue

                    if (!world.isChunkLoaded(x shr 4, z shr 4)) {
                        continue
                    }

                    for (dy in verticalOffsets) {
                        val y = surfaceY + dy

                        if (y - 1 < world.minHeight) continue
                        if (y + 1 >= world.maxHeight) continue

                        val ground = world.getBlockAt(x, y - 1, z)
                        val feet = world.getBlockAt(x, y, z)
                        val head = world.getBlockAt(x, y + 1, z)

                        if (!ground.type.isOccluding) continue
                        if (ground.type == Material.MAGMA_BLOCK) continue

                        if (!feet.type.isAir &&
                            feet.type !in allowedMaterials) continue

                        if (!head.type.isAir &&
                            head.type !in allowedMaterials) continue

                        val target = Location(
                            world,
                            x + 0.5,
                            y.toDouble(),
                            z + 0.5,
                            loc.yaw,
                            loc.pitch
                        )

                        if (!world.worldBorder.isInside(target)) continue

                        val success = player.teleport(
                            target,
                            PlayerTeleportEvent.TeleportCause.PLUGIN
                        )

                        if (success) {
                            player.velocity = Vector()
                            player.fallDistance = 0f
                        }

                        return success
                    }
                }
            }
        }

        return false
    }

    fun playItemEffect(player: Player, item: ItemStack, audio: Triple<Sound, Float, Float>) {
        item.setData(
            DataComponentTypes.DEATH_PROTECTION, DeathProtection.deathProtection().build()
        )

        val savedItem = Pair(player.inventory.heldItemSlot, player.inventory.getItem(player.inventory.heldItemSlot))

        player.inventory.setItem(savedItem.component1(), item)

        player.stopAllSounds()

        player.sendEntityEffect(EntityEffect.PROTECTED_FROM_DEATH, player)

        player.stopAllSounds()

        tasks.add(Bukkit.getScheduler().runTask(SGPlugin.instance, Runnable {
            if (!ceremonyStarted && player.isOnline && player.uniqueId in participants) {
                player.inventory.setItem(savedItem.component1(), savedItem.component2())

                player.playSound(player.location, audio.component1(), audio.component2(), audio.component3())
            }
        }))
    }

    fun taskEnablePVP() = object : BukkitRunnable() {
        override fun run() {
            val world = Bukkit.getWorld(worldName)!!

            world.setGameRule(GameRules.PVP, true)
            world.setGameRule(GameRules.LOCATOR_BAR, true)

            val bar = gradient("Режим боя включён", 0x00C9FF, 0x00E6A8)

            for (uuid in participants) {
                val player = Bukkit.getPlayer(uuid) ?: continue

                tasks.add(
                    LimitedRunnable(
                        {if (!ceremonyStarted && player.isOnline && player.uniqueId in participants) player.sendActionBar(bar)},
                        3
                    ).runTaskTimer(SGPlugin.instance, 0L, 20L)
                )

                playItemEffect(player, ItemStack(Material.IRON_SWORD), Triple(Sound.ITEM_GOAT_HORN_SOUND_0, 0.75f, 1.0f))
            }

            tasks.add(taskStartBorder().runTaskLater(SGPlugin.instance, SGConfig.timeBetweenPVPandaBorder * 20L))
        }
    }

    fun taskStartBorder() = object : BukkitRunnable() {
        override fun run() {
            val bar = gradient("Границы начинают сужаться", 0xFF3D3D, 0xFF8C00)

            for (uuid in participants) {
                val player = Bukkit.getPlayer(uuid) ?: continue

                tasks.add(
                    LimitedRunnable(
                        {if (!ceremonyStarted && player.isOnline && player.uniqueId in participants) player.sendActionBar(bar)},
                        3
                    ).runTaskTimer(SGPlugin.instance, 0L, 20L)
                )

                playItemEffect(player, ItemStack(Material.BARRIER), Triple(Sound.BLOCK_BEACON_ACTIVATE, 1.0f, 1.0f))
            }

            tasks.add(taskDoBorder().runTask(SGPlugin.instance))
        }
    }

    fun handleDeath(player: Player) {
        participants.remove(player.uniqueId)

        spectators.add(player.uniqueId)

        scoreBoardManager.updateAll()

        diedAt[player.uniqueId] = System.currentTimeMillis()

        check()
    }

    fun setSpectator(player: Player) {
        player.gameMode = GameMode.SPECTATOR
    }

    fun removePlayer(player: Player) {
        participants.remove(player.uniqueId)

        if (!spectators.remove(player.uniqueId) && !ceremonyStarted) {
            leftAtMs[player.uniqueId] = System.currentTimeMillis()
        }

        scoreBoardManager.remove(player)

        check()
    }

    fun check() {
        tasks.add(Bukkit.getScheduler().runTaskLater(SGPlugin.instance, Runnable {
            if (participants.isEmpty()) {
                if (spectators.isEmpty()) {
                    finish()
                } else {
                    startCeremonyIfPossible()
                }
            } else {
                startCeremonyIfPossible()
            }
        }, 20L))
    }

    fun gradient(text: String, start: Int, end: Int): Component {
        val startColor = TextColor.color(start)
        val endColor = TextColor.color(end)

        return text.mapIndexed { index, char ->
            val t = if (text.length <= 1) 0f
            else index.toFloat() / (text.length - 1)

            Component.text(char.toString())
                .color(TextColor.lerp(t, startColor, endColor))
        }.fold(Component.empty()) { acc, component ->
            acc.append(component)
        }
    }

    fun startCeremonyIfPossible() {
        if (ceremonyStarted) return

        if (!forceFinish && participants.size > 1) return

        ceremonyStarted = true
        draw = forceFinish && participants.size > 1

        SGPlugin.instance.logger.info("Начата церемония для $this!")

        finishAllTasks()

        resolvePlaces()

        scoreBoardManager.removeAll()

        val world = Bukkit.getWorld(worldName)!!

        world.worldBorder.changeSize(59_999_968.0, 0L)

        val everyone = (participants + spectators).toMutableSet()

        for ((place, spawn) in SGConfig.ceremonySpawns) {
            if (draw && place == 1) continue

            val loc = Location(world, spawn.x, spawn.y, spawn.z, spawn.yaw, spawn.pitch)

            everyone.toSet().filter { places[it] == place }.forEach {
                val player = Bukkit.getPlayer(it) ?: return@forEach

                player.teleport(loc)

                player.gameMode = GameMode.ADVENTURE

                player.isInvulnerable = true

                player.inventory.clear()

                player.sendMessage(Component.text("Вы на пьедестале! Вы заняли место $place!", NamedTextColor.GREEN))

                everyone.remove(it)
            }
        }

        for (uuid in everyone) {
            val player = Bukkit.getPlayer(uuid) ?: continue

            player.gameMode = GameMode.SPECTATOR

            val spawn = SGConfig.ceremonyOthersSpawn

            val loc = Location(world, spawn.x, spawn.y, spawn.z, spawn.yaw, spawn.pitch)

            player.teleport(loc)

            if (draw && places[uuid] == 1) {
                player.sendMessage(Component.text("Время вышло! Ничья.", NamedTextColor.YELLOW))
            } else {
                player.sendMessage(Component.text("Игра окончена! Ваше место ${places[uuid] ?: originalParticipants.size}",
                    NamedTextColor.GREEN))
            }
        }

        tasks.add(Bukkit.getScheduler().runTaskLater(SGPlugin.instance, Runnable {finish()}, SGConfig.timeFinishAfterCeremony * 20L))
    }

    private fun survivalScore(uuid: UUID): Double {
        val end = diedAt[uuid] ?: leftAtMs[uuid] ?: endedAtMs

        return (end - startedAtMs).coerceAtLeast(0L).toDouble() / (endedAtMs - startedAtMs).coerceAtLeast(1L)
    }

    fun resolvePlaces() {
        endedAtMs = System.currentTimeMillis()

        places = ResultPlacementResolver.resolve(
            originalParticipants.map { uUID ->
                ResultPlacementResolver.Entry(
                    key = uUID,
                    score = survivalScore(uUID),
                    completionStatus = if (uUID in leftAtMs) CompletionStatus.LEFT else CompletionStatus.FINISHED
                )
            }
        )
    }

    fun recordResultIfNeeded() {
        if (GameManager.shutdownFlag || startedAtMs == 0L || resultRecorded) return

        if (!ceremonyStarted) resolvePlaces()

        resultRecorded = true

        val teamByPlayer = originalParticipants.mapIndexed { index, uUID -> uUID to (index + 1) }.toMap()

        val teamResults = originalParticipants.map { uUID ->
            val status = if (uUID in leftAtMs) CompletionStatus.LEFT else CompletionStatus.FINISHED

            val place = places[uUID] ?: originalParticipants.size

            val score = ceil(survivalScore(uUID) * 1000000)
            val tied = draw && place == 1

            TeamResult(
                teamId = teamByPlayer.getValue(uUID),
                placement = if (tied) null else place,
                isWinner = !draw && status == CompletionStatus.FINISHED && place == 1,
                score = if (tied) null else (originalParticipants.size - place + 1).toDouble(),
                metrics = listOf(Metric.int("sg_kills", (kills[uUID] ?: 0).toLong()), Metric.real("sg_score", score)),
                completionStatus = status
            )
        }

        val playerResults = originalParticipants.map { uUID ->
            val place = places[uUID] ?: originalParticipants.size

            PlayerResult(
                playerUuid = uUID,
                playerName = Bukkit.getPlayer(uUID)?.displayName ?: Bukkit.getOfflinePlayer(uUID).name,
                teamId = teamByPlayer.getValue(uUID),
                isWinner = !draw && uUID !in leftAtMs && place == 1,
                joinedAtMs = startedAtMs,
                leftAtMs = leftAtMs[uUID],
                metrics = emptyList()
            )
        }

        val context = if (MiniGamesAPI.isTournamentEnabled()) {
            val event = MiniGamesAPI.config.get(ConfigKeys.TOURNAMENT_EVENT_ID).trim()

            val stage = MiniGamesAPI.config.get(ConfigKeys.TOURNAMENT_STAGE).trim()

            if (event.isNotBlank() && stage.isNotBlank()) MatchContext(event, stage) else null
        } else {
            null
        }

        val result = MatchResult(
            matchId = UUID.randomUUID(),
            modeKey = "sg",
            mapKey = "sg",
            startedAtMs = startedAtMs,
            endedAtMs = endedAtMs,
            context = context,
            teams = teamResults,
            players = playerResults
        )

        val ratingKeys = teamByPlayer.map { it.value to "player:${it.key}" }.toMap()

        MiniGamesAPI.recordMatchResult(result, ratingKeys)
    }

    fun finishAllTasks() {
        for (task in tasks) {
            try {
                task.cancel()
            } catch (_: Exception) {}
        }
    }

    fun finish() {
        finishAllTasks()

        recordResultIfNeeded()

        scoreBoardManager.removeAll()

        GameManager.finish(this)
    }
}