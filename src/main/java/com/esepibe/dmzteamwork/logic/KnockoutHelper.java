package com.esepibe.dmzteamwork.logic;

import com.dragonminez.common.init.MainEffects;
import com.dragonminez.common.network.NetworkHandler;
import com.dragonminez.common.network.S2C.StatsSyncS2C;
import com.dragonminez.common.stats.StatsCapability;
import com.dragonminez.common.stats.StatsData;
import com.dragonminez.common.stats.StatsProvider;
import com.dragonminez.common.stats.character.Cooldowns;
import com.dragonminez.server.util.BabaReviveService;
import com.dragonminez.server.world.worldboss.WorldBossManager;
import com.dragonminez.server.world.worldboss.WorldBossSession;
import com.esepibe.dmzteamwork.config.TeamworkConfig;
import com.mojang.logging.LogUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;

public final class KnockoutHelper {

    private static final Logger LOGGER = LogUtils.getLogger();

    private KnockoutHelper() {}

    public static boolean isPlayerKnockedOut(ServerPlayer player) {
        if (player == null) return false;
        if (WorldBossManager.isKnockedOut(player)) return true;
        if (player.hasEffect(MainEffects.KNOCKOUT.get())) return true;
        StatsData data = StatsProvider.get(StatsCapability.INSTANCE, player).orElse(null);
        if (data == null) return false;
        if (data.getStatus() != null && data.getStatus().isKnockedDown()) return true;
        return BabaReviveService.isKnockedOut(data);
    }

    public static void reviveFromKnockout(ServerPlayer rescuer, ServerPlayer target) {
        if (target == null) return;
        StatsData data = StatsProvider.get(StatsCapability.INSTANCE, target).orElse(null);

        // 1. Handle World Boss Raid KO cleanly using exact WorldBossSession.revive(level, target, participant, consumeLife)
        try {
            if (WorldBossManager.isKnockedOut(target)) {
                WorldBossSession session = WorldBossManager.activeFor(target);
                if (session != null && target.level() instanceof ServerLevel sl) {
                    boolean consumeLife = TeamworkConfig.SENZU_KO_CONSUME_WORLDBOSS_LIFE.get();
                    reviveInWorldBossSession(session, sl, target, consumeLife);
                }
            }
        } catch (Throwable t) {
            LOGGER.warn("[dmz_teamwork] WorldBossSession revive fallback: {}", t.getMessage());
        }

        // 2. Clear standard DMZ knockout state & effect
        if (data != null) {
            try {
                Method m = BabaReviveService.class.getDeclaredMethod("clearKnockout", ServerPlayer.class, StatsData.class);
                m.setAccessible(true);
                m.invoke(null, target, data);
            } catch (Throwable ignored) {
            }
            if (data.getStatus() != null) {
                data.getStatus().setKnockedDown(false);
            }
            if (data.getCooldowns() != null) {
                try {
                    data.getCooldowns().removeCooldown(Cooldowns.KNOCKDOWN_DURATION);
                } catch (Throwable ignored) {
                }
            }
            NetworkHandler.sendToTrackingEntityAndSelf(new StatsSyncS2C(target), target);
        }
        if (target.hasEffect(MainEffects.KNOCKOUT.get())) {
            target.removeEffect(MainEffects.KNOCKOUT.get());
        }

        // 3. Release carry state if someone was carrying them
        TeamworkCarryManager.stopCarryForCarried(target, false);
    }

    private static void reviveInWorldBossSession(WorldBossSession session, ServerLevel level, ServerPlayer target, boolean consumeLife) throws Exception {
        UUID targetId = target.getUUID();

        // Cancel any active reviveProgress and casts targeting this player
        Field progressField = WorldBossSession.class.getDeclaredField("reviveProgress");
        progressField.setAccessible(true);
        if (progressField.get(session) instanceof Map<?, ?> progressMap) {
            progressMap.remove(targetId);
        }

        Field castsField = WorldBossSession.class.getDeclaredField("casts");
        castsField.setAccessible(true);
        if (castsField.get(session) instanceof Map<?, ?> castsMap && !castsMap.isEmpty()) {
            Field castTargetField = null;
            Field castCasterField = null;
            Method interruptMethod = WorldBossSession.class.getDeclaredMethod("interruptCast", ServerPlayer.class, boolean.class);
            interruptMethod.setAccessible(true);
            for (Object castObj : new ArrayList<>(castsMap.values())) {
                if (castTargetField == null) {
                    castTargetField = castObj.getClass().getDeclaredField("target");
                    castTargetField.setAccessible(true);
                    castCasterField = castObj.getClass().getDeclaredField("caster");
                    castCasterField.setAccessible(true);
                }
                if (targetId.equals(castTargetField.get(castObj))) {
                    UUID casterId = (UUID) castCasterField.get(castObj);
                    ServerPlayer caster = level.getServer().getPlayerList().getPlayer(casterId);
                    if (caster != null) {
                        interruptMethod.invoke(session, caster, false);
                    } else {
                        castsMap.remove(casterId);
                    }
                }
            }
        }

        // Invoke WorldBossSession.revive(ServerLevel, ServerPlayer target, Participant, boolean consumeLife)
        Field participantsField = WorldBossSession.class.getDeclaredField("participants");
        participantsField.setAccessible(true);
        if (participantsField.get(session) instanceof Map<?, ?> participantsMap) {
            Object participant = participantsMap.get(targetId);
            if (participant != null) {
                Method reviveMethod = WorldBossSession.class.getDeclaredMethod(
                        "revive",
                        ServerLevel.class,
                        ServerPlayer.class,
                        participant.getClass(),
                        boolean.class
                );
                reviveMethod.setAccessible(true);
                reviveMethod.invoke(session, level, target, participant, consumeLife);
            }
        }
    }
}
