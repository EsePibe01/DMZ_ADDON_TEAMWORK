package com.esepibe.dmzteamwork.command;

import com.esepibe.dmzteamwork.logic.KiHealManager;
import com.esepibe.dmzteamwork.logic.TeamworkSessionStats;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public final class TeamworkCommands {
    private TeamworkCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("dmzteamwork")
                .then(Commands.literal("status")
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            player.sendSystemMessage(KiHealManager.buildStatusSummary(player));
                            return 1;
                        }))
                .then(Commands.literal("stats")
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            for (Component line : TeamworkSessionStats.buildStatsReport(player)) {
                                player.sendSystemMessage(line);
                            }
                            return 1;
                        }))
        );
    }
}
