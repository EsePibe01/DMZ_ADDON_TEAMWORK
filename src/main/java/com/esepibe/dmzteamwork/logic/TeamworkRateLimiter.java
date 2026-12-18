package com.esepibe.dmzteamwork.logic;

import net.minecraft.server.level.ServerPlayer;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class TeamworkRateLimiter {
    private static final Map<String, Long> LAST_ACTION_TICK = new ConcurrentHashMap<>();

    private TeamworkRateLimiter() {}

    public static boolean allow(ServerPlayer player, String actionKey, int minIntervalTicks) {
        if (player == null || player.getServer() == null) return false;
        long now = player.getServer().getTickCount();
        String key = player.getUUID() + ":" + actionKey;
        Long prev = LAST_ACTION_TICK.get(key);
        if (prev != null && now - prev < minIntervalTicks) {
            return false;
        }
        LAST_ACTION_TICK.put(key, now);
        return true;
    }

    public static void clearPlayer(UUID playerId) {
        if (playerId == null) return;
        String prefix = playerId + ":";
        LAST_ACTION_TICK.keySet().removeIf(k -> k.startsWith(prefix));
    }

    public static void clearAll() {
        LAST_ACTION_TICK.clear();
    }
}
