package com.esepibe.dmzteamwork.event;

import com.dragonminez.common.dragonball.DragonRadarDefinition;
import com.dragonminez.common.events.DMZEvent;
import com.dragonminez.common.init.item.DragonRadarItem;
import com.dragonminez.common.network.NetworkHandler;
import com.dragonminez.common.network.S2C.StatsSyncS2C;
import com.dragonminez.common.quest.PartyManager;
import com.dragonminez.common.stats.StatsCapability;
import com.dragonminez.common.stats.StatsData;
import com.dragonminez.common.stats.StatsProvider;
import com.dragonminez.server.world.worldboss.WorldBossCombatEvents;
import com.dragonminez.server.world.worldboss.WorldBossManager;
import com.esepibe.dmzteamwork.DmzTeamworkMod;
import com.esepibe.dmzteamwork.config.TeamworkConfig;
import com.esepibe.dmzteamwork.logic.TeamworkSessionStats;
import com.esepibe.dmzteamwork.network.CombatPingC2S;
import com.esepibe.dmzteamwork.network.CombatPingS2C;
import com.esepibe.dmzteamwork.network.DragonSummonPulseS2C;
import com.esepibe.dmzteamwork.network.TeamworkNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Mod.EventBusSubscriber(modid = DmzTeamworkMod.MOD_ID)
public final class TeamworkDmzEvents {

    private record RecentHit(UUID attackerId, long tick) {}

    private static final Map<UUID, Long> LAST_DBALL_ALERT = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_BARRIER_ALERT = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_PARRY_SYNERGY = new ConcurrentHashMap<>();
    private static final Map<UUID, RecentHit> LAST_TARGET_HIT = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_COMBO_TARGET = new ConcurrentHashMap<>();
    private static final Map<String, Long> LAST_DBALL_SET_COMPLETE = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_RADAR_PING = new ConcurrentHashMap<>();
    private static final Map<String, Long> LAST_QUEST_ALERT = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_SYNERGY_ACTIONBAR = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_RUMOR_RECEIVED = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_UNTRANSFORM_ALERT = new ConcurrentHashMap<>();

    private TeamworkDmzEvents() {}

    private static boolean canShowSynergyActionBar(ServerPlayer player, long nowTick) {
        long last = LAST_SYNERGY_ACTIONBAR.getOrDefault(player.getUUID(), -99999L);
        if (nowTick - last < 36L) return false;
        LAST_SYNERGY_ACTIONBAR.put(player.getUUID(), nowTick);
        return true;
    }

    public static float soundVol(float base) {
        double mult = TeamworkConfig.SOUND_VOLUME_MULTIPLIER.get();
        return (float) Math.max(0.0, Math.min(1.0, base * mult));
    }

    public static void clearPlayer(UUID playerId) {
        if (playerId != null) {
            LAST_DBALL_ALERT.remove(playerId);
            LAST_BARRIER_ALERT.remove(playerId);
            LAST_PARRY_SYNERGY.remove(playerId);
            LAST_RADAR_PING.remove(playerId);
            LAST_SYNERGY_ACTIONBAR.remove(playerId);
            LAST_RUMOR_RECEIVED.remove(playerId);
            LAST_UNTRANSFORM_ALERT.remove(playerId);
        }
    }

    public static void clearAll() {
        LAST_DBALL_ALERT.clear();
        LAST_BARRIER_ALERT.clear();
        LAST_PARRY_SYNERGY.clear();
        LAST_TARGET_HIT.clear();
        LAST_COMBO_TARGET.clear();
        LAST_DBALL_SET_COMPLETE.clear();
        LAST_RADAR_PING.clear();
        LAST_QUEST_ALERT.clear();
        LAST_SYNERGY_ACTIONBAR.clear();
        LAST_RUMOR_RECEIVED.clear();
        LAST_UNTRANSFORM_ALERT.clear();
    }

    public static void purgeExpired(long nowTick) {
        LAST_DBALL_ALERT.values().removeIf(t -> nowTick - t > 400L);
        LAST_BARRIER_ALERT.values().removeIf(t -> nowTick - t > 400L);
        LAST_PARRY_SYNERGY.values().removeIf(t -> nowTick - t > 400L);
        LAST_TARGET_HIT.values().removeIf(h -> nowTick - h.tick() > 200L);
        LAST_COMBO_TARGET.values().removeIf(t -> nowTick - t > 400L);
        LAST_DBALL_SET_COMPLETE.values().removeIf(t -> nowTick - t > 2400L);
        LAST_RADAR_PING.values().removeIf(t -> nowTick - t > 400L);
        LAST_QUEST_ALERT.values().removeIf(t -> nowTick - t > 400L);
        LAST_SYNERGY_ACTIONBAR.values().removeIf(t -> nowTick - t > 400L);
        LAST_RUMOR_RECEIVED.values().removeIf(t -> nowTick - t > 600L);
        LAST_UNTRANSFORM_ALERT.values().removeIf(t -> nowTick - t > 400L);
    }

    // 1. Dragon Ball Pickup Alert (Party exact info + Non-Party unreliable seeker rumors)
    @SubscribeEvent
    public static void onItemPickup(PlayerEvent.ItemPickupEvent event) {
        boolean partyAlerts = TeamworkConfig.ENABLE_DRAGON_BALL_PARTY_ALERTS.get();
        boolean worldRumors = TeamworkConfig.ENABLE_DRAGON_BALL_WORLD_RUMORS.get();
        if (!partyAlerts && !worldRumors) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!(player.level() instanceof ServerLevel sl) || sl.getServer() == null) return;

        ItemStack stack = event.getStack();
        if (stack.isEmpty()) return;
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (key == null || !"dragonminez".equals(key.getNamespace())) return;
        String path = key.getPath().toLowerCase(Locale.ROOT);
        if (!path.contains("dragonball") && !path.contains("dball")) return;

        long now = sl.getServer().getTickCount();
        long last = LAST_DBALL_ALERT.getOrDefault(player.getUUID(), -99999L);
        if (now - last < 80L) return;
        LAST_DBALL_ALERT.put(player.getUUID(), now);

        String setPrefix = resolveDragonBallSetPrefix(path);
        boolean inParty = PartyManager.isInParty(player);
        float chimeVol = soundVol(0.35f);

        // 1A. Exact Party notification
        if (partyAlerts && inParty) {
            List<ServerPlayer> members = PartyManager.getAllPartyMembers(player);
            int partyCount = countPartyDragonBalls(members, setPrefix, path);
            Component itemName = stack.getHoverName();
            boolean completeSet = partyCount >= 7;

            boolean announceComplete = false;
            if (completeSet) {
                UUID partyId = PartyManager.getPartyId(player);
                String partySetKey = (partyId != null ? partyId.toString() : player.getUUID().toString()) + ":" + setPrefix;
                long lastComplete = LAST_DBALL_SET_COMPLETE.getOrDefault(partySetKey, -99999L);
                if (now - lastComplete >= 1200L) {
                    LAST_DBALL_SET_COMPLETE.put(partySetKey, now);
                    announceComplete = true;
                }
            }
            Component setLabel = Component.translatable("hud.dmz_teamwork.dball_set_" + setPrefix);

            for (ServerPlayer ally : members) {
                if (ally.isSpectator()) continue;
                if (announceComplete) {
                    Component fullMsg = Component.translatable("message.dmz_teamwork.dball_set_complete", player.getDisplayName(), setLabel)
                            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
                    ally.sendSystemMessage(fullMsg);
                    ally.displayClientMessage(fullMsg, true);
                    if (chimeVol > 0.0f) ally.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, chimeVol, 1.15f);
                    continue;
                }
                if (ally == player) continue;
                if (ally.level() == sl) {
                    int dist = (int) Math.round(ally.distanceTo(player));
                    ally.displayClientMessage(
                            Component.translatable("message.dmz_teamwork.dball_picked_party", player.getDisplayName(), itemName, String.valueOf(partyCount), String.valueOf(dist))
                                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                            true
                    );
                } else {
                    ally.displayClientMessage(
                            Component.translatable("message.dmz_teamwork.dball_picked_other_dim", player.getDisplayName(), itemName, String.valueOf(partyCount))
                                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                            true
                    );
                }
                if (chimeVol > 0.0f) ally.playNotifySound(SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, chimeVol, 1.45f);
            }
        }

        // 1B. Unreliable, anonymous clues for non-party players actively hunting Dragon Balls (carrying Radar or a Dragon Ball)
        if (worldRumors) {
            float rumorVol = soundVol(0.22f);
            for (ServerPlayer other : sl.getServer().getPlayerList().getPlayers()) {
                if (other == player || other.isSpectator() || other.level() != sl) continue;
                if (inParty && PartyManager.areInSameParty(player, other)) continue;
                double maxRumorDist = TeamworkConfig.DRAGON_BALL_RUMOR_MAX_RANGE.get();
                if (player.distanceToSqr(other) > maxRumorDist * maxRumorDist) continue;

                int searchMode = resolveDragonBallSearchMode(other); // 0=none, 1=ball only, 2=radar in inv, 3=radar in hand
                if (searchMode == 0) continue;

                long lastRumor = LAST_RUMOR_RECEIVED.getOrDefault(other.getUUID(), -99999L);
                if (now - lastRumor < 300L) continue; // 15s cooldown per receiver so it feels mysterious, never spammy
                LAST_RUMOR_RECEIVED.put(other.getUUID(), now);

                // Jitter scales with how tuned-in the seeker is (holding Radar = slightly sharper, backpack/ball = vaguer)
                double jitterSpan = (searchMode == 3) ? 110.0 : (searchMode == 2 ? 170.0 : 220.0);
                double jitterX = (sl.random.nextDouble() - 0.5) * jitterSpan;
                double jitterZ = (sl.random.nextDouble() - 0.5) * jitterSpan;
                double dx = (player.getX() + jitterX) - other.getX();
                double dz = (player.getZ() + jitterZ) - other.getZ();
                double roughDist = Math.hypot(dx, dz);
                Component dirLabel = resolveCardinalDirection(dx, dz);

                Component clueMsg;
                if (roughDist > 1200.0) {
                    String keyFar = (searchMode >= 2) ? "message.dmz_teamwork.dball_rumor_radar_far" : "message.dmz_teamwork.dball_rumor_ball_far";
                    clueMsg = Component.translatable(keyFar, dirLabel).withStyle(ChatFormatting.YELLOW, ChatFormatting.ITALIC);
                } else {
                    int step = (searchMode == 3) ? 50 : 75;
                    int roundedDist = Math.max(50, (int) (Math.round(roughDist / (double) step) * step));
                    String keyNear = (searchMode >= 2) ? "message.dmz_teamwork.dball_rumor_radar" : "message.dmz_teamwork.dball_rumor_ball";
                    clueMsg = Component.translatable(keyNear, dirLabel, String.valueOf(roundedDist)).withStyle(ChatFormatting.YELLOW, ChatFormatting.ITALIC);
                }

                other.displayClientMessage(clueMsg, true);
                sl.sendParticles(other, ParticleTypes.END_ROD, false, other.getX(), other.getEyeY() - 0.2, other.getZ(), 4, 0.45, 0.25, 0.45, 0.01);
                if (rumorVol > 0.0f) {
                    other.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, rumorVol, searchMode >= 2 ? 1.05f : 0.86f);
                }
            }
        }
    }

    // 2. Dragon Summoned Alert (Party gets summoner name + coords; Non-Party gets anonymous immersive alert)
    @SubscribeEvent
    public static void onDragonSummoned(DMZEvent.DragonSummonedEvent event) {
        boolean partyAlerts = TeamworkConfig.ENABLE_DRAGON_BALL_PARTY_ALERTS.get();
        boolean worldRumors = TeamworkConfig.ENABLE_DRAGON_BALL_WORLD_RUMORS.get();
        if (!partyAlerts && !worldRumors) return;
        if (!(event.getPlayer() instanceof ServerPlayer summoner)) return;
        ServerLevel sl = event.getLevel();
        if (sl == null || sl.getServer() == null) return;

        BlockPos pos = event.getPosition();
        String dragonId = event.getDragonId();
        String ballSetId = event.getBallSetId();
        Component dragonName = resolveDragonNameComponent(dragonId, ballSetId);
        int pulseColor = resolveDragonPulseColor(dragonId, ballSetId);
        boolean inParty = PartyManager.isInParty(summoner);

        Component partyMsg = Component.translatable(
                "message.dmz_teamwork.dragon_summoned_party",
                summoner.getDisplayName(),
                dragonName,
                String.valueOf(pos.getX()),
                String.valueOf(pos.getY()),
                String.valueOf(pos.getZ())
        ).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);

        Component anonMsg = Component.translatable(
                "message.dmz_teamwork.dragon_summoned_anonymous",
                dragonName
        ).withStyle(ChatFormatting.DARK_GREEN, ChatFormatting.BOLD);
        TeamworkNetwork.sendToPlayer(summoner, new DragonSummonPulseS2C(pulseColor, 50));

        float vol = soundVol(0.42f);
        float anonVol = soundVol(0.32f);
        for (ServerPlayer viewer : sl.getServer().getPlayerList().getPlayers()) {
            if (viewer == summoner || viewer.isSpectator()) continue;
            if (viewer.level() == sl) {
                TeamworkNetwork.sendToPlayer(viewer, new DragonSummonPulseS2C(pulseColor, 50));
            }
            if (inParty && PartyManager.areInSameParty(summoner, viewer)) {
                if (!partyAlerts) continue;
                viewer.sendSystemMessage(partyMsg);
                viewer.displayClientMessage(partyMsg, true);
                if (vol > 0.0f) viewer.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, vol, 1.15f);
            } else if (worldRumors && viewer.level() == sl) {
                viewer.sendSystemMessage(anonMsg);
                viewer.displayClientMessage(anonMsg, true);
                if (anonVol > 0.0f) viewer.playNotifySound(SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, anonVol, 0.85f);
            }
        }
    }

    private static Component resolveDragonNameComponent(String dragonId, String ballSetId) {
        String combined = ((dragonId == null ? "" : dragonId) + " " + (ballSetId == null ? "" : ballSetId)).toLowerCase(Locale.ROOT);
        if (combined.contains("super")) {
            return Component.translatable("hud.dmz_teamwork.dragon_super_shenron");
        }
        if (combined.contains("daima")) {
            return Component.translatable("hud.dmz_teamwork.dragon_daima_porunga");
        }
        if (combined.contains("porunga") || combined.contains("polunga") || combined.contains("namek")) {
            return Component.translatable("hud.dmz_teamwork.dragon_porunga");
        }
        if (combined.contains("shenron") || combined.contains("shenlong") || combined.contains("earth") || dragonId == null || dragonId.isBlank()) {
            return Component.translatable("hud.dmz_teamwork.dragon_shenron");
        }
        String clean = Character.toUpperCase(dragonId.charAt(0)) + dragonId.substring(1).replace('_', ' ');
        return Component.literal(clean);
    }

    private static int resolveDragonPulseColor(String dragonId, String ballSetId) {
        String combined = ((dragonId == null ? "" : dragonId) + " " + (ballSetId == null ? "" : ballSetId)).toLowerCase(Locale.ROOT);
        if (combined.contains("super")) return 0xFFD24C; // Golden divine
        if (combined.contains("daima")) return 0xE84232; // Crimson Daima
        if (combined.contains("porunga") || combined.contains("polunga") || combined.contains("namek")) return 0x24D8A6; // Namek teal
        return 0x32E86B; // Classic Shenron emerald
    }

    private static int resolveDragonBallSearchMode(ServerPlayer player) {
        if (player.getMainHandItem().getItem() instanceof DragonRadarItem
                || player.getOffhandItem().getItem() instanceof DragonRadarItem) {
            return 3;
        }
        boolean hasRadar = false;
        boolean hasBall = false;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack st = player.getInventory().getItem(i);
            if (st.isEmpty()) continue;
            if (st.getItem() instanceof DragonRadarItem) {
                hasRadar = true;
                break;
            }
            ResourceLocation rl = ForgeRegistries.ITEMS.getKey(st.getItem());
            if (rl != null && "dragonminez".equals(rl.getNamespace())) {
                String p = rl.getPath().toLowerCase(Locale.ROOT);
                if (p.contains("dragonball") || p.contains("dball")) {
                    hasBall = true;
                }
            }
        }
        if (hasRadar) return 2;
        return hasBall ? 1 : 0;
    }

    private static Component resolveCardinalDirection(double dx, double dz) {
        double angle = Math.toDegrees(Math.atan2(dz, dx)); // 0=East, 90=South, -90=North, +-180=West
        if (angle >= -22.5 && angle < 22.5) return Component.translatable("hud.dmz_teamwork.dir_e");
        if (angle >= 22.5 && angle < 67.5) return Component.translatable("hud.dmz_teamwork.dir_se");
        if (angle >= 67.5 && angle < 112.5) return Component.translatable("hud.dmz_teamwork.dir_s");
        if (angle >= 112.5 && angle < 157.5) return Component.translatable("hud.dmz_teamwork.dir_sw");
        if (angle >= -67.5 && angle < -22.5) return Component.translatable("hud.dmz_teamwork.dir_ne");
        if (angle >= -112.5 && angle < -67.5) return Component.translatable("hud.dmz_teamwork.dir_n");
        if (angle >= -157.5 && angle < -112.5) return Component.translatable("hud.dmz_teamwork.dir_nw");
        return Component.translatable("hud.dmz_teamwork.dir_w");
    }

    // 3. Combat Synergy A: Protective Barrier Feedback
    @SubscribeEvent
    public static void onBarrierAbsorb(DMZEvent.BarrierAbsorbEvent event) {
        if (!TeamworkConfig.ENABLE_COMBAT_SYNERGIES.get()) return;
        if (!(event.getOwner() instanceof ServerPlayer owner)) return;
        if (!(event.getProtectedEntity() instanceof ServerPlayer protectedAlly)) return;
        if (owner == protectedAlly) return;
        if (!(owner.level() instanceof ServerLevel sl) || sl.getServer() == null) return;

        long now = sl.getServer().getTickCount();
        long last = LAST_BARRIER_ALERT.getOrDefault(owner.getUUID(), -99999L);
        if (now - last < 40L) return;
        LAST_BARRIER_ALERT.put(owner.getUUID(), now);

        if (canShowSynergyActionBar(owner, now)) {
            owner.displayClientMessage(
                    Component.translatable("message.dmz_teamwork.synergy_barrier_owner", protectedAlly.getDisplayName())
                            .withStyle(ChatFormatting.AQUA),
                    true
            );
        }
        if (canShowSynergyActionBar(protectedAlly, now)) {
            protectedAlly.displayClientMessage(
                    Component.translatable("message.dmz_teamwork.synergy_barrier_ally", owner.getDisplayName())
                            .withStyle(ChatFormatting.AQUA),
                    true
            );
        }
        float volOwner = soundVol(0.26f);
        float volAlly = soundVol(0.24f);
        if (volOwner > 0.0f) owner.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, volOwner, 1.50f);
        if (volAlly > 0.0f) protectedAlly.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, volAlly, 1.35f);
    }

    // 4. Combat Synergy B: Protective Parry near a Party Ally (anti-PvP-farm)
    @SubscribeEvent
    public static void onPlayerParry(DMZEvent.PlayerBlockEvent event) {
        if (!TeamworkConfig.ENABLE_COMBAT_SYNERGIES.get()) return;
        if (event.isCanceled() || !event.isParry()) return;
        ServerPlayer defender = event.getVictim();
        if (defender == null || !PartyManager.isInParty(defender)) return;
        if (event.getAttacker() instanceof ServerPlayer attacker && PartyManager.areInSameParty(defender, attacker)) return;
        if (!(defender.level() instanceof ServerLevel sl) || sl.getServer() == null) return;

        long now = sl.getServer().getTickCount();
        long last = LAST_PARRY_SYNERGY.getOrDefault(defender.getUUID(), -99999L);
        if (now - last < 80L) return;

        ServerPlayer nearbyAlly = null;
        double bestDistSq = 64.0;
        for (ServerPlayer ally : PartyManager.getAllPartyMembers(defender)) {
            if (ally == defender || ally.isSpectator() || !ally.isAlive() || ally.level() != sl) continue;
            double dSq = defender.distanceToSqr(ally);
            if (dSq <= bestDistSq) {
                bestDistSq = dSq;
                nearbyAlly = ally;
            }
        }
        if (nearbyAlly == null) return;

        LAST_PARRY_SYNERGY.put(defender.getUUID(), now);
        restoreStaminaPercent(defender, 0.10f);
        restoreStaminaPercent(nearbyAlly, 0.10f);

        sl.sendParticles(ParticleTypes.END_ROD, defender.getX(), defender.getY() + 1.1, defender.getZ(), 8, 0.35, 0.35, 0.35, 0.04);
        if (canShowSynergyActionBar(defender, now)) {
            defender.displayClientMessage(
                    Component.translatable("message.dmz_teamwork.synergy_parry_defender", nearbyAlly.getDisplayName())
                            .withStyle(ChatFormatting.YELLOW),
                    true
            );
        }
        if (canShowSynergyActionBar(nearbyAlly, now)) {
            nearbyAlly.displayClientMessage(
                    Component.translatable("message.dmz_teamwork.synergy_parry_ally", defender.getDisplayName())
                            .withStyle(ChatFormatting.YELLOW),
                    true
            );
        }
        float vol = soundVol(0.28f);
        if (vol > 0.0f) defender.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, vol, 1.60f);
    }

    // 5. Combat Synergy C: Combined Ki / Strike Attack on a combat target (anti-farm)
    @SubscribeEvent
    public static void onDamageDealt(DMZEvent.DamageDealtEvent event) {
        if (!TeamworkConfig.ENABLE_COMBAT_SYNERGIES.get()) return;
        if (event.isBlocked() || event.getSourceType() == DMZEvent.DamageSourceType.MELEE) return;
        if (!(event.getAttacker() instanceof ServerPlayer attacker)) return;
        LivingEntity victim = event.getVictim();
        if (victim == null || victim instanceof Player || !victim.isAlive()) return;
        boolean validCombatTarget = (victim instanceof Enemy)
                || WorldBossCombatEvents.resolveBossKey(victim) != null
                || victim.getMaxHealth() >= 30.0f;
        if (!validCombatTarget) return;
        if (!PartyManager.isInParty(attacker)) return;
        if (!(attacker.level() instanceof ServerLevel sl) || sl.getServer() == null) return;

        long now = sl.getServer().getTickCount();
        UUID victimId = victim.getUUID();
        RecentHit prev = LAST_TARGET_HIT.get(victimId);
        LAST_TARGET_HIT.put(victimId, new RecentHit(attacker.getUUID(), now));

        if (prev == null || prev.attackerId().equals(attacker.getUUID()) || (now - prev.tick()) > 50L) return;

        long lastCombo = LAST_COMBO_TARGET.getOrDefault(victimId, -99999L);
        if (now - lastCombo < 120L) return;

        ServerPlayer partner = sl.getServer().getPlayerList().getPlayer(prev.attackerId());
        if (partner == null || partner.level() != sl || !PartyManager.areInSameParty(attacker, partner)) return;

        LAST_COMBO_TARGET.put(victimId, now);
        TeamworkSessionStats.recordCombo(attacker);
        TeamworkSessionStats.recordCombo(partner);
        restoreStaminaPercent(attacker, 0.08f);
        restoreStaminaPercent(partner, 0.08f);

        sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, victim.getX(), victim.getY() + victim.getBbHeight() * 0.55, victim.getZ(), 14, 0.45, 0.45, 0.45, 0.08);
        float vol = soundVol(0.30f);
        if (vol > 0.0f) sl.playSound(null, victim.getX(), victim.getY() + 1.0, victim.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, vol, 1.55f);

        if (canShowSynergyActionBar(attacker, now)) {
            attacker.displayClientMessage(
                    Component.translatable("message.dmz_teamwork.synergy_combo", partner.getDisplayName())
                            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                    true
            );
        }
        if (canShowSynergyActionBar(partner, now)) {
            partner.displayClientMessage(
                    Component.translatable("message.dmz_teamwork.synergy_combo", attacker.getDisplayName())
                            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                    true
            );
        }
    }

    // 6. Dragon Radar Shared Party Pulse (respects off-hand guard & computes next range)
    @SubscribeEvent
    public static void onDragonRadarUse(PlayerInteractEvent.RightClickItem event) {
        if (!TeamworkConfig.ENABLE_DRAGON_RADAR_PARTY_PING.get()) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!(player.level() instanceof ServerLevel sl) || sl.getServer() == null) return;
        if (!PartyManager.isInParty(player)) return;

        if (event.getHand() == InteractionHand.OFF_HAND && !player.getMainHandItem().isEmpty()) return;

        ItemStack stack = event.getItemStack();
        if (stack.isEmpty() || !(stack.getItem() instanceof DragonRadarItem radar)) return;
        if (player.getCooldowns().isOnCooldown(radar)) return;

        long now = sl.getServer().getTickCount();
        long last = LAST_RADAR_PING.getOrDefault(player.getUUID(), -99999L);
        if (now - last < 100L) return;
        LAST_RADAR_PING.put(player.getUUID(), now);

        int currentRange = stack.hasTag() ? stack.getTag().getInt(DragonRadarItem.NBT_RANGE) : 0;
        int nextRange = resolveNextRadarRange(radar, player, currentRange);
        String rangeStr = nextRange > 0 ? (nextRange + "m") : "?";
        BlockPos pos = player.blockPosition();

        float vol = soundVol(0.26f);
        for (ServerPlayer ally : PartyManager.getAllPartyMembers(player)) {
            if (ally == player || ally.isSpectator() || ally.level() != sl) continue;
            int dist = (int) Math.round(ally.distanceTo(player));
            ally.displayClientMessage(
                    Component.translatable("message.dmz_teamwork.radar_party_ping",
                            player.getDisplayName(),
                            rangeStr,
                            String.valueOf(pos.getX()),
                            String.valueOf(pos.getZ()),
                            String.valueOf(dist))
                            .withStyle(ChatFormatting.GREEN),
                    true
            );
            if (vol > 0.0f) ally.playNotifySound(SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, vol, 1.55f);
            TeamworkNetwork.sendToPlayer(ally, new CombatPingS2C(player.getId(), CombatPingC2S.PING_SENZU, 60));
        }
    }

    private static int resolveNextRadarRange(DragonRadarItem radar, Player player, int currentRange) {
        DragonRadarDefinition def = radar.getDefinition();
        if (def == null) return currentRange;
        int[] ranges = def.getRanges();
        if (ranges == null || ranges.length == 0) return currentRange;
        for (int i = 0; i < ranges.length; i++) {
            if (ranges[i] == currentRange) {
                return ranges[(i + 1) % ranges.length];
            }
        }
        return ranges[0];
    }

    // 7. Saga / Quest Party Sync Alerts (Start, Complete & Fail)
    @SubscribeEvent
    public static void onQuestStart(DMZEvent.QuestStartEvent event) {
        if (!TeamworkConfig.ENABLE_QUEST_PARTY_ALERTS.get() || event.isCanceled()) return;
        ServerPlayer player = event.getPlayer();
        if (player == null || !PartyManager.isInParty(player) || player.getServer() == null) return;

        String qKey = event.getQuestKey();
        if (qKey == null || qKey.isBlank()) return;
        UUID partyId = PartyManager.getPartyId(player);
        String dedupeKey = "start:" + (partyId != null ? partyId : player.getUUID()) + ":" + qKey;
        long now = player.getServer().getTickCount();
        if (now - LAST_QUEST_ALERT.getOrDefault(dedupeKey, -99999L) < 40L) return;
        LAST_QUEST_ALERT.put(dedupeKey, now);

        String label = formatQuestLabel(qKey);
        float vol = soundVol(0.22f);
        for (ServerPlayer ally : PartyManager.getAllPartyMembers(player)) {
            if (ally == player || ally.isSpectator()) continue;
            ally.displayClientMessage(
                    Component.translatable("message.dmz_teamwork.quest_started_party", player.getDisplayName(), label)
                            .withStyle(ChatFormatting.AQUA),
                    true
            );
            if (vol > 0.0f) ally.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, vol, 1.30f);
        }
    }

    @SubscribeEvent
    public static void onQuestCompleted(DMZEvent.QuestCompletedEvent event) {
        if (!TeamworkConfig.ENABLE_QUEST_PARTY_ALERTS.get()) return;
        ServerPlayer player = event.getPlayer();
        if (player == null || !PartyManager.isInParty(player) || player.getServer() == null) return;

        String qKey = event.getQuestKey();
        if (qKey == null || qKey.isBlank()) return;
        UUID partyId = PartyManager.getPartyId(player);
        String dedupeKey = "done:" + (partyId != null ? partyId : player.getUUID()) + ":" + qKey;
        long now = player.getServer().getTickCount();
        if (now - LAST_QUEST_ALERT.getOrDefault(dedupeKey, -99999L) < 60L) return;
        LAST_QUEST_ALERT.put(dedupeKey, now);

        String label = formatQuestLabel(qKey);
        float vol = soundVol(0.28f);
        for (ServerPlayer ally : PartyManager.getAllPartyMembers(player)) {
            if (ally == player || ally.isSpectator()) continue;
            ally.displayClientMessage(
                    Component.translatable("message.dmz_teamwork.quest_completed_party", player.getDisplayName(), label)
                            .withStyle(ChatFormatting.GREEN),
                    true
            );
            if (vol > 0.0f) ally.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, vol, 1.50f);
        }
    }

    @SubscribeEvent
    public static void onQuestFailed(DMZEvent.QuestFailEvent event) {
        if (!TeamworkConfig.ENABLE_QUEST_PARTY_ALERTS.get() || event.isCanceled()) return;
        ServerPlayer player = event.getPlayer();
        if (player == null || !PartyManager.isInParty(player) || player.getServer() == null) return;

        String qKey = event.getQuestKey();
        if (qKey == null || qKey.isBlank()) return;
        UUID partyId = PartyManager.getPartyId(player);
        String dedupeKey = "fail:" + (partyId != null ? partyId : player.getUUID()) + ":" + qKey;
        long now = player.getServer().getTickCount();
        if (now - LAST_QUEST_ALERT.getOrDefault(dedupeKey, -99999L) < 60L) return;
        LAST_QUEST_ALERT.put(dedupeKey, now);

        String label = formatQuestLabel(qKey);
        float vol = soundVol(0.24f);
        for (ServerPlayer ally : PartyManager.getAllPartyMembers(player)) {
            if (ally == player || ally.isSpectator()) continue;
            ally.displayClientMessage(
                    Component.translatable("message.dmz_teamwork.quest_failed_party", player.getDisplayName(), label)
                            .withStyle(ChatFormatting.RED),
                    true
            );
            if (vol > 0.0f) ally.playNotifySound(SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, vol, 0.78f);
        }
    }

    // 8. World Boss Critical Untransform Alert for Party
    @SubscribeEvent
    public static void onFormChange(DMZEvent.FormChangeEvent event) {
        if (!TeamworkConfig.ENABLE_WORLDBOSS_UNTRANSFORM_ALERT.get()) return;
        if (!event.isUntransform()) return;
        ServerPlayer player = event.getPlayer();
        if (player == null || player.isSpectator() || !player.isAlive()) return;
        if (!PartyManager.isInParty(player) || !(player.level() instanceof ServerLevel sl) || sl.getServer() == null) return;
        if (WorldBossManager.activeFor(player) == null) return;

        long now = sl.getServer().getTickCount();
        long last = LAST_UNTRANSFORM_ALERT.getOrDefault(player.getUUID(), -99999L);
        if (now - last < 160L) return;
        LAST_UNTRANSFORM_ALERT.put(player.getUUID(), now);

        float vol = soundVol(0.24f);
        for (ServerPlayer ally : PartyManager.getAllPartyMembers(player)) {
            if (ally == player || ally.isSpectator() || ally.level() != sl) continue;
            if (canShowSynergyActionBar(ally, now)) {
                ally.displayClientMessage(
                        Component.translatable("message.dmz_teamwork.wb_ally_untransformed", player.getDisplayName())
                                .withStyle(ChatFormatting.YELLOW),
                        true
                );
            }
            if (vol > 0.0f) ally.playNotifySound(SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.PLAYERS, vol, 0.85f);
        }
    }

    private static String formatQuestLabel(String questKey) {
        String clean = questKey.contains(":") ? questKey.substring(questKey.indexOf(':') + 1) : questKey;
        clean = clean.replace('_', ' ').trim();
        if (clean.isEmpty()) return questKey;
        return Character.toUpperCase(clean.charAt(0)) + clean.substring(1);
    }

    private static String resolveDragonBallSetPrefix(String path) {
        if (path.contains("namek")) return "namek";
        if (path.contains("daima")) return "daima";
        return "earth";
    }

    private static int countPartyDragonBalls(List<ServerPlayer> members, String setPrefix, String pickedPath) {
        Set<String> distinctPaths = new HashSet<>();
        distinctPaths.add(pickedPath);
        for (ServerPlayer member : members) {
            if (member == null) continue;
            for (int i = 0; i < member.getInventory().getContainerSize(); i++) {
                ItemStack invStack = member.getInventory().getItem(i);
                if (invStack.isEmpty()) continue;
                ResourceLocation rl = ForgeRegistries.ITEMS.getKey(invStack.getItem());
                if (rl == null || !"dragonminez".equals(rl.getNamespace())) continue;
                String p = rl.getPath().toLowerCase(Locale.ROOT);
                if (!p.contains("dragonball") && !p.contains("dball")) continue;
                if (resolveDragonBallSetPrefix(p).equals(setPrefix)) {
                    distinctPaths.add(p);
                }
            }
        }
        return Math.min(7, distinctPaths.size());
    }

    private static void restoreStaminaPercent(ServerPlayer player, float pct) {
        StatsData data = StatsProvider.get(StatsCapability.INSTANCE, player).orElse(null);
        if (data == null || data.getResources() == null) return;
        float gain = data.getMaxStamina() * pct;
        if (gain > 0.0f) {
            data.getResources().addStamina(gain);
            NetworkHandler.sendToTrackingEntityAndSelf(new StatsSyncS2C(player), player);
        }
    }
}
