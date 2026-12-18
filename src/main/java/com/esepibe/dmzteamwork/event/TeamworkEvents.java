package com.esepibe.dmzteamwork.event;

import com.esepibe.dmzteamwork.DmzTeamworkMod;
import com.esepibe.dmzteamwork.command.TeamworkCommands;
import com.dragonminez.common.quest.PartyManager;
import com.dragonminez.server.world.worldboss.WorldBossManager;
import com.dragonminez.common.stats.StatsCapability;
import com.dragonminez.common.stats.StatsData;
import com.dragonminez.common.stats.StatsProvider;
import com.esepibe.dmzteamwork.config.TeamworkConfig;
import com.esepibe.dmzteamwork.logic.KiHealManager;
import com.esepibe.dmzteamwork.logic.KnockoutHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import com.esepibe.dmzteamwork.logic.SenzuTeamworkManager;
import com.esepibe.dmzteamwork.logic.TeamworkCarryManager;
import com.esepibe.dmzteamwork.logic.TeamworkCoopManager;
import com.esepibe.dmzteamwork.logic.TeamworkRateLimiter;
import com.esepibe.dmzteamwork.logic.TeamworkSessionStats;
import com.esepibe.dmzteamwork.network.CombatPingC2S;
import com.esepibe.dmzteamwork.network.CombatPingS2C;
import com.esepibe.dmzteamwork.network.TeamworkNetwork;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = DmzTeamworkMod.MOD_ID)
public final class TeamworkEvents {

    private static int serverTickCounter = 0;
    private static final Set<UUID> NOTIFIED_KO_PLAYERS = ConcurrentHashMap.newKeySet();
    private static final Set<UUID> KNOWN_WB_REVIVE_CASTERS = ConcurrentHashMap.newKeySet();

    private TeamworkEvents() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        TeamworkCommands.register(event.getDispatcher());
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        TeamworkCarryManager.tickServer(event.getServer());
        TeamworkCoopManager.tickServer(event.getServer());
        if (TeamworkConfig.ENABLE_HIGH_FORM_FUSION_DRAIN.get() && event.getServer() != null && event.getServer().getPlayerList() != null && (serverTickCounter % 20 == 0)) {
            double extraPct = TeamworkConfig.HIGH_FORM_FUSION_EXTRA_DRAIN_PERCENT.get();
            int extraTicks = (int) Math.round(20.0 * extraPct);
            if (extraTicks > 0) {
                for (ServerPlayer sp : event.getServer().getPlayerList().getPlayers()) {
                    if (sp.isSpectator() || !sp.isAlive()) continue;
                    StatsData data = StatsProvider.get(StatsCapability.INSTANCE, sp).orElse(null);
                    if (data == null || data.getStatus() == null || data.getCharacter() == null) continue;
                    if (!data.getStatus().isFused()) continue;
                    int timer = data.getStatus().getFusionTimer();
                    if (timer <= extraTicks + 1) continue;
                    if (isHighDrainFusionForm(data)) {
                        data.getStatus().setFusionTimer(Math.max(1, timer - extraTicks));
                    }
                }
            }
        }
        if (TeamworkConfig.NOTIFY_PARTY_MEMBER_KO.get() && event.getServer() != null && event.getServer().getPlayerList() != null && (serverTickCounter % 10 == 0)) {
            for (ServerPlayer sp : event.getServer().getPlayerList().getPlayers()) {
                if (sp.isSpectator() || sp.isDeadOrDying()) {
                    NOTIFIED_KO_PLAYERS.remove(sp.getUUID());
            KNOWN_WB_REVIVE_CASTERS.remove(sp.getUUID());
                    continue;
                }
                boolean isKo = KnockoutHelper.isPlayerKnockedOut(sp);
                if (isKo) {
                    if (NOTIFIED_KO_PLAYERS.add(sp.getUUID()) && PartyManager.isInParty(sp)) {
                        for (ServerPlayer ally : event.getServer().getPlayerList().getPlayers()) {
                            if (ally != sp && PartyManager.areInSameParty(sp, ally) && ally.level() == sp.level()) {
                                double dist = ally.distanceTo(sp);
                                ally.displayClientMessage(
                                        Component.translatable("message.dmz_teamwork.party_ko_alert", sp.getDisplayName(), String.valueOf(Math.round(dist)))
                                                .withStyle(ChatFormatting.RED, ChatFormatting.BOLD),
                                        true
                                );
                                ally.playNotifySound(SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, TeamworkDmzEvents.soundVol(0.40f), 0.72f);
                            }
                        }
                    }
                } else {
                    NOTIFIED_KO_PLAYERS.remove(sp.getUUID());
            KNOWN_WB_REVIVE_CASTERS.remove(sp.getUUID());
                }
            }
        }
        if (TeamworkConfig.NOTIFY_PARTY_MEMBER_KO.get() && event.getServer() != null && event.getServer().getPlayerList() != null && (serverTickCounter % 10 == 0)) {
            for (ServerPlayer sp : event.getServer().getPlayerList().getPlayers()) {
                boolean casting = !sp.isSpectator() && sp.isAlive() && WorldBossManager.isCastingRevive(sp);
                if (casting) {
                    if (KNOWN_WB_REVIVE_CASTERS.add(sp.getUUID()) && sp.level() instanceof ServerLevel sl) {
                        for (ServerPlayer ally : event.getServer().getPlayerList().getPlayers()) {
                            if (ally == sp || ally.isSpectator() || ally.level() != sl) continue;
                            boolean isAlly = PartyManager.areInSameParty(sp, ally)
                                    || WorldBossManager.areTruceAllies(sp.getUUID(), ally.getUUID(), sl.getGameTime());
                            if (!isAlly) continue;
                            ally.displayClientMessage(
                                    Component.translatable("message.dmz_teamwork.wb_revive_cover", sp.getDisplayName())
                                            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                                    true
                            );
                            ally.playNotifySound(SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, TeamworkDmzEvents.soundVol(0.35f), 1.25f);
                            TeamworkNetwork.sendToPlayer(ally, new CombatPingS2C(sp.getId(), CombatPingC2S.PING_HURT, 60));
                        }
                    }
                } else {
                    KNOWN_WB_REVIVE_CASTERS.remove(sp.getUUID());
                }
            }
        }
        if (++serverTickCounter >= 600) {
            serverTickCounter = 0;
            if (event.getServer() != null) {
                long now = event.getServer().getTickCount();
                KiHealManager.purgeExpiredData(now);
                SenzuTeamworkManager.purgeExpiredCooldowns(now);
                TeamworkCoopManager.purgeExpired(now);
                TeamworkDmzEvents.purgeExpired(now);
            }
        }
    }

    private static boolean isHighDrainFusionForm(StatsData data) {
        String active = data.getCharacter().getActiveForm();
        String stack = data.getCharacter().getActiveStackForm();
        String combined = ((active != null ? active : "") + " " + (stack != null ? stack : "")).toLowerCase(Locale.ROOT).trim();
        if (combined.isEmpty()) return false;
        return combined.contains("ssj3") || combined.contains("super3") || combined.contains("ssj4")
                || combined.contains("god") || combined.contains("ssg")
                || combined.contains("blue") || combined.contains("ssb")
                || combined.contains("rose") || combined.contains("ultra")
                || combined.contains("instinct") || combined.contains("mui")
                || combined.contains("ego") || combined.contains("beast")
                || combined.contains("orange") || combined.contains("golden")
                || combined.contains("black") || combined.contains("legendary");
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        if (event.getServer() != null && event.getServer().getPlayerList() != null) {
            for (ServerPlayer sp : event.getServer().getPlayerList().getPlayers()) {
                TeamworkCarryManager.stopCarryForCarrier(sp, false);
            }
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        serverTickCounter = 0;
        TeamworkCarryManager.clearAll();
        SenzuTeamworkManager.clearAll();
        KiHealManager.clearAll();
        TeamworkCoopManager.clearAll();
        TeamworkDmzEvents.clearAll();
        TeamworkSessionStats.clearAll();
        TeamworkRateLimiter.clearAll();
        NOTIFIED_KO_PLAYERS.clear();
        KNOWN_WB_REVIVE_CASTERS.clear();
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getLevel().isClientSide()) return;
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        if (!(event.getEntity() instanceof ServerPlayer rescuer)) return;
        if (!(event.getTarget() instanceof ServerPlayer target)) return;

        // Shift + Right Click on a KO teammate to carry them on your shoulder to safety
        if (rescuer.isShiftKeyDown()) {
            if (TeamworkCarryManager.tryStartCarry(rescuer, target)) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            // Recover from stuck NoGravity if server crashed mid-carry
            if (!TeamworkCarryManager.isBeingCarried(sp.getUUID()) && sp.isNoGravity()) {
                sp.setNoGravity(false);
            }
            TeamworkCarryManager.syncAllActiveTo(sp);
            SenzuTeamworkManager.syncThrowCooldownTo(sp);
        }
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer viewer && event.getTarget() instanceof ServerPlayer tracked) {
            TeamworkCarryManager.syncPairOnStartTracking(tracked, viewer);
        }
    }

    @SubscribeEvent
    public static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            TeamworkCarryManager.stopCarryForCarrier(sp, false);
            TeamworkCarryManager.stopCarryForCarried(sp, false);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onCarrierDamaged(LivingDamageEvent event) {
        if (event.isCanceled()) return;
        if (event.getEntity() instanceof ServerPlayer sp && event.getAmount() > 0.25f) {
            TeamworkCarryManager.handleCarrierHurt(sp, event.getAmount());
        }
    }

    @SubscribeEvent
    public static void onPlayerDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            TeamworkCarryManager.stopCarryForCarrier(sp, false);
            TeamworkCarryManager.stopCarryForCarried(sp, false);
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            TeamworkCarryManager.stopCarryForCarrier(sp, false);
            TeamworkCarryManager.stopCarryForCarried(sp, false);
            // Cooldowns & healing fatigue intentionally persist across relogs to prevent bypass exploits
            SenzuTeamworkManager.clearWindupState(sp.getUUID());
            TeamworkCoopManager.clearPlayer(sp.getUUID());
            TeamworkDmzEvents.clearPlayer(sp.getUUID());
            TeamworkRateLimiter.clearPlayer(sp.getUUID());
            NOTIFIED_KO_PLAYERS.remove(sp.getUUID());
            KNOWN_WB_REVIVE_CASTERS.remove(sp.getUUID());
        }
    }
}
