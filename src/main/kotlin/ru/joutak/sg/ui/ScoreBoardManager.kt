package ru.joutak.sg.ui

import io.papermc.paper.scoreboard.numbers.NumberFormat
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.scoreboard.Criteria
import org.bukkit.scoreboard.DisplaySlot
import org.bukkit.scoreboard.Scoreboard
import ru.joutak.sg.game.Game
import java.util.UUID

class ScoreBoardManager(val game: Game) {

    val scoreboards = mutableMapOf<UUID, Scoreboard>()

    fun add(player: Player) {
        val scoreboard = Bukkit.getScoreboardManager().newScoreboard

        val objective = scoreboard.registerNewObjective(
            "sidebar",
            Criteria.DUMMY,
            Component.text(
                "Survival Games",
                NamedTextColor.RED
            )
        )

        objective.displaySlot = DisplaySlot.SIDEBAR

        objective.numberFormat(NumberFormat.blank())

        scoreboards[player.uniqueId] = scoreboard

        player.scoreboard = scoreboard

        update(player)
    }

    fun update(player: Player) {
        val scoreboard = scoreboards[player.uniqueId] ?: return

        val objective = scoreboard.getObjective(DisplaySlot.SIDEBAR) ?: return

        scoreboard.entries.forEach {
            scoreboard.resetScores(it)
        }

        var i = 15

        objective.getScore(" ".repeat(8)).score = i--

        val remainingPlayersScore = objective.getScore("remainingPlayersScore")

        remainingPlayersScore.score = i--

        remainingPlayersScore.customName(
            Component.text("|", NamedTextColor.RED)
                .append(
                    Component.text(" Осталось игроков: ", NamedTextColor.WHITE)
                        .append(
                            Component.text(game.participants.size, NamedTextColor.RED)
                        )
                )
        )
    }

    fun updateAll() {
        scoreboards.keys.mapNotNull { Bukkit.getPlayer(it) }.forEach { update(it) }
    }

    fun remove(player: Player) {
        scoreboards.remove(player.uniqueId)

        player.scoreboard = Bukkit.getScoreboardManager().mainScoreboard
    }

    fun removeAll() {
        scoreboards.keys.mapNotNull { Bukkit.getPlayer(it) }.forEach { remove(it) }
    }
}