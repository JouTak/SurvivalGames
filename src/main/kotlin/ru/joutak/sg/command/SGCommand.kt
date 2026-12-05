package ru.joutak.sg.command

import com.mojang.brigadier.Command
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.tree.LiteralCommandNode
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.entity.Player
import ru.joutak.sg.config.SGConfig
import ru.joutak.sg.world.SpawnPoint

object SGCommand {
    fun create(): LiteralCommandNode<CommandSourceStack> = Commands.literal("sg")
        .requires { it.sender is Player && (it.sender.isOp || it.sender.hasPermission("sg.admin")) }
        .then(
            Commands.literal("spawn")
                .then(
                    Commands.literal("add")
                        .then(
                            Commands.argument("name", StringArgumentType.word())
                                .executes { context ->
                                    val name = StringArgumentType.getString(context, "name")

                                    val player = context.source.sender as? Player ?: return@executes -1

                                    if (name in SGConfig.spawns.keys) {
                                        player.sendMessage(Component.text("Точка с таким названием уже существует...",
                                            NamedTextColor.RED))

                                        return@executes -2
                                    }

                                    val loc = player.location

                                    SGConfig.spawns[name] = SpawnPoint(loc.x, loc.y, loc.z, loc.yaw, loc.pitch)

                                    SGConfig.saveSpawns()

                                    player.sendMessage(Component.text("Точка успешно добавлена. Название: $name",
                                        NamedTextColor.GREEN))

                                    Command.SINGLE_SUCCESS
                                }
                        )
                )
        )
        .build()
}