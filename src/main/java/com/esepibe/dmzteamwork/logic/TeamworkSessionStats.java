package com.esepibe.dmzteamwork.logic;

import com.dragonminez.common.quest.PartyManager;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class TeamworkSessionStats {

    public static final class Entry {
        public String name = "";
        public int carries = 0;
        public int revives = 0;
        public int catches = 0;
        public int kiHeals = 0;
        public int combos = 0;

        public int total() {
            return carries + revives + catches + kiHeals + combos;
        }
    }

    private static final Map<UUID, Entry> STATS = new ConcurrentHashMap<>();

    private TeamworkSessionStats() {}

    private static Entry get(ServerPlayer player) {
        Entry e = STATS.computeIfAbsent(player.getUUID(), k -> new Entry());
        e.name = player.getGameProfile().getName();
        return e;
    }

    public static void recordCarry(ServerPlayer player) {
        if (player != null) get(player).carries++;
    }

    public static void recordRevive(ServerPlayer player) {
        if (player != null) get(player).revives++;
    }

    public static void recordCatch(ServerPlayer player) {
        if (player != null) get(player).catches++;
    }

    public static void recordKiHeal(ServerPlayer player) {
        if (player != null) get(player).kiHeals++;
    }

    public static void recordCombo(ServerPlayer player) {
        if (player != null) get(player).combos++;
    }

    public static void clearAll() {
        STATS.clear();
    }

    public static List<Component> buildStatsReport(ServerPlayer requester) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("message.dmz_teamwork.stats_header").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));

        List<ServerPlayer> targets = PartyManager.isInParty(requester)
                ? PartyManager.getAllPartyMembers(requester)
                : List.of(requester);

        List<Entry> rows = new ArrayList<>();
        for (ServerPlayer member : targets) {
            Entry e = STATS.get(member.getUUID());
            if (e == null) {
                Entry empty = new Entry();
                empty.name = member.getGameProfile().getName();
                rows.add(empty);
            } else {
                e.name = member.getGameProfile().getName();
                rows.add(e);
            }
        }

        rows.sort(Comparator.comparingInt(Entry::total).reversed());
        boolean anyActivity = false;
        for (Entry row : rows) {
            if (row.total() > 0) anyActivity = true;
            MutableComponent line = Component.translatable(
                    "message.dmz_teamwork.stats_row",
                    row.name,
                    String.valueOf(row.carries),
                    String.valueOf(row.revives),
                    String.valueOf(row.catches),
                    String.valueOf(row.kiHeals),
                    String.valueOf(row.combos)
            ).withStyle(row.total() > 0 ? ChatFormatting.AQUA : ChatFormatting.GRAY);
            lines.add(line);
        }

        if (!anyActivity) {
            lines.add(Component.translatable("message.dmz_teamwork.stats_empty").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        }
        return lines;
    }
}
