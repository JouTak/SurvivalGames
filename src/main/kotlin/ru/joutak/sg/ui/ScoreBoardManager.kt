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

        if (game.shrinkState.component1() && !game.shrinkState.component3()) {
            objective.getScore(" ".repeat(12)).score = i--

            val text = if (game.shrinkState.component2()) {
                Component.text("|", NamedTextColor.GRAY)
                    .append(
                        Component.text(" Границы сужаются: ", NamedTextColor.WHITE)
                            .append(
                                Component.text(formatTime(game.shrinkSeconds.coerceAtLeast(0)), NamedTextColor.GRAY)
                            )
                    )
            } else {
                Component.text("|", NamedTextColor.GRAY)
                    .append(
                        Component.text(" Границы приостановились: ", NamedTextColor.WHITE)
                            .append(
                                Component.text(formatTime(game.shrinkSeconds.coerceAtLeast(0)), NamedTextColor.GRAY)
                            )
                    )
            }

            val remainingShrinkScore = objective.getScore("remainingShrinkScore")

            remainingShrinkScore.score = i--

            remainingShrinkScore.customName(text)
        }

        if (game.finishTime != -1) {
            objective.getScore(" ".repeat(14)).score = i--

            val remainingFinishScore = objective.getScore("remainingFinishScore")

            remainingFinishScore.score = i--

            remainingFinishScore.customName(
                Component.text("|", NamedTextColor.GRAY)
                    .append(
                        Component.text(" До конца: ", NamedTextColor.WHITE)
                            .append(
                                Component.text(formatTime(game.finishTime.coerceAtLeast(0)), NamedTextColor.GRAY)
                            )
                    )
            )
        }
    }

    fun formatTime(seconds: Int): String {
        val minutes = seconds / 60

        val remainder = seconds - minutes * 60

        val minutesText = if (minutes < 10) {
            "0$minutes"
        } else {
            "$minutes"
        }

        val secondsText = if (remainder < 10) {
            "0$remainder"
        } else {
            "$remainder"
        }

        return "$minutesText:$secondsText"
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