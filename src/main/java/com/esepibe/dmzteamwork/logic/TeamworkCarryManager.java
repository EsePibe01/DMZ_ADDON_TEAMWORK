package com.esepibe.dmzteamwork.logic;

import com.dragonminez.common.init.MainParticles;
import com.dragonminez.common.init.MainSounds;
import com.dragonminez.common.quest.PartyManager;
import com.dragonminez.server.world.worldboss.WorldBossContribution;
import com.dragonminez.server.world.worldboss.WorldBossManager;
import com.dragonminez.server.world.worldboss.WorldBossSession;
import com.dragonminez.common.stats.StatsCapability;
import com.dragonminez.common.stats.StatsData;
import com.dragonminez.common.stats.StatsProvider;
import com.dragonminez.common.stats.character.Cooldowns;
import com.esepibe.dmzteamwork.config.TeamworkConfig;
import com.esepibe.dmzteamwork.event.TeamworkDmzEvents;
import com.esepibe.dmzteamwork.network.CarrySyncS2C;
import com.esepibe.dmzteamwork.network.TeamworkActionAnimS2C;
import com.esepibe.dmzteamwork.network.TeamworkNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.core.particles.DustParticleOptions;
import org.joml.Vector3f;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.AABB;

import java.lang.reflect.Field;
import net.minecraft.world.entity.RelativeMovement;

import java.util.EnumSet;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class TeamworkCarryManager {

    private static final Map<UUID, UUID> CARRIER_TO_CARRIED = new ConcurrentHashMap<>();
    private static final Map<UUID, UUID> CARRIED_TO_CARRIER = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> CARRY_START_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Boolean> LAST_SHIFT_STATE = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_AIR_SHIFT_TAP_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> CARRIER_AIR_TICKS = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_CARRY_START_TICK = new ConcurrentHashMap<>();

    private static Field aboveGroundTicksField;
    private static boolean aboveGroundFieldChecked = false;

    private TeamworkCarryManager() {}

    public static boolean isCarrying(UUID carrierId) {
        return carrierId != null && CARRIER_TO_CARRIED.containsKey(carrierId);
    }

    public static boolean isBeingCarried(UUID carriedId) {
        return carriedId != null && CARRIED_TO_CARRIER.containsKey(carriedId);
    }

    public static boolean isCarryPair(UUID a, UUID b) {
        if (a == null || b == null) return false;
        return b.equals(CARRIER_TO_CARRIED.get(a)) || a.equals(CARRIER_TO_CARRIED.get(b));
    }

    private static boolean isDmzFlying(ServerPlayer player) {
        if (player.getAbilities().flying || player.isFallFlying()) return true;
        if (!player.onGround()) {
            StatsData data = StatsProvider.get(StatsCapability.INSTANCE, player).orElse(null);
            if (data != null && data.getSkills() != null && data.getSkills().isSkillActive("fly")) {
                return true;
            }
        }
        return false;
    }

    public static void handleCarrierHurt(ServerPlayer carrier, float finalAmount) {
        if (carrier == null || finalAmount <= 0.0f) return;
        if (!TeamworkConfig.CANCEL_CARRY_ON_HIT.get()) return;
        if (!isCarrying(carrier.getUUID())) return;
        stopCarryForCarrier(carrier, true);
    }

    public static boolean isCarrierInCombat(StatsData cData) {
        if (cData == null || cData.getCooldowns() == null) return false;
        try {
            return cData.getCooldowns().hasCooldown(Cooldowns.COMBAT);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void clearAll() {
        CARRIER_TO_CARRIED.clear();
        CARRIED_TO_CARRIER.clear();
        CARRY_START_TICK.clear();
        LAST_SHIFT_STATE.clear();
        LAST_AIR_SHIFT_TAP_TICK.clear();
        CARRIER_AIR_TICKS.clear();
        LAST_CARRY_START_TICK.clear();
    }

    public static void syncAllActiveTo(ServerPlayer viewer) {
        if (viewer == null || viewer.getServer() == null || CARRIER_TO_CARRIED.isEmpty()) return;
        for (Map.Entry<UUID, UUID> e : CARRIER_TO_CARRIED.entrySet()) {
            ServerPlayer carrier = viewer.getServer().getPlayerList().getPlayer(e.getKey());
            ServerPlayer carried = viewer.getServer().getPlayerList().getPlayer(e.getValue());
            if (carrier != null && carried != null && carrier.level() == viewer.level()) {
                TeamworkNetwork.sendToPlayer(viewer, new CarrySyncS2C(carrier.getId(), carried.getId(), true));
            }
        }
    }

    public static void syncPairOnStartTracking(ServerPlayer tracked, ServerPlayer viewer) {
        if (tracked == null || viewer == null || viewer.getServer() == null) return;
        UUID carriedId = CARRIER_TO_CARRIED.get(tracked.getUUID());
        if (carriedId != null) {
            ServerPlayer carried = viewer.getServer().getPlayerList().getPlayer(carriedId);
            if (carried != null) {
                TeamworkNetwork.sendToPlayer(viewer, new CarrySyncS2C(tracked.getId(), carried.getId(), true));
            }
            return;
        }
        UUID carrierId = CARRIED_TO_CARRIER.get(tracked.getUUID());
        if (carrierId != null) {
            ServerPlayer carrier = viewer.getServer().getPlayerList().getPlayer(carrierId);
            if (carrier != null) {
                TeamworkNetwork.sendToPlayer(viewer, new CarrySyncS2C(carrier.getId(), tracked.getId(), true));
            }
        }
    }

    public static void handleCarryToggleRequest(ServerPlayer requester) {
        if (!TeamworkConfig.ENABLE_KO_CARRY.get()) return;
        if (requester == null || requester.isSpectator() || !requester.isAlive() || requester.isDeadOrDying()) return;

        // If already carrying an ally, set them down cleanly
        if (isCarrying(requester.getUUID())) {
            stopCarryForCarrier(requester, true);
            return;
        }

        if (KnockoutHelper.isPlayerKnockedOut(requester) || isBeingCarried(requester.getUUID())) return;
        if (!(requester.level() instanceof ServerLevel sl)) return;

        AABB box = requester.getBoundingBox().inflate(4.5);
        java.util.List<ServerPlayer> nearbyKo = sl.getEntitiesOfClass(ServerPlayer.class, box,
                p -> p != requester && p.isAlive() && !p.isSpectator()
                        && KnockoutHelper.isPlayerKnockedOut(p)
                        && !isBeingCarried(p.getUUID())
                        && (PartyManager.areInSameParty(requester, p) || WorldBossManager.areTruceAllies(requester.getUUID(), p.getUUID(), sl.getGameTime()) || TeamworkConfig.ALLOW_CARRY_NON_PARTY.get()));
        if (nearbyKo.isEmpty()) return;

        ServerPlayer best = null;
        double bestDistSq = 20.25;
        for (ServerPlayer cand : nearbyKo) {
            double dSq = requester.distanceToSqr(cand);
            if (dSq <= bestDistSq) {
                bestDistSq = dSq;
                best = cand;
            }
        }
        if (best != null) {
            tryStartCarry(requester, best);
        }
    }

    public static boolean tryStartCarry(ServerPlayer carrier, ServerPlayer target) {
        if (!TeamworkConfig.ENABLE_KO_CARRY.get()) return false;
        if (carrier == null || target == null || carrier == target) return false;
        if (carrier.isSpectator() || target.isSpectator() || !carrier.isAlive() || !target.isAlive() || carrier.isDeadOrDying() || target.isDeadOrDying() || carrier.isPassenger()) return false;
        if (carrier.level() != target.level() || carrier.distanceToSqr(target) > 20.25) return false;
        if (isCarrying(carrier.getUUID()) || isBeingCarried(carrier.getUUID())) return false;
        if (isCarrying(target.getUUID()) || isBeingCarried(target.getUUID())) return false;
        if (KnockoutHelper.isPlayerKnockedOut(carrier)) return false;
        if (!KnockoutHelper.isPlayerKnockedOut(target)) return false;

        if (!TeamworkConfig.ALLOW_CARRY_NON_PARTY.get() && !PartyManager.areInSameParty(carrier, target) && !WorldBossManager.areTruceAllies(carrier.getUUID(), target.getUUID(), carrier.level().getGameTime())) {
            return false;
        }

        StatsData carrierData = StatsProvider.get(StatsCapability.INSTANCE, carrier).orElse(null);
        if (carrierData != null && carrierData.getStatus() != null) {
            if (carrierData.getStatus().isStunned() || carrierData.getStatus().isFused()) {
                return false;
            }
        }

        long nowTick = carrier.getServer() != null ? carrier.getServer().getTickCount() : 0L;
        long lastStart = LAST_CARRY_START_TICK.getOrDefault(carrier.getUUID(), -99999L);
        if (nowTick - lastStart < 15L) {
            return false;
        }
        CARRIER_TO_CARRIED.put(carrier.getUUID(), target.getUUID());
        CARRIED_TO_CARRIER.put(target.getUUID(), carrier.getUUID());
        LAST_CARRY_START_TICK.put(carrier.getUUID(), nowTick);
        CARRY_START_TICK.put(carrier.getUUID(), nowTick);
        TeamworkSessionStats.recordCarry(carrier);
        if (TeamworkConfig.ENABLE_WORLDBOSS_SUPPORT_CONTRIBUTION.get()) {
            WorldBossSession wb = WorldBossManager.activeFor(target);
            if (wb != null) {
                WorldBossContribution.touch(wb.bossKey(), carrier);
            }
        }
        LAST_SHIFT_STATE.put(carrier.getUUID(), carrier.isShiftKeyDown());
        LAST_AIR_SHIFT_TAP_TICK.remove(carrier.getUUID());
        CARRIER_AIR_TICKS.remove(carrier.getUUID());

        target.stopRiding();
        target.setNoGravity(true);
        target.fallDistance = 0.0f;

        CarrySyncS2C pkt = new CarrySyncS2C(carrier.getId(), target.getId(), true);
        TeamworkNetwork.sendToTrackingAndSelf(carrier, pkt);
        TeamworkNetwork.sendToTrackingAndSelf(target, pkt);

        if (TeamworkConfig.ENABLE_KI_LEVITATION_SPHERE.get()) {
            TeamworkNetwork.sendToTrackingAndSelf(carrier, new TeamworkActionAnimS2C(carrier.getId(), TeamworkActionAnimS2C.ACTION_CARRY_CAST, 8));
            if (MainSounds.AURA_START.get() != null) {
                carrier.level().playSound(null, carrier.getX(), carrier.getY() + 0.8, carrier.getZ(), MainSounds.AURA_START.get(), SoundSource.PLAYERS, TeamworkDmzEvents.soundVol(0.48f), 1.25f);
            }
            if (MainSounds.KI_DISK_CHARGE.get() != null) {
                carrier.level().playSound(null, carrier.getX(), carrier.getY() + 0.8, carrier.getZ(), MainSounds.KI_DISK_CHARGE.get(), SoundSource.PLAYERS, TeamworkDmzEvents.soundVol(0.32f), 1.35f);
            }
        } else {
            carrier.level().playSound(null, carrier.getX(), carrier.getY(), carrier.getZ(), SoundEvents.ARMOR_EQUIP_LEATHER, SoundSource.PLAYERS, TeamworkDmzEvents.soundVol(0.8f), 0.9f);
        }
        carrier.displayClientMessage(Component.translatable("message.dmz_teamwork.carry_start", target.getDisplayName()).withStyle(ChatFormatting.AQUA), true);
        target.displayClientMessage(Component.translatable("message.dmz_teamwork.carried_by", carrier.getDisplayName()).withStyle(ChatFormatting.AQUA), true);
        return true;
    }

    public static void stopCarryForCarrier(ServerPlayer carrier, boolean notify) {
        if (carrier == null) return;
        UUID carriedId = CARRIER_TO_CARRIED.remove(carrier.getUUID());
        CARRY_START_TICK.remove(carrier.getUUID());
        LAST_SHIFT_STATE.remove(carrier.getUUID());
        LAST_AIR_SHIFT_TAP_TICK.remove(carrier.getUUID());
        CARRIER_AIR_TICKS.remove(carrier.getUUID());
        if (carriedId == null) return;
        CARRIED_TO_CARRIER.remove(carriedId);

        MinecraftServer server = carrier.getServer();
        ServerPlayer carried = server != null ? server.getPlayerList().getPlayer(carriedId) : null;
        if (carried != null) {
            carried.setNoGravity(false);
            carried.fallDistance = 0.0f;
            if (carried.level() == carrier.level()) {
                double dropX = carrier.getX();
                double dropY = carrier.getY() + 0.1;
                double dropZ = carrier.getZ();
                if (carrier.onGround() && carrier.level() instanceof ServerLevel dropSl) {
                    float yawRad = carrier.yBodyRot * Mth.DEG_TO_RAD;
                    double fwdX = -Math.sin(yawRad);
                    double fwdZ = Math.cos(yawRad);
                    double candX = carrier.getX() + fwdX * 0.95;
                    double candZ = carrier.getZ() + fwdZ * 0.95;
                    AABB candBox = carried.getBoundingBox().move(candX - carried.getX(), dropY - carried.getY(), candZ - carried.getZ());
                    if (dropSl.noCollision(carried, candBox)) {
                        dropX = candX;
                        dropZ = candZ;
                    }
                }
                carried.teleportTo(dropX, dropY, dropZ);
                if (!carrier.onGround()) {
                    carried.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 100, 0, false, false, false));
                }
            }
            CarrySyncS2C pkt = new CarrySyncS2C(carrier.getId(), carried.getId(), false);
            TeamworkNetwork.sendToTrackingAndSelf(carrier, pkt);
            TeamworkNetwork.sendToTrackingAndSelf(carried, pkt);
        } else {
            TeamworkNetwork.sendToTrackingAndSelf(carrier, new CarrySyncS2C(carrier.getId(), -1, false));
        }

        if (notify) {
            if (TeamworkConfig.ENABLE_KI_LEVITATION_SPHERE.get()) {
            if (MainSounds.AURA_START.get() != null) {
                carrier.level().playSound(null, carrier.getX(), carrier.getY() + 0.8, carrier.getZ(), MainSounds.AURA_START.get(), SoundSource.PLAYERS, TeamworkDmzEvents.soundVol(0.35f), 0.85f);
                if (carrier.onGround()) {
                    carrier.level().playSound(null, carrier.getX(), carrier.getY() + 0.8, carrier.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, TeamworkDmzEvents.soundVol(0.25f), 1.35f);
                }
            }
            if (carried != null && carried.level() instanceof ServerLevel dropSl) {
                int rgb = BarrierColorHelper.resolveBarrierColorRgb(carrier);
                DustParticleOptions dust = new DustParticleOptions(new Vector3f(((rgb >> 16) & 0xFF) / 255.0f, ((rgb >> 8) & 0xFF) / 255.0f, (rgb & 0xFF) / 255.0f), 1.1f);
                dropSl.sendParticles(dust, carried.getX(), carried.getY() + 0.75, carried.getZ(), 14, 0.55, 0.45, 0.55, 0.04);
                if (MainParticles.KI_SPLASH.get() != null) {
                    dropSl.sendParticles(MainParticles.KI_SPLASH.get(), carried.getX(), carried.getY() + 0.75, carried.getZ(), 4, 0.35, 0.35, 0.35, 0.04);
                }
            }
        } else {
            carrier.level().playSound(null, carrier.getX(), carrier.getY(), carrier.getZ(), SoundEvents.ARMOR_EQUIP_LEATHER, SoundSource.PLAYERS, TeamworkDmzEvents.soundVol(0.7f), 1.15f);
        }
            if (carried != null) {
                carrier.displayClientMessage(Component.translatable("message.dmz_teamwork.carry_drop", carried.getDisplayName()).withStyle(ChatFormatting.GRAY), true);
            }
        }
    }

    public static void stopCarryForCarried(ServerPlayer carried, boolean notify) {
        if (carried == null) return;
        UUID carrierId = CARRIED_TO_CARRIER.remove(carried.getUUID());
        carried.setNoGravity(false);
        carried.fallDistance = 0.0f;
        if (carrierId == null) return;
        CARRIER_TO_CARRIED.remove(carrierId);
        CARRY_START_TICK.remove(carrierId);
        LAST_SHIFT_STATE.remove(carrierId);
        LAST_AIR_SHIFT_TAP_TICK.remove(carrierId);
        CARRIER_AIR_TICKS.remove(carrierId);

        MinecraftServer server = carried.getServer();
        ServerPlayer carrier = server != null ? server.getPlayerList().getPlayer(carrierId) : null;
        int cId = carrier != null ? carrier.getId() : -1;
        CarrySyncS2C pkt = new CarrySyncS2C(cId, carried.getId(), false);
        TeamworkNetwork.sendToTrackingAndSelf(carried, pkt);
        if (carrier != null) {
            TeamworkNetwork.sendToTrackingAndSelf(carrier, pkt);
        }
        if (notify && carrier != null) {
            carrier.displayClientMessage(Component.translatable("message.dmz_teamwork.carry_drop", carried.getDisplayName()).withStyle(ChatFormatting.GRAY), true);
        }
    }

    public static void tickServer(MinecraftServer server) {
        if (server == null || CARRIER_TO_CARRIED.isEmpty()) return;

        for (Map.Entry<UUID, UUID> entry : CARRIER_TO_CARRIED.entrySet()) {
            UUID carrierId = entry.getKey();
            UUID carriedId = entry.getValue();
            ServerPlayer carrier = server.getPlayerList().getPlayer(carrierId);
            ServerPlayer carried = server.getPlayerList().getPlayer(carriedId);

            boolean carrierInvalid = carrier == null || carrier.isDeadOrDying() || carrier.isSpectator()
                    || carrier.isPassenger() || KnockoutHelper.isPlayerKnockedOut(carrier);
            if (!carrierInvalid) {
                StatsData cData = StatsProvider.get(StatsCapability.INSTANCE, carrier).orElse(null);
                if (cData != null && cData.getStatus() != null && (cData.getStatus().isFused() || cData.getStatus().isStunned())) {
                    carrierInvalid = true;
                }
            }

            if (carrierInvalid || carried == null || carried.isDeadOrDying()
                    || carried.isSpectator()
                    || carrier.level() != carried.level()
                    || !KnockoutHelper.isPlayerKnockedOut(carried)) {
                if (carrier != null) {
                    stopCarryForCarrier(carrier, false);
                } else if (carried != null) {
                    stopCarryForCarried(carried, false);
                } else {
                    CARRIER_TO_CARRIED.remove(carrierId);
                    CARRIED_TO_CARRIER.remove(carriedId);
                    CARRY_START_TICK.remove(carrierId);
        LAST_SHIFT_STATE.remove(carrierId);
        LAST_AIR_SHIFT_TAP_TICK.remove(carrierId);
        CARRIER_AIR_TICKS.remove(carrierId);
                }
                continue;
            }

            // Drop control: single Shift on ground; double-tap Shift in mid-air (so descending while flying never drops accidentally)
            long nowTick = server.getTickCount();
            long startTick = CARRY_START_TICK.getOrDefault(carrierId, 0L);
            boolean shiftDown = carrier.isShiftKeyDown();
            boolean prevShift = LAST_SHIFT_STATE.getOrDefault(carrierId, false);
            LAST_SHIFT_STATE.put(carrierId, shiftDown);

            if (nowTick - startTick >= 12L) {
                if (carrier.onGround()) {
                    if (shiftDown && !prevShift) {
                        stopCarryForCarrier(carrier, true);
                        continue;
                    }
                } else if (shiftDown && !prevShift) {
                    long lastTap = LAST_AIR_SHIFT_TAP_TICK.getOrDefault(carrierId, -9999L);
                    if (nowTick - lastTap <= 12L) {
                        stopCarryForCarrier(carrier, true);
                        continue;
                    }
                    LAST_AIR_SHIFT_TAP_TICK.put(carrierId, nowTick);
                }
            }

            float yawRad = carrier.yBodyRot * Mth.DEG_TO_RAD;
            double rightX = -Math.cos(yawRad);
            double rightZ = -Math.sin(yawRad);
            double backX = Math.sin(yawRad);
            double backZ = -Math.cos(yawRad);

            int airTicks = carrier.onGround() ? 0 : (CARRIER_AIR_TICKS.getOrDefault(carrierId, 0) + 1);
            CARRIER_AIR_TICKS.put(carrierId, airTicks);
            boolean flyingCarry = isDmzFlying(carrier) || airTicks >= 10;
            boolean useKiSphere = TeamworkConfig.ENABLE_KI_LEVITATION_SPHERE.get();
            double tx;
            double ty;
            double tz;
            if (useKiSphere || flyingCarry) {
                // DBS Manga style: levitate the KO teammate inside a Ki sphere slightly behind & beside the carrier (both on ground & flying)
                double hoverBob = Math.sin(nowTick * 0.12) * 0.12;
                tx = carrier.getX() + backX * 1.45 + rightX * 0.90;
                ty = carrier.getY() + (flyingCarry ? 0.55 : 0.65) + hoverBob;
                tz = carrier.getZ() + backZ * 1.45 + rightZ * 0.90;
            } else {
                tx = carrier.getX() + rightX * 0.42 + backX * 0.14;
                ty = carrier.getY() + 1.12;
                tz = carrier.getZ() + rightZ * 0.42 + backZ * 0.14;
            }

            // Anti-wall-clipping: if shoulder offset intersects solid blocks, keep teammate centered on carrier
            ServerLevel sl = (ServerLevel) carrier.level();
            AABB shifted = carried.getBoundingBox().move(tx - carried.getX(), ty - carried.getY(), tz - carried.getZ());
            if (!sl.noCollision(carried, shifted)) {
                tx = carrier.getX();
                ty = carrier.getY() + 0.92;
                tz = carrier.getZ();
            }

            carried.setNoGravity(true);
            carried.fallDistance = 0.0f;
            carried.setDeltaMovement(0.0, 0.0, 0.0);
            resetAboveGroundKickCounter(carried);

            if ((useKiSphere || flyingCarry) && (nowTick % 4 == 0)) {
                int rgb = BarrierColorHelper.resolveBarrierColorRgb(carrier);
                DustParticleOptions dust = new DustParticleOptions(new Vector3f(((rgb >> 16) & 0xFF) / 255.0f, ((rgb >> 8) & 0xFF) / 255.0f, (rgb & 0xFF) / 255.0f), 0.95f);
                sl.sendParticles(dust, tx, ty + 0.75, tz, 3, 0.58, 0.52, 0.58, 0.01);
                if (MainParticles.KI_TRAIL.get() != null && nowTick % 8 == 0) {
                    sl.sendParticles(MainParticles.KI_TRAIL.get(), tx, ty + 0.75, tz, 1, 0.45, 0.45, 0.45, 0.01);
                }
            }

            // Smooth network sync: every tick while flying (prevents high-speed jitter), every 2 ticks on ground
            double distSq = carried.distanceToSqr(tx, ty, tz);
            // Smooth velocity steering so the KO player's camera stays 100% free & fluid (no 20Hz teleport packet jitter)
            if (distSq > 2.25 || carrier.tickCount % 16 == 0) {
                carried.teleportTo(sl, tx, ty, tz, EnumSet.of(RelativeMovement.X_ROT, RelativeMovement.Y_ROT), 0.0f, 0.0f);
            } else {
                double vx = (tx - carried.getX()) * 0.65;
                double vy = (ty - carried.getY()) * 0.65;
                double vz = (tz - carried.getZ()) * 0.65;
                carried.setDeltaMovement(vx, vy, vz);
                carried.hurtMarked = true;
            }
        }
    }

    private static void resetAboveGroundKickCounter(ServerPlayer player) {
        if (player == null || player.connection == null) return;
        if (!aboveGroundFieldChecked) {
            aboveGroundFieldChecked = true;
            for (String fname : new String[]{"aboveGroundTickCount", "f_9737_"}) {
                try {
                    Field f = ServerGamePacketListenerImpl.class.getDeclaredField(fname);
                    f.setAccessible(true);
                    aboveGroundTicksField = f;
                    break;
                } catch (Throwable ignored) {
                }
            }
        }
        if (aboveGroundTicksField != null) {
            try {
                aboveGroundTicksField.setInt(player.connection, 0);
            } catch (Throwable ignored) {
            }
        }
    }
}
