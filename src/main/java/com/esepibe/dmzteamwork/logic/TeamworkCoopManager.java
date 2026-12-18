package com.esepibe.dmzteamwork.logic;

import com.dragonminez.common.init.MainParticles;
import com.dragonminez.common.init.MainSounds;
import com.dragonminez.common.network.NetworkHandler;
import com.dragonminez.common.network.S2C.StatsSyncS2C;
import com.dragonminez.common.quest.PartyManager;
import com.dragonminez.server.world.worldboss.WorldBossManager;
import com.dragonminez.common.stats.StatsCapability;
import com.dragonminez.common.stats.StatsData;
import com.dragonminez.common.stats.StatsProvider;
import com.esepibe.dmzteamwork.config.TeamworkConfig;
import com.esepibe.dmzteamwork.event.TeamworkDmzEvents;
import com.esepibe.dmzteamwork.network.CombatPingC2S;
import com.esepibe.dmzteamwork.network.CombatPingS2C;
import com.esepibe.dmzteamwork.network.TeamworkNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class TeamworkCoopManager {

    private static final class ActiveDash {
        final UUID targetUuid;
        int remainingTicks;

        ActiveDash(UUID targetUuid, int remainingTicks) {
            this.targetUuid = targetUuid;
            this.remainingTicks = remainingTicks;
        }
    }

    private static final Map<UUID, Long> LAST_PING_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_DASH_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, ActiveDash> ACTIVE_DASHES = new ConcurrentHashMap<>();

    private TeamworkCoopManager() {}

    public static void clearPlayer(UUID playerId) {
        if (playerId != null) {
            ACTIVE_DASHES.remove(playerId);
        }
    }

    public static void clearAll() {
        LAST_PING_TICK.clear();
        LAST_DASH_TICK.clear();
        ACTIVE_DASHES.clear();
    }

    public static void purgeExpired(long nowTick) {
        LAST_PING_TICK.values().removeIf(t -> nowTick - t > 600L);
        LAST_DASH_TICK.values().removeIf(t -> nowTick - t > 800L);
    }

    public static void tickServer(MinecraftServer server) {
        if (server == null || ACTIVE_DASHES.isEmpty()) return;
        Iterator<Map.Entry<UUID, ActiveDash>> it = ACTIVE_DASHES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, ActiveDash> entry = it.next();
            ServerPlayer rescuer = server.getPlayerList().getPlayer(entry.getKey());
            ActiveDash dash = entry.getValue();
            if (rescuer == null || !rescuer.isAlive() || rescuer.isSpectator() || !(rescuer.level() instanceof ServerLevel sl)) {
                it.remove();
                continue;
            }
            dash.remainingTicks--;
            rescuer.fallDistance = 0.0f;

            if (dash.remainingTicks % 2 == 0) {
                int rgb = BarrierColorHelper.resolveBarrierColorRgb(rescuer);
                DustParticleOptions dust = new DustParticleOptions(new Vector3f(
                        ((rgb >> 16) & 0xFF) / 255.0f,
                        ((rgb >> 8) & 0xFF) / 255.0f,
                        (rgb & 0xFF) / 255.0f
                ), 0.85f);
                sl.sendParticles(dust, rescuer.getX(), rescuer.getY() + 0.9, rescuer.getZ(), 4, 0.25, 0.30, 0.25, 0.02);
            }

            ServerPlayer target = server.getPlayerList().getPlayer(dash.targetUuid);
            if (target != null && target.level() == sl && rescuer.distanceToSqr(target) <= 6.76) {
                Vec3 vel = rescuer.getDeltaMovement();
                rescuer.setDeltaMovement(vel.x * 0.22, Math.max(-0.15, vel.y * 0.30), vel.z * 0.22);
                rescuer.hurtMarked = true;
                it.remove();
                continue;
            }

            if (dash.remainingTicks <= 0 || rescuer.horizontalCollision) {
                it.remove();
            }
        }
    }

    public static void handleCombatPing(ServerPlayer sender, byte pingType) {
        if (!TeamworkConfig.ENABLE_COMBAT_PINGS.get()) return;
        if (sender == null || sender.isSpectator() || !sender.isAlive() || sender.isDeadOrDying()) return;
        if (pingType < CombatPingC2S.PING_SENZU || pingType > CombatPingC2S.PING_HURT) return;
        if (!(sender.level() instanceof ServerLevel sl) || sl.getServer() == null) return;

        if (pingType == CombatPingC2S.PING_KO && !KnockoutHelper.isPlayerKnockedOut(sender)) {
            return;
        }

        long now = sl.getServer().getTickCount();
        int cd = TeamworkConfig.COMBAT_PING_COOLDOWN_TICKS.get();
        long last = LAST_PING_TICK.getOrDefault(sender.getUUID(), -99999L);
        if (now - last < cd) {
            float rem = (cd - (now - last)) / 20.0f;
            sender.displayClientMessage(
                    Component.translatable("message.dmz_teamwork.ping_cooldown", String.format(Locale.ROOT, "%.1f", rem))
                            .withStyle(ChatFormatting.YELLOW),
                    true
            );
            return;
        }
        LAST_PING_TICK.put(sender.getUUID(), now);

        boolean inParty = PartyManager.isInParty(sender);
        String msgKey;
        ChatFormatting col;
        float pitch;
        if (pingType == CombatPingC2S.PING_SENZU) {
            msgKey = "message.dmz_teamwork.ping_need_senzu";
            col = ChatFormatting.GREEN;
            pitch = 1.32f;
        } else if (pingType == CombatPingC2S.PING_KO) {
            msgKey = "message.dmz_teamwork.ping_help_ko";
            col = ChatFormatting.RED;
            pitch = 0.85f;
        } else {
            msgKey = "message.dmz_teamwork.ping_im_hurt";
            col = ChatFormatting.GOLD;
            pitch = 1.12f;
        }

        int notified = 0;
        for (ServerPlayer ally : sl.getServer().getPlayerList().getPlayers()) {
            if (ally == sender || ally.isSpectator() || ally.level() != sl) continue;
            boolean eligible = (inParty && PartyManager.areInSameParty(sender, ally))
                    || WorldBossManager.areTruceAllies(sender.getUUID(), ally.getUUID(), sl.getGameTime())
                    || (!inParty && sender.distanceToSqr(ally) <= 48.0 * 48.0);
            if (!eligible) continue;

            int dist = (int) Math.round(ally.distanceTo(sender));
            ally.displayClientMessage(
                    Component.translatable(msgKey, sender.getDisplayName(), String.valueOf(dist)).withStyle(col, ChatFormatting.BOLD),
                    true
            );
            ally.playNotifySound(SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, TeamworkDmzEvents.soundVol(0.36f), pitch);
            TeamworkNetwork.sendToPlayer(ally, new CombatPingS2C(sender.getId(), pingType, 80));
            notified++;
        }

        sender.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, TeamworkDmzEvents.soundVol(0.28f), pitch);
        if (notified > 0) {
            sender.displayClientMessage(Component.translatable("message.dmz_teamwork.ping_sent").withStyle(col), true);
        } else {
            sender.displayClientMessage(Component.translatable("message.dmz_teamwork.ping_no_allies").withStyle(ChatFormatting.GRAY), true);
        }
    }

    public static void handleRescueDash(ServerPlayer rescuer) {
        if (!TeamworkConfig.ENABLE_RESCUE_KI_DASH.get()) return;
        if (rescuer == null || rescuer.isSpectator() || !rescuer.isAlive() || rescuer.isDeadOrDying()) return;
        if (KnockoutHelper.isPlayerKnockedOut(rescuer)) return;
        if (TeamworkCarryManager.isCarrying(rescuer.getUUID()) || TeamworkCarryManager.isBeingCarried(rescuer.getUUID())) return;
        if (!(rescuer.level() instanceof ServerLevel sl) || sl.getServer() == null) return;

        StatsData data = StatsProvider.get(StatsCapability.INSTANCE, rescuer).orElse(null);
        if (data == null || data.getResources() == null) return;
        if (data.getStatus() != null && (data.getStatus().isStunned() || data.getStatus().isBlocking())) return;

        long now = sl.getServer().getTickCount();
        int cd = TeamworkConfig.RESCUE_DASH_COOLDOWN_TICKS.get();
        long last = LAST_DASH_TICK.getOrDefault(rescuer.getUUID(), -99999L);
        if (now - last < cd) {
            float rem = (cd - (now - last)) / 20.0f;
            rescuer.displayClientMessage(
                    Component.translatable("message.dmz_teamwork.rescue_dash_cooldown", String.format(Locale.ROOT, "%.1f", rem))
                            .withStyle(ChatFormatting.YELLOW),
                    true
            );
            return;
        }

        Vec3 eye = rescuer.getEyePosition();
        Vec3 look = rescuer.getLookAngle().normalize();
        AABB box = rescuer.getBoundingBox().inflate(28.0);
        List<ServerPlayer> candidates = sl.getEntitiesOfClass(ServerPlayer.class, box,
                p -> p != rescuer && p.isAlive() && !p.isSpectator()
                        && KnockoutHelper.isPlayerKnockedOut(p)
                        && !TeamworkCarryManager.isBeingCarried(p.getUUID())
                        && (PartyManager.areInSameParty(rescuer, p) || WorldBossManager.areTruceAllies(rescuer.getUUID(), p.getUUID(), sl.getGameTime()) || TeamworkConfig.ALLOW_CARRY_NON_PARTY.get()));

        ServerPlayer bestTarget = null;
        double bestScore = -1.0;
        for (ServerPlayer cand : candidates) {
            Vec3 to = cand.position().add(0.0, 0.5, 0.0).subtract(eye);
            double dist = to.length();
            if (dist < 6.0 || dist > 28.0) continue;
            double dot = look.dot(to.normalize());
            if (dot < 0.72) continue;
            double score = dot * 2.0 + (PartyManager.areInSameParty(rescuer, cand) ? 1.0 : 0.0) - (dist / 28.0) * 0.4;
            if (score > bestScore) {
                bestScore = score;
                bestTarget = cand;
            }
        }

        if (bestTarget == null) {
            rescuer.displayClientMessage(Component.translatable("message.dmz_teamwork.rescue_dash_no_target").withStyle(ChatFormatting.GRAY), true);
            return;
        }

        float kiCost = Math.max(25.0f, data.getMaxEnergy() * 0.15f);
        float stmCost = data.getMaxStamina() * 0.10f;
        if (data.getResources().getCurrentEnergy() < kiCost) {
            rescuer.displayClientMessage(Component.translatable("message.dmz_teamwork.ki_heal_no_ki").withStyle(ChatFormatting.RED), true);
            return;
        }
        if (stmCost > 0.0f && data.getResources().getCurrentStamina() < stmCost) {
            rescuer.displayClientMessage(Component.translatable("message.dmz_teamwork.ki_heal_no_stamina").withStyle(ChatFormatting.RED), true);
            return;
        }

        data.getResources().removeEnergy(kiCost);
        if (stmCost > 0.0f) {
            data.getResources().removeStamina(stmCost);
        }
        NetworkHandler.sendToTrackingEntityAndSelf(new StatsSyncS2C(rescuer), rescuer);
        LAST_DASH_TICK.put(rescuer.getUUID(), now);

        Vec3 delta = bestTarget.position().add(0.0, 0.55, 0.0).subtract(rescuer.position());
        double dist = Math.max(1.0, delta.length());
        Vec3 dir = delta.scale(1.0 / dist);
        double speed = Math.min(2.15, 0.95 + dist * 0.055);
        rescuer.setDeltaMovement(dir.x * speed, Math.max(0.22, dir.y * speed + 0.16), dir.z * speed);
        rescuer.fallDistance = 0.0f;
        rescuer.hurtMarked = true;

        ACTIVE_DASHES.put(rescuer.getUUID(), new ActiveDash(bestTarget.getUUID(), 16));

        if (MainSounds.AURA_START.get() != null) {
            sl.playSound(null, rescuer.getX(), rescuer.getY() + 0.8, rescuer.getZ(), MainSounds.AURA_START.get(), SoundSource.PLAYERS, TeamworkDmzEvents.soundVol(0.45f), 1.45f);
        }
        if (MainSounds.KI_DISK_FIRE.get() != null) {
            sl.playSound(null, rescuer.getX(), rescuer.getY() + 0.8, rescuer.getZ(), MainSounds.KI_DISK_FIRE.get(), SoundSource.PLAYERS, TeamworkDmzEvents.soundVol(0.30f), 1.35f);
        }
        int rgb = BarrierColorHelper.resolveBarrierColorRgb(rescuer);
        DustParticleOptions dust = new DustParticleOptions(new Vector3f(
                ((rgb >> 16) & 0xFF) / 255.0f,
                ((rgb >> 8) & 0xFF) / 255.0f,
                (rgb & 0xFF) / 255.0f
        ), 1.0f);
        sl.sendParticles(dust, rescuer.getX(), rescuer.getY() + 0.9, rescuer.getZ(), 14, 0.35, 0.45, 0.35, 0.06);
        if (MainParticles.KI_TRAIL.get() != null) {
            sl.sendParticles(MainParticles.KI_TRAIL.get(), rescuer.getX(), rescuer.getY() + 0.9, rescuer.getZ(), 5, 0.30, 0.35, 0.30, 0.04);
        }

        rescuer.displayClientMessage(
                Component.translatable("message.dmz_teamwork.rescue_dash_go", bestTarget.getDisplayName()).withStyle(ChatFormatting.AQUA),
                true
        );
    }
}
