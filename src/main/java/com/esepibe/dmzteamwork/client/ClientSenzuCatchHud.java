package com.esepibe.dmzteamwork.client;

import com.dragonminez.Reference;
import com.dragonminez.client.gui.character.PartyStatsCache;
import com.dragonminez.client.gui.hud.PartyHudCache;
import com.dragonminez.client.systems.worldboss.ClientWorldBossState;
import com.dragonminez.common.init.MainEffects;
import com.dragonminez.common.init.item.consumables.SenzuBagItem;
import com.dragonminez.common.init.MainItems;
import com.dragonminez.common.init.item.PothalaPairItem;
import com.dragonminez.common.init.item.consumables.MediBugBeetleItem;
import com.dragonminez.common.init.item.consumables.SenzuBeanItem;
import com.dragonminez.common.network.PartyPackets;
import java.util.Locale;
import com.dragonminez.common.stats.StatsCapability;
import com.dragonminez.common.stats.StatsData;
import com.dragonminez.common.stats.StatsProvider;
import com.esepibe.dmzteamwork.DmzTeamworkMod;
import com.esepibe.dmzteamwork.config.TeamworkConfig;
import com.esepibe.dmzteamwork.network.CarryToggleC2S;
import com.esepibe.dmzteamwork.network.CatchSenzuC2S;
import com.esepibe.dmzteamwork.network.CombatPingC2S;
import com.esepibe.dmzteamwork.network.RescueDashC2S;
import com.esepibe.dmzteamwork.network.GiveSenzuC2S;
import com.esepibe.dmzteamwork.network.GiveWindupC2S;
import com.esepibe.dmzteamwork.network.KiHealC2S;
import com.esepibe.dmzteamwork.network.SenzuCatchPromptS2C;
import com.esepibe.dmzteamwork.network.TeamworkActionAnimS2C;
import com.esepibe.dmzteamwork.network.TeamworkNetwork;
import com.esepibe.dmzteamwork.network.ThrowSenzuC2S;
import com.esepibe.dmzteamwork.network.ThrowWindupC2S;
import net.minecraft.client.Minecraft;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.client.settings.KeyModifier;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = DmzTeamworkMod.MOD_ID, value = Dist.CLIENT)
public final class ClientSenzuCatchHud {

    private static final ResourceLocation DMZ_FONT = new ResourceLocation(Reference.MOD_ID, "smooth");

    private static int activeSenzuEntityId = -1;
    private static String activeThrowerName = "";
    private static int remainingTicks = 0;
    private static int totalTicks = 26;
    private static byte activeItemKind = SenzuCatchPromptS2C.KIND_SENZU;
    private static boolean throwCharging = false;
    private static int throwChargeTicks = 0;
    private static int lockedThrowTargetId = -1;
    private static String lockedThrowTargetName = "";
    private static float lockedThrowTargetDist = 0.0f;
    private static String lockedThrowTargetRace = "";
    private static int lockedThrowTargetHpPct = 100;
    private static boolean throwCancelledUntilRelease = false;
    private static int clientThrowCooldownTicks = 0;
    private static int catchMissingGraceTicks = 0;
    private static int catchPromptAgeTicks = 0;
    private static int prevThrowChargeTicks = 0;
    private static byte clientThrowItemKind = SenzuCatchPromptS2C.KIND_SENZU;
    private static boolean giveCharging = false;
    private static int giveChargeTicks = 0;
    private static int prevGiveChargeTicks = 0;
    private static int giveTargetId = -1;
    private static String giveTargetName = "";
    private static String giveTargetRace = "";
    private static boolean giveCancelledUntilRelease = false;
    private static boolean throwManualSelection = false;
    private static int throwCandidateIndex = -1;
    private static int throwCandidateCount = 0;
    private static int giveCandidateIndex = -1;
    private static int giveCandidateCount = 0;
    private static int giveOutOfRangeGraceTicks = 0;
    private static int lastLockSoundTick = -999;
    private static int kiHealChannelTicks = 0;
    private static boolean kiHealAutoStopped = false;
    private static int kiHealTargetId = -1;
    private static String kiHealTargetName = "";
    private static float kiHealTargetHpRatio = 1.0f;

    public static final class ActivePing {
        public final byte type;
        public int remainingTicks;
        public ActivePing(byte type, int remainingTicks) {
            this.type = type;
            this.remainingTicks = remainingTicks;
        }
    }

    private static final Map<Integer, ActivePing> ACTIVE_PINGS = new ConcurrentHashMap<>();
    private static int dragonPulseTicks = 0;
    private static int dragonPulseMaxTicks = 50;
    private static int dragonPulseColorRgb = 0x2CE67A;

    private static float clientSoundVol(float base) {
        double mult = TeamworkConfig.SOUND_VOLUME_MULTIPLIER.get();
        return (float) Math.max(0.0, Math.min(1.0, base * mult));
    }

    private ClientSenzuCatchHud() {}

    public static void showPrompt(int senzuEntityId, String throwerName, int durationTicks, byte itemKind) {
        if (durationTicks <= 0) {
            clearCatchPrompt();
            return;
        }
        boolean isNewPrompt = activeSenzuEntityId != senzuEntityId || remainingTicks <= 0;
        activeSenzuEntityId = senzuEntityId;
        activeThrowerName = throwerName == null ? "" : throwerName;
        totalTicks = durationTicks;
        remainingTicks = durationTicks;
        activeItemKind = itemKind;
        catchMissingGraceTicks = 0;
        catchPromptAgeTicks = 0;
        if (isNewPrompt) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null) {
                float pitch = itemKind == SenzuCatchPromptS2C.KIND_POTHARA ? 1.45f : 1.25f;
                mc.player.playSound(SoundEvents.NOTE_BLOCK_CHIME.value(), clientSoundVol(0.40f), pitch);
            }
        }
    }

    public static void triggerDragonSummonPulse(int colorRgb, int durationTicks) {
        dragonPulseColorRgb = colorRgb & 0xFFFFFF;
        dragonPulseMaxTicks = Math.max(10, durationTicks);
        dragonPulseTicks = dragonPulseMaxTicks;
    }

    public static void registerCombatPing(int senderEntityId, byte pingType, int durationTicks) {
        if (senderEntityId < 0 || durationTicks <= 0) return;
        ACTIVE_PINGS.put(senderEntityId, new ActivePing(pingType, durationTicks));
    }

    public static byte getActivePingType(int entityId) {
        ActivePing ap = ACTIVE_PINGS.get(entityId);
        return (ap != null && ap.remainingTicks > 0) ? ap.type : 0;
    }

    public static void syncThrowCooldown(int ticks) {
        clientThrowCooldownTicks = Math.max(0, ticks);
    }

    public static void clearCatchPrompt() {
        activeSenzuEntityId = -1;
        activeThrowerName = "";
        remainingTicks = 0;
        catchMissingGraceTicks = 0;
        catchPromptAgeTicks = 0;
        activeItemKind = SenzuCatchPromptS2C.KIND_SENZU;
    }

    private static void resetGiveCharge() {
        giveCharging = false;
        giveChargeTicks = 0;
        prevGiveChargeTicks = 0;
        giveTargetId = -1;
        giveTargetName = "";
        giveTargetRace = "";
        giveCandidateIndex = -1;
        giveCandidateCount = 0;
        giveOutOfRangeGraceTicks = 0;
    }

    public static void clear() {
        clearCatchPrompt();
        resetThrowCharge();
        resetGiveCharge();
        throwCancelledUntilRelease = false;
        giveCancelledUntilRelease = false;
        clientThrowCooldownTicks = 0;
        lastLockSoundTick = -999;
        kiHealChannelTicks = 0;
        kiHealAutoStopped = false;
        kiHealTargetId = -1;
        kiHealTargetName = "";
        kiHealTargetHpRatio = 1.0f;
        ACTIVE_PINGS.clear();
        dragonPulseTicks = 0;
    }

    private static void resetThrowCharge() {
        throwCharging = false;
        throwChargeTicks = 0;
        prevThrowChargeTicks = 0;
        lockedThrowTargetId = -1;
        lockedThrowTargetName = "";
        lockedThrowTargetDist = 0.0f;
        lockedThrowTargetRace = "";
        throwCancelledUntilRelease = false;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        clientThrowCooldownTicks = 0;
        clear();
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused() || mc.player == null || mc.level == null) return;

        if (remainingTicks > 0) {
            remainingTicks--;
            catchPromptAgeTicks++;
            Entity e = mc.level.getEntity(activeSenzuEntityId);
            if (e == null || !e.isAlive()) {
                catchMissingGraceTicks++;
                if (catchMissingGraceTicks > 6) {
                    clearCatchPrompt();
                }
            } else {
                catchMissingGraceTicks = 0;
            }
            if (remainingTicks <= 0) {
                clearCatchPrompt();
            }
        }

        if (clientThrowCooldownTicks > 0) {
            clientThrowCooldownTicks--;
        }
        if (dragonPulseTicks > 0) {
            dragonPulseTicks--;
        }
        if (!ACTIVE_PINGS.isEmpty()) {
            Iterator<Map.Entry<Integer, ActivePing>> pit = ACTIVE_PINGS.entrySet().iterator();
            while (pit.hasNext()) {
                ActivePing ap = pit.next().getValue();
                if (--ap.remainingTicks <= 0) {
                    pit.remove();
                }
            }
        }

        // Keybind 1: Hold I to charge & hold aiming pose; release I to launch!
        int maxCharge = Math.max(4, TeamworkConfig.SENZU_THROW_CHARGE_TICKS.get());
        boolean keyDown = TeamworkKeybinds.THROW_SENZU.isDown();
        boolean canCharge = mc.screen == null && !giveCharging && !isClientPlayerKnockedOut(mc.player) && !isClientPlayerStunned(mc.player) && !ClientCarryState.isCarrying(mc.player.getId()) && !ClientCarryState.isBeingCarried(mc.player.getId());

        if (keyDown) {
            if (!canCharge) {
                if (throwCharging) {
                    ClientTeamworkAnimState.cancelAction(mc.player.getId(), TeamworkActionAnimS2C.ACTION_THROW_WINDUP);
                    TeamworkNetwork.sendToServer(new ThrowWindupC2S(false));
                    resetThrowCharge();
                }
                throwCancelledUntilRelease = true;
            } else if (!throwCancelledUntilRelease) {
                if (!throwCharging) {
                    if (clientThrowCooldownTicks > 0) {
                        mc.player.displayClientMessage(
                                Component.translatable("message.dmz_teamwork.throw_cooldown", String.format(Locale.ROOT, "%.1f", clientThrowCooldownTicks / 20.0f))
                                        .withStyle(Style.EMPTY.withFont(DMZ_FONT).withColor(0xFFD66B)),
                                true
                        );
                        throwCancelledUntilRelease = true;
                    } else if (!clientHasAnyThrowable(mc.player)) {
                        TeamworkNetwork.sendToServer(new ThrowSenzuC2S(-1));
                        throwCancelledUntilRelease = true;
                    } else {
                        throwCharging = true;
                        throwChargeTicks = 0;
                        prevThrowChargeTicks = 0;
                        TeamworkNetwork.sendToServer(new ThrowWindupC2S(true));
                    }
                }
                if (throwCharging) {
                    prevThrowChargeTicks = throwChargeTicks;
                    boolean wasReady = throwChargeTicks >= maxCharge;
                    if (throwChargeTicks < maxCharge) {
                        throwChargeTicks++;
                    }
                    if (!wasReady && throwChargeTicks >= maxCharge) {
                        mc.player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, clientSoundVol(0.22f), 1.65f);
                    }
                    clientThrowItemKind = detectClientThrowItemKind(mc.player);
                    List<Player> throwCandidates = listThrowCandidates(mc, TeamworkConfig.SENZU_THROW_RANGE.get());
                    throwCandidateCount = throwCandidates.size();

                    if (throwManualSelection) {
                        if (lockedThrowTargetId >= 0) {
                            Player stillValid = null;
                            int idx = -1;
                            for (int i = 0; i < throwCandidates.size(); i++) {
                                if (throwCandidates.get(i).getId() == lockedThrowTargetId) {
                                    stillValid = throwCandidates.get(i);
                                    idx = i;
                                    break;
                                }
                            }
                            if (stillValid != null) {
                                lockedThrowTargetName = stillValid.getGameProfile().getName();
                                lockedThrowTargetDist = mc.player.distanceTo(stillValid);
                                lockedThrowTargetRace = getPlayerRace(stillValid);
                                lockedThrowTargetHpPct = Math.round(getAllyHealthRatio(stillValid) * 100.0f);
                                throwCandidateIndex = idx;
                            } else {
                                // Selected ally moved out of range or died; fall back to auto-aim
                                throwManualSelection = false;
                            }
                        } else {
                            // Explicit Free Throw selected by scrolling
                            throwCandidateIndex = -1;
                        }
                    }

                    if (!throwManualSelection) {
                        int prevLockedId = lockedThrowTargetId;
                        Player aimed = findAimedThrowTarget(mc, TeamworkConfig.SENZU_THROW_RANGE.get());
                        if (aimed != null) {
                            lockedThrowTargetId = aimed.getId();
                            lockedThrowTargetName = aimed.getGameProfile().getName();
                            lockedThrowTargetDist = mc.player.distanceTo(aimed);
                            lockedThrowTargetRace = getPlayerRace(aimed);
                            lockedThrowTargetHpPct = Math.round(getAllyHealthRatio(aimed) * 100.0f);
                            throwCandidateIndex = findPlayerIndex(throwCandidates, aimed.getId());
                            if (lockedThrowTargetId != prevLockedId && (mc.player.tickCount < lastLockSoundTick || (mc.player.tickCount - lastLockSoundTick) >= 4)) {
                                lastLockSoundTick = mc.player.tickCount;
                                mc.player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), clientSoundVol(0.12f), 1.55f);
                            }
                        } else {
                            lockedThrowTargetId = -1;
                            lockedThrowTargetName = "";
                            lockedThrowTargetDist = 0.0f;
                            lockedThrowTargetRace = "";
                            throwCandidateIndex = -1;
                        }
                    }
                    ClientTeamworkAnimState.triggerAction(mc.player.getId(), TeamworkActionAnimS2C.ACTION_THROW_WINDUP, 6);
                }
            }
        } else {
            if (throwCharging) {
                boolean cancelledByScroll = (throwManualSelection && lockedThrowTargetId == -3);
                boolean shouldLaunch = canCharge && !throwCancelledUntilRelease && !cancelledByScroll && throwChargeTicks >= Math.max(3, maxCharge / 2);
                int targetToSend = (throwManualSelection && lockedThrowTargetId < 0) ? -2 : lockedThrowTargetId;
                ClientTeamworkAnimState.cancelAction(mc.player.getId(), TeamworkActionAnimS2C.ACTION_THROW_WINDUP);
                resetThrowCharge();
                if (shouldLaunch) {
                    TeamworkNetwork.sendToServer(new ThrowSenzuC2S(targetToSend));
                } else {
                    TeamworkNetwork.sendToServer(new ThrowWindupC2S(false));
                }
            }
            throwCancelledUntilRelease = false;
        }
        while (TeamworkKeybinds.THROW_SENZU.consumeClick()) {}

        // Keybind 2: Catch Senzu Bean Mid-Air (default B, customizable)
        while (TeamworkKeybinds.CATCH_SENZU.consumeClick()) {
            if (remainingTicks > 0 && activeSenzuEntityId >= 0) {
                TeamworkNetwork.sendToServer(new CatchSenzuC2S(activeSenzuEntityId));
                clearCatchPrompt();
            }
        }

        // Keybind 3: Hold K to deliver a Senzu Bean to a KO Teammate (prevents instant revive abuse)
        int maxGiveCharge = Math.max(10, TeamworkConfig.SENZU_GIVE_CHARGE_TICKS.get());
        boolean giveKeyDown = TeamworkKeybinds.GIVE_SENZU.isDown();
        boolean canGive = mc.screen == null
                && !throwCharging
                && TeamworkConfig.ENABLE_SENZU_KO_REVIVE.get()
                && !isClientPlayerKnockedOut(mc.player)
                && !isClientPlayerStunned(mc.player);

        if (giveKeyDown) {
            if (!canGive) {
                if (giveCharging) {
                    ClientTeamworkAnimState.cancelAction(mc.player.getId(), TeamworkActionAnimS2C.ACTION_GIVE_WINDUP);
                    TeamworkNetwork.sendToServer(new GiveWindupC2S(false));
                    resetGiveCharge();
                }
                giveCancelledUntilRelease = true;
            } else if (!giveCancelledUntilRelease) {
                List<Player> koCandidates = listNearbyKoAllies(mc, 4.8);
                giveCandidateCount = koCandidates.size();
                if (!giveCharging) {
                    Player koTarget = findNearbyKoAlly(mc, 4.8);
                    if (koTarget == null || !clientHasAnySenzu(mc.player)) {
                        TeamworkNetwork.sendToServer(new GiveSenzuC2S(koTarget != null ? koTarget.getId() : -1));
                        giveCancelledUntilRelease = true;
                    } else {
                        giveCharging = true;
                        giveChargeTicks = 0;
                        prevGiveChargeTicks = 0;
                        giveTargetId = koTarget.getId();
                        giveTargetName = koTarget.getGameProfile().getName();
                        giveTargetRace = getPlayerRace(koTarget);
                        giveCandidateIndex = findPlayerIndex(koCandidates, giveTargetId);
                        TeamworkNetwork.sendToServer(new GiveWindupC2S(true));
                    }
                } else {
                    Player currentTarget = null;
                    int idx = -1;
                    for (int i = 0; i < koCandidates.size(); i++) {
                        if (koCandidates.get(i).getId() == giveTargetId) {
                            currentTarget = koCandidates.get(i);
                            idx = i;
                            break;
                        }
                    }
                    if (currentTarget == null) {
                        Entity rawTarget = mc.level.getEntity(giveTargetId);
                        boolean stillKoNearby = rawTarget instanceof Player tp && tp.isAlive() && !tp.isSpectator()
                                && isClientPlayerKnockedOut(tp) && mc.player.distanceToSqr(tp) <= 64.0;
                        if (stillKoNearby && giveOutOfRangeGraceTicks < 6) {
                            // 0.3s knockback grace window: pause bar instead of wiping progress if a boss bumps you
                            giveOutOfRangeGraceTicks++;
                            prevGiveChargeTicks = giveChargeTicks;
                            ClientTeamworkAnimState.triggerAction(mc.player.getId(), TeamworkActionAnimS2C.ACTION_GIVE_WINDUP, 8);
                        } else {
                            ClientTeamworkAnimState.cancelAction(mc.player.getId(), TeamworkActionAnimS2C.ACTION_GIVE_WINDUP);
                            TeamworkNetwork.sendToServer(new GiveWindupC2S(false));
                            resetGiveCharge();
                            giveCancelledUntilRelease = true;
                        }
                    } else {
                        giveOutOfRangeGraceTicks = 0;
                        giveTargetName = currentTarget.getGameProfile().getName();
                        giveTargetRace = getPlayerRace(currentTarget);
                        giveCandidateIndex = idx;
                        prevGiveChargeTicks = giveChargeTicks;
                        giveChargeTicks++;
                        ClientTeamworkAnimState.triggerAction(mc.player.getId(), TeamworkActionAnimS2C.ACTION_GIVE_WINDUP, 8);
                        if (giveChargeTicks % 10 == 0 && giveChargeTicks < maxGiveCharge) {
                            float prog = giveChargeTicks / (float) maxGiveCharge;
                            mc.player.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, clientSoundVol(0.16f), 1.15f + prog * 0.45f);
                        }
                        if (giveChargeTicks >= maxGiveCharge) {
                            int targetToSend = giveTargetId;
                            mc.player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, clientSoundVol(0.25f), 1.5f);
                            ClientTeamworkAnimState.cancelAction(mc.player.getId(), TeamworkActionAnimS2C.ACTION_GIVE_WINDUP);
                            resetGiveCharge();
                            giveCancelledUntilRelease = true;
                            TeamworkNetwork.sendToServer(new GiveSenzuC2S(targetToSend));
                        }
                    }
                }
            }
        } else {
            if (giveCharging) {
                ClientTeamworkAnimState.cancelAction(mc.player.getId(), TeamworkActionAnimS2C.ACTION_GIVE_WINDUP);
                TeamworkNetwork.sendToServer(new GiveWindupC2S(false));
                resetGiveCharge();
            }
            giveCancelledUntilRelease = false;
        }
        while (TeamworkKeybinds.GIVE_SENZU.consumeClick()) {}

        // Keybind 4: Hold-to-channel Ki Heal Ally (works with any keyboard key or mouse button the player binds)
        boolean canChannelHeal = mc.screen == null
                && !TeamworkKeybinds.KI_HEAL.isUnbound()
                && TeamworkConfig.ENABLE_KI_HEALING.get()
                && !throwCharging
                && !giveCharging
                && !isClientPlayerKnockedOut(mc.player)
                && !isClientPlayerStunned(mc.player)
                && !ClientCarryState.isCarrying(mc.player.getId())
                && !ClientCarryState.isBeingCarried(mc.player.getId());

        if (canChannelHeal && TeamworkKeybinds.KI_HEAL.isDown()) {
            if (!kiHealAutoStopped) {
                LivingEntity healTarget = raycastLivingTarget(mc, TeamworkConfig.KI_HEAL_RANGE.get());
                if (healTarget != null) {
                    float hpRatio = (healTarget instanceof Player tp)
                            ? getAllyHealthRatio(tp)
                            : Mth.clamp(healTarget.getHealth() / Math.max(1.0f, healTarget.getMaxHealth()), 0.0f, 1.0f);
                    if (hpRatio >= 0.995f) {
                        if (kiHealChannelTicks > 0) {
                            ClientTeamworkAnimState.cancelAction(mc.player.getId(), TeamworkActionAnimS2C.ACTION_KI_HEAL);
                            mc.player.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, clientSoundVol(0.24f), 1.65f);
                            kiHealAutoStopped = true;
                        }
                        kiHealTargetId = -1;
                        kiHealTargetName = "";
                    } else {
                        kiHealTargetId = healTarget.getId();
                        kiHealTargetName = (healTarget instanceof Player tp) ? tp.getGameProfile().getName() : healTarget.getDisplayName().getString();
                        kiHealTargetHpRatio = hpRatio;
                        if (kiHealChannelTicks % 6 == 0) {
                            ClientTeamworkAnimState.triggerAction(mc.player.getId(), TeamworkActionAnimS2C.ACTION_KI_HEAL, 14);
                            TeamworkNetwork.sendToServer(new KiHealC2S(healTarget.getId()));
                        }
                        kiHealChannelTicks++;
                    }
                } else {
                    kiHealTargetId = -1;
                    kiHealTargetName = "";
                }
            }
        } else {
            if (kiHealChannelTicks > 0 && mc.player != null) {
                ClientTeamworkAnimState.cancelAction(mc.player.getId(), TeamworkActionAnimS2C.ACTION_KI_HEAL);
            }
            kiHealChannelTicks = 0;
            kiHealAutoStopped = false;
            kiHealTargetId = -1;
            kiHealTargetName = "";
        }
        while (TeamworkKeybinds.KI_HEAL.consumeClick()) {}

        // Keybind 5: Rescue Ki Dash toward a downed Party ally (unassigned by default)
        while (TeamworkKeybinds.RESCUE_DASH.consumeClick()) {
            if (mc.screen == null && TeamworkConfig.ENABLE_RESCUE_KI_DASH.get()) {
                TeamworkNetwork.sendToServer(new RescueDashC2S());
            }
        }

        // Keybinds 6-8: Quick Combat Pings (unassigned by default; PING_KO works while knocked out!)
        while (TeamworkKeybinds.PING_SENZU.consumeClick()) {
            if (mc.screen == null && TeamworkConfig.ENABLE_COMBAT_PINGS.get()) {
                TeamworkNetwork.sendToServer(new CombatPingC2S(CombatPingC2S.PING_SENZU));
            }
        }
        while (TeamworkKeybinds.PING_KO.consumeClick()) {
            if (mc.screen == null && TeamworkConfig.ENABLE_COMBAT_PINGS.get()) {
                TeamworkNetwork.sendToServer(new CombatPingC2S(CombatPingC2S.PING_KO));
            }
        }
        while (TeamworkKeybinds.PING_HURT.consumeClick()) {
            if (mc.screen == null && TeamworkConfig.ENABLE_COMBAT_PINGS.get()) {
                TeamworkNetwork.sendToServer(new CombatPingC2S(CombatPingC2S.PING_HURT));
            }
        }

        // Keybind 9: Optional dedicated Lift/Set-Down KO Ally key (unassigned by default)
        while (TeamworkKeybinds.CARRY_ALLY.consumeClick()) {
            if (mc.screen == null && TeamworkConfig.ENABLE_KO_CARRY.get()) {
                TeamworkNetwork.sendToServer(new CarryToggleC2S());
            }
        }
    }


    @SubscribeEvent
    public static void onMouseScroll(InputEvent.MouseScrollingEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null || mc.player == null || mc.level == null) return;
        double delta = event.getScrollDelta();
        if (Math.abs(delta) < 0.001) return;
        int step = delta > 0 ? -1 : 1;

        if (throwCharging) {
            event.setCanceled(true);
            cycleThrowTarget(mc, step);
        } else if (giveCharging) {
            event.setCanceled(true);
            cycleGiveTarget(mc, step);
        }
    }

    @SubscribeEvent
    public static void onMouseInput(InputEvent.MouseButton.Pre event) {
        if (event.getAction() != GLFW.GLFW_PRESS) return;
        if (event.getButton() == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.screen == null && mc.player != null && mc.level != null) {
                if (throwCharging) {
                    event.setCanceled(true);
                    cycleThrowTarget(mc, 1);
                    return;
                }
                if (giveCharging) {
                    event.setCanceled(true);
                    cycleGiveTarget(mc, 1);
                    return;
                }
            }
        }
        if (TeamworkKeybinds.KI_HEAL.isUnbound()) return;
        InputConstants.Key boundKey = TeamworkKeybinds.KI_HEAL.getKey();
        if (boundKey.getType() != InputConstants.Type.MOUSE || boundKey.getValue() != event.getButton()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null || mc.player == null || mc.level == null) return;

        KeyModifier mod = TeamworkKeybinds.KI_HEAL.getKeyModifier();
        if (mod.isActive(KeyConflictContext.IN_GAME)
                && TeamworkConfig.ENABLE_KI_HEALING.get()
                && raycastLivingTarget(mc, TeamworkConfig.KI_HEAL_RANGE.get()) != null) {
            // Suppress vanilla mouse action while channeling Ki Heal on an ally; onClientTick handles the continuous pulses
            event.setCanceled(true);
        }
    }

    public static boolean isThrowCharging() {
        return throwCharging && throwChargeTicks > 0;
    }

    public static int getLockedThrowTargetId() {
        return lockedThrowTargetId;
    }

    public static boolean isGiveCharging() {
        return giveCharging && giveChargeTicks > 0;
    }

    public static int getGiveTargetId() {
        return giveTargetId;
    }

    private static int findPlayerIndex(List<Player> list, int entityId) {
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).getId() == entityId) return i;
        }
        return -1;
    }

    private static List<Player> listThrowCandidates(Minecraft mc, double range) {
        if (mc.player == null || mc.level == null) return List.of();
        double rangeSq = range * range;
        AABB box = mc.player.getBoundingBox().inflate(range);
        List<Player> list = mc.level.getEntitiesOfClass(Player.class, box,
                p -> p != mc.player && p.isAlive() && !p.isSpectator()
                        && !isClientPlayerKnockedOut(p) && mc.player.distanceToSqr(p) <= rangeSq);
        boolean senzuMode = clientThrowItemKind == SenzuCatchPromptS2C.KIND_SENZU;
        list.sort(Comparator
                .comparing((Player p) -> !isInLocalParty(p.getUUID()))
                .thenComparingDouble(p -> {
                    if (!senzuMode) return 1.0;
                    float hp = getAllyHealthRatio(p);
                    return hp < 0.75f ? hp : 1.0;
                })
                .thenComparingDouble(p -> mc.player.distanceToSqr(p)));
        return list;
    }

    private static List<Player> listNearbyKoAllies(Minecraft mc, double range) {
        if (mc.player == null || mc.level == null) return List.of();
        double rangeSq = range * range;
        AABB box = mc.player.getBoundingBox().inflate(range);
        List<Player> list = mc.level.getEntitiesOfClass(Player.class, box,
                p -> p != mc.player && p.isAlive() && !p.isSpectator()
                        && isClientPlayerKnockedOut(p) && mc.player.distanceToSqr(p) <= rangeSq);
        list.sort(Comparator
                .comparing((Player p) -> !isInLocalParty(p.getUUID()))
                .thenComparingDouble(p -> mc.player.distanceToSqr(p)));
        return list;
    }

    private static void cycleThrowTarget(Minecraft mc, int step) {
        List<Player> candidates = listThrowCandidates(mc, TeamworkConfig.SENZU_THROW_RANGE.get());
        throwCandidateCount = candidates.size();
        // Slots: 0..N-1 are allies, slot N is explicit Free Throw (-1), slot N+1 is Cancel (-3)
        int freeSlot = candidates.size();
        int cancelSlot = candidates.size() + 1;
        int totalSlots = candidates.size() + 2;

        int curSlot;
        if (lockedThrowTargetId == -3) {
            curSlot = cancelSlot;
        } else if (lockedThrowTargetId >= 0) {
            curSlot = findPlayerIndex(candidates, lockedThrowTargetId);
            if (curSlot < 0) curSlot = freeSlot;
        } else {
            curSlot = freeSlot;
        }
        int nextSlot = Math.floorMod(curSlot + step, totalSlots);

        throwManualSelection = true;
        if (nextSlot < candidates.size()) {
            Player picked = candidates.get(nextSlot);
            lockedThrowTargetId = picked.getId();
            lockedThrowTargetName = picked.getGameProfile().getName();
            lockedThrowTargetDist = mc.player.distanceTo(picked);
            lockedThrowTargetRace = getPlayerRace(picked);
            lockedThrowTargetHpPct = Math.round(getAllyHealthRatio(picked) * 100.0f);
            throwCandidateIndex = nextSlot;
            mc.player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), clientSoundVol(0.20f), 1.55f);
        } else if (nextSlot == freeSlot) {
            lockedThrowTargetId = -1;
            lockedThrowTargetName = "";
            lockedThrowTargetDist = 0.0f;
            lockedThrowTargetRace = "";
            throwCandidateIndex = -1;
            mc.player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), clientSoundVol(0.16f), 1.15f);
        } else {
            lockedThrowTargetId = -3;
            lockedThrowTargetName = "";
            lockedThrowTargetDist = 0.0f;
            lockedThrowTargetRace = "";
            throwCandidateIndex = -1;
            mc.player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), clientSoundVol(0.18f), 0.82f);
        }
    }

    private static void cycleGiveTarget(Minecraft mc, int step) {
        List<Player> candidates = listNearbyKoAllies(mc, 4.8);
        giveCandidateCount = candidates.size();
        if (candidates.size() <= 1) return;
        int curIdx = findPlayerIndex(candidates, giveTargetId);
        if (curIdx < 0) curIdx = 0;
        int nextIdx = Math.floorMod(curIdx + step, candidates.size());
        Player picked = candidates.get(nextIdx);
        if (picked.getId() != giveTargetId) {
            giveTargetId = picked.getId();
            giveTargetName = picked.getGameProfile().getName();
            giveTargetRace = getPlayerRace(picked);
            giveCandidateIndex = nextIdx;
            giveChargeTicks = 0;
            prevGiveChargeTicks = 0;
            mc.player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), clientSoundVol(0.22f), 1.55f);
        }
    }

    public static float getAllyHealthRatio(Player p) {
        if (p == null) return 1.0f;
        for (PartyPackets.HudMember m : PartyHudCache.current()) {
            if (p.getUUID().equals(m.id()) && m.maxHealth() > 0.0f) {
                return Mth.clamp(m.health() / m.maxHealth(), 0.0f, 1.0f);
            }
        }
        float maxHp = Math.max(1.0f, p.getMaxHealth());
        return Mth.clamp(p.getHealth() / maxHp, 0.0f, 1.0f);
    }

    public static boolean isInLocalParty(UUID id) {
        if (id == null) return false;
        if (PartyStatsCache.get(id) != null) return true;
        for (PartyPackets.HudMember m : PartyHudCache.current()) {
            if (id.equals(m.id())) return true;
        }
        return false;
    }

    private static LivingEntity raycastLivingTarget(Minecraft mc, double range) {
        Vec3 eye = mc.player.getEyePosition(1.0f);
        Vec3 look = mc.player.getViewVector(1.0f);
        Vec3 end = eye.add(look.scale(range));
        AABB box = mc.player.getBoundingBox().expandTowards(look.scale(range)).inflate(0.70);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(
                mc.player, eye, end, box,
                e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator() && e != mc.player,
                range * range
        );
        if (hit != null && hit.getEntity() instanceof LivingEntity le) {
            return le;
        }
        // Soft assist for party members in tight crosshair cone
        List<Player> nearbyPlayers = mc.level.getEntitiesOfClass(Player.class, box,
                p -> p != mc.player && p.isAlive() && !p.isSpectator() && isInLocalParty(p.getUUID()));
        Player bestParty = null;
        double bestScore = -1.0;
        for (Player cand : nearbyPlayers) {
            double dist = mc.player.distanceTo(cand);
            if (dist > range) continue;
            Vec3 to = cand.position().add(0.0, cand.getBbHeight() * 0.5, 0.0).subtract(eye).normalize();
            double dot = look.dot(to);
            boolean lowHp = getAllyHealthRatio(cand) < 0.35f;
            double minDot = lowHp ? 0.84 : 0.90;
            if (dot < minDot) continue;
            double score = dot + (lowHp ? 0.12 : 0.0);
            if (score > bestScore) {
                bestScore = score;
                bestParty = cand;
            }
        }
        return bestParty;
    }

    public static boolean isClientPlayerKnockedOut(Player p) {
        if (p == null) return false;
        if (p.hasEffect(MainEffects.KNOCKOUT.get())) return true;
        StatsData data = StatsProvider.get(StatsCapability.INSTANCE, p).orElse(null);
        if (data != null && data.getStatus() != null && data.getStatus().isKnockedDown()) return true;
        for (PartyPackets.HudMember m : PartyHudCache.current()) {
            if (p.getUUID().equals(m.id()) && m.health() <= 0.0f) return true;
        }
        return false;
    }

    private static boolean isClientPlayerStunned(Player p) {
        if (p == null) return false;
        StatsData data = StatsProvider.get(StatsCapability.INSTANCE, p).orElse(null);
        return data != null && data.getStatus() != null && data.getStatus().isStunned();
    }

    private static boolean isHeldFusionItem(ItemStack st) {
        if (st == null || st.isEmpty()) return false;
        var item = st.getItem();
        return item instanceof PothalaPairItem
                || item instanceof MediBugBeetleItem
                || item == MainItems.POTHALA_LEFT.get()
                || item == MainItems.POTHALA_RIGHT.get()
                || item == MainItems.GREEN_POTHALA_LEFT.get()
                || item == MainItems.GREEN_POTHALA_RIGHT.get();
    }

    private static boolean clientHasAnyThrowable(Player p) {
        if (p == null) return false;
        if (TeamworkConfig.ENABLE_FUSION_ITEM_THROW.get()) {
            if (isHeldFusionItem(p.getMainHandItem()) || isHeldFusionItem(p.getOffhandItem())) return true;
        }
        return clientHasAnySenzu(p);
    }

    private static byte detectClientThrowItemKind(Player p) {
        if (p != null && TeamworkConfig.ENABLE_FUSION_ITEM_THROW.get()) {
            ItemStack main = p.getMainHandItem();
            ItemStack off = p.getOffhandItem();
            ItemStack fusion = isHeldFusionItem(main) ? main : (isHeldFusionItem(off) ? off : ItemStack.EMPTY);
            if (!fusion.isEmpty()) {
                var item = fusion.getItem();
                if (item instanceof MediBugBeetleItem || item == MainItems.MEDI_BUG_BEETLE_PAIR.get()) {
                    return SenzuCatchPromptS2C.KIND_BEETLE;
                }
                return SenzuCatchPromptS2C.KIND_POTHARA;
            }
        }
        return SenzuCatchPromptS2C.KIND_SENZU;
    }

    private static Component itemKindLabel(byte kind) {
        if (kind == SenzuCatchPromptS2C.KIND_POTHARA) return Component.translatable("hud.dmz_teamwork.item_pothara");
        if (kind == SenzuCatchPromptS2C.KIND_BEETLE) return Component.translatable("hud.dmz_teamwork.item_beetle");
        return Component.translatable("hud.dmz_teamwork.item_senzu");
    }

    private static boolean clientHasAnySenzu(Player p) {
        if (p == null) return false;
        for (ItemStack st : p.getInventory().items) {
            if (isSenzuOrBag(st)) return true;
        }
        for (ItemStack st : p.getInventory().offhand) {
            if (isSenzuOrBag(st)) return true;
        }
        return false;
    }

    private static boolean isSenzuOrBag(ItemStack st) {
        if (st == null || st.isEmpty()) return false;
        if (st.getItem() instanceof SenzuBeanItem) return true;
        return st.getItem() instanceof SenzuBagItem && SenzuBagItem.getContentCount(st) > 0;
    }

    private static Player findAimedThrowTarget(Minecraft mc, double range) {
        if (mc.player == null || mc.level == null) return null;
        AABB box = mc.player.getBoundingBox().inflate(range);
        List<Player> list = mc.level.getEntitiesOfClass(Player.class, box,
                p -> p != mc.player && p.isAlive() && !p.isSpectator() && !isClientPlayerKnockedOut(p));
        if (list.isEmpty()) return null;

        Vec3 eye = mc.player.getEyePosition(1.0f);
        Vec3 look = mc.player.getViewVector(1.0f);
        Player best = null;
        double bestScore = -1.0;
        for (Player cand : list) {
            Vec3 toCand = cand.position().add(0.0, cand.getBbHeight() * 0.5, 0.0).subtract(eye);
            double dist = toCand.length();
            if (dist < 0.8 || dist > range) continue;
            double dot = look.dot(toCand.normalize());
            boolean inParty = isInLocalParty(cand.getUUID());
            boolean lowHpParty = inParty && getAllyHealthRatio(cand) < 0.35f;
            double minDot = lowHpParty ? 0.72 : 0.80;
            if (dot < minDot) continue;
            double partyBonus = inParty ? 0.65 : 0.0;
            double lowHpBonus = lowHpParty ? 0.45 : 0.0;
            double score = dot * 2.0 - (dist / range) * 0.4 + partyBonus + lowHpBonus;
            if (score > bestScore) {
                bestScore = score;
                best = cand;
            }
        }
        return best;
    }

    private static Player findNearbyKoAlly(Minecraft mc, double range) {
        if (mc.player == null || mc.level == null) return null;
        AABB box = mc.player.getBoundingBox().inflate(range);
        List<Player> list = mc.level.getEntitiesOfClass(Player.class, box,
                p -> p != mc.player && p.isAlive() && !p.isSpectator() && isClientPlayerKnockedOut(p));
        if (list.isEmpty()) return null;

        Vec3 eye = mc.player.getEyePosition(1.0f);
        Vec3 look = mc.player.getViewVector(1.0f);
        Player best = null;
        double bestScore = -999.0;
        for (Player cand : list) {
            double dist = mc.player.distanceTo(cand);
            if (dist > range) continue;
            Vec3 dir = cand.position().add(0.0, 0.5, 0.0).subtract(eye).normalize();
            double align = look.dot(dir);
            double partyBonus = isInLocalParty(cand.getUUID()) ? 1.25 : 0.0;
            double score = align * 2.0 + partyBonus - (dist / range);
            if (score > bestScore) {
                bestScore = score;
                best = cand;
            }
        }
        return best;
    }

    @SubscribeEvent
    public static void onRenderGuiOverlay(RenderGuiOverlayEvent.Post event) {
        if (event.getOverlay() != VanillaGuiOverlay.HOTBAR.type()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.renderDebug) return;

        GuiGraphics gg = event.getGuiGraphics();
        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();

        float partialTick = event.getPartialTick();

        if (dragonPulseTicks > 0) {
            float t = (dragonPulseTicks - partialTick) / (float) Math.max(1, dragonPulseMaxTicks);
            float envelope = Mth.sin(Mth.clamp(t, 0.0f, 1.0f) * Mth.PI);
            float atten = (mc.screen != null || isClientPlayerKnockedOut(mc.player)) ? 0.35f : 1.0f;
            int alpha = Math.round(envelope * 52.0f * atten);
            if (alpha > 1) {
                int col = (alpha << 24) | dragonPulseColorRgb;
                int border = 6;
                gg.fill(0, 0, sw, border, col);
                gg.fill(0, sh - border, sw, sh, col);
                gg.fill(0, border, border, sh - border, col);
                gg.fill(sw - border, border, sw, sh - border, col);
            }
        }

        // Ki Sense: off-screen directional indicator for downed party members in KO
        if (TeamworkConfig.ENABLE_KI_SENSE_COMBAT_MARKERS.get() && !isClientPlayerKnockedOut(mc.player)) {
            renderOffscreenKoIndicator(gg, mc, sw, sh, partialTick);
        }

        // Shift above WorldBossReviveOverlay if the player is currently casting a world boss revive
        int yOffset = ClientWorldBossState.Player.isCasting() ? 38 : 0;

        // Priority 1: Sleek, subtle Mid-air Catch Minigame Bar (XP-bar style, smooth interpolation & fade-in)
        if (remainingTicks > 0 && activeSenzuEntityId >= 0) {
            String keyName = TeamworkKeybinds.CATCH_SENZU.getTranslatedKeyMessage().getString().toUpperCase();
            String promptKey;
            int fillCol;
            int textCol;

            if (activeItemKind == SenzuCatchPromptS2C.KIND_POTHARA) {
                promptKey = "hud.dmz_teamwork.catch_prompt_pothara";
                fillCol = 0xFFFFD24C;
                textCol = 0xFFFFF0A8;
            } else if (activeItemKind == SenzuCatchPromptS2C.KIND_BEETLE) {
                promptKey = "hud.dmz_teamwork.catch_prompt_beetle";
                fillCol = 0xFFC5F244;
                textCol = 0xFFF3FFA6;
            } else {
                promptKey = "hud.dmz_teamwork.catch_prompt";
                fillCol = 0xFF3BF58C;
                textCol = 0xFFE2FFAD;
            }

            Component label = Component.translatable(promptKey, keyName, activeThrowerName)
                    .withStyle(Style.EMPTY.withFont(DMZ_FONT));

            float ratio = Mth.clamp((remainingTicks - partialTick) / (float) Math.max(1, totalTicks), 0.0f, 1.0f);
            float alpha = Mth.clamp((catchPromptAgeTicks + partialTick) / 3.5f, 0.0f, 1.0f);
            int barW = 112;
            int barH = 3;
            int barX = (sw - barW) / 2;
            int barY = sh - 42 - yOffset;

            drawSubtleSleekBar(gg, mc, label, barX, barY, barW, barH, ratio, fillCol, textCol, alpha);
            return;
        }

        // Priority 1.5: Sleek, subtle Throw Wind-up Bar (smooth interpolation, item name & ally race colors)
        if (throwCharging && throwChargeTicks > 0) {
            int maxCharge = Math.max(1, TeamworkConfig.SENZU_THROW_CHARGE_TICKS.get());
            float smoothTicks = prevThrowChargeTicks + (throwChargeTicks - prevThrowChargeTicks) * partialTick;
            float ratio = Mth.clamp(smoothTicks / (float) maxCharge, 0.0f, 1.0f);
            float alpha = Mth.clamp(smoothTicks / 3.5f, 0.0f, 1.0f);
            boolean ready = throwChargeTicks >= maxCharge;
            Component itemLabel = itemKindLabel(clientThrowItemKind);
            Component label;
            int fillCol;
            int textCol;
            String cycleHint = Component.translatable("hud.dmz_teamwork.cycle_hint").getString();
            if (lockedThrowTargetId >= 0 && !lockedThrowTargetName.isEmpty()) {
                String k = ready ? "hud.dmz_teamwork.throw_ready_target" : "hud.dmz_teamwork.throw_charging_target";
                String distStr = String.valueOf(Math.round(lockedThrowTargetDist));
                var baseLabel = Component.translatable(k, itemLabel, lockedThrowTargetName, distStr);
                if (clientThrowItemKind == SenzuCatchPromptS2C.KIND_SENZU && lockedThrowTargetHpPct < 95) {
                    baseLabel.append(Component.literal(" · " + lockedThrowTargetHpPct + "%"));
                }
                if (throwCandidateCount >= 1 && throwCandidateIndex >= 0) {
                    baseLabel.append(Component.literal(" [" + (throwCandidateIndex + 1) + "/" + throwCandidateCount + " · " + cycleHint + "]"));
                }
                label = baseLabel.withStyle(Style.EMPTY.withFont(DMZ_FONT));
                int[] raceCols = raceColors(lockedThrowTargetRace);
                fillCol = raceCols[0];
                textCol = raceCols[1];
            } else if (lockedThrowTargetId == -3) {
                var baseLabel = Component.translatable("hud.dmz_teamwork.throw_cancel");
                baseLabel.append(Component.literal(" [" + cycleHint + "]"));
                label = baseLabel.withStyle(Style.EMPTY.withFont(DMZ_FONT));
                fillCol = 0xFFFF5C70;
                textCol = 0xFFFFB8C0;
            } else {
                String k = ready ? "hud.dmz_teamwork.throw_ready_free" : "hud.dmz_teamwork.throw_charging_free";
                var baseLabel = Component.translatable(k, itemLabel);
                baseLabel.append(Component.literal(" [" + cycleHint + "]"));
                label = baseLabel.withStyle(Style.EMPTY.withFont(DMZ_FONT));
                fillCol = 0xFFFFD66B;
                textCol = 0xFFFFECB3;
            }

            int barW = 104;
            int barH = 3;
            int barX = (sw - barW) / 2;
            int barY = sh - 42 - yOffset;

            drawSubtleSleekBar(gg, mc, label, barX, barY, barW, barH, ratio, fillCol, textCol, alpha);
            return;
        }

        // Priority 1.75: Sleek, subtle Senzu Bean KO Delivery Progress Bar
        if (giveCharging && giveChargeTicks > 0 && !giveTargetName.isEmpty()) {
            int maxGiveCharge = Math.max(1, TeamworkConfig.SENZU_GIVE_CHARGE_TICKS.get());
            float smoothTicks = prevGiveChargeTicks + (giveChargeTicks - prevGiveChargeTicks) * partialTick;
            float ratio = Mth.clamp(smoothTicks / (float) maxGiveCharge, 0.0f, 1.0f);
            float alpha = Mth.clamp(smoothTicks / 3.5f, 0.0f, 1.0f);
            var baseGiveLabel = Component.translatable("hud.dmz_teamwork.giving_senzu", giveTargetName);
            if (giveCandidateCount >= 2 && giveCandidateIndex >= 0) {
                String cycleHint = Component.translatable("hud.dmz_teamwork.cycle_hint").getString();
                baseGiveLabel.append(Component.literal(" [" + (giveCandidateIndex + 1) + "/" + giveCandidateCount + " · " + cycleHint + "]"));
            }
            Component label = baseGiveLabel.withStyle(Style.EMPTY.withFont(DMZ_FONT));
            int[] raceCols = raceColors(giveTargetRace);

            int barW = 104;
            int barH = 3;
            int barX = (sw - barW) / 2;
            int barY = sh - 42 - yOffset;

            drawSubtleSleekBar(gg, mc, label, barX, barY, barW, barH, ratio, raceCols[0], raceCols[1], alpha);
            return;
        }

        // Priority 1.85: Sleek jade mini-bar while channeling Dende Ki Heal on an ally
        if (kiHealChannelTicks > 0 && kiHealTargetId >= 0 && !kiHealTargetName.isEmpty()) {
            int hpPct = Math.round(kiHealTargetHpRatio * 100.0f);
            Component label = Component.translatable("hud.dmz_teamwork.ki_healing_ally", kiHealTargetName, String.valueOf(hpPct))
                    .withStyle(Style.EMPTY.withFont(DMZ_FONT));
            float alpha = Mth.clamp((kiHealChannelTicks + partialTick) / 3.5f, 0.0f, 1.0f);
            int barW = 104;
            int barH = 3;
            int barX = (sw - barW) / 2;
            int barY = sh - 42 - yOffset;
            drawSubtleSleekBar(gg, mc, label, barX, barY, barW, barH, kiHealTargetHpRatio, 0xFF42F59B, 0xFFC4FFE0, alpha);
            return;
        }

        // Priority 2: Subtle contextual prompt when standing near a KO teammate or carrying one
        if (!isClientPlayerKnockedOut(mc.player)) {
            if (ClientCarryState.isCarrying(mc.player.getId())) {
                Player carriedPlayer = findCarriedPlayer(mc, mc.player.getId());
                if (carriedPlayer != null) {
                    boolean air = !mc.player.onGround() || ClientTeamworkAnimState.isPlayerFlying(mc.player);
                    Component hint;
                    if (air) {
                        hint = Component.translatable("hud.dmz_teamwork.carrying_status_air", carriedPlayer.getGameProfile().getName())
                                .withStyle(Style.EMPTY.withFont(DMZ_FONT));
                    } else {
                        String giveKey = TeamworkKeybinds.GIVE_SENZU.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT);
                        hint = Component.translatable("hud.dmz_teamwork.carrying_status_ground", carriedPlayer.getGameProfile().getName(), giveKey)
                                .withStyle(Style.EMPTY.withFont(DMZ_FONT));
                    }
                    gg.drawCenteredString(mc.font, hint, sw / 2, sh - 47 - yOffset, 0xCC9BEFFF);
                }
                return;
            }
            Player koTarget = findNearbyKoAlly(mc, 4.5);
            if (koTarget != null) {
                boolean hasSenzu = clientHasAnySenzu(mc.player);
                Component prompt;
                int textCol;
                if (hasSenzu) {
                    String giveKey = TeamworkKeybinds.GIVE_SENZU.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT);
                    prompt = Component.translatable("hud.dmz_teamwork.ko_dual_prompt", giveKey, koTarget.getGameProfile().getName())
                            .withStyle(Style.EMPTY.withFont(DMZ_FONT));
                    textCol = 0xFF9BFFBF;
                } else {
                    prompt = Component.translatable("hud.dmz_teamwork.carry_ko_prompt", koTarget.getDisplayName())
                            .withStyle(Style.EMPTY.withFont(DMZ_FONT));
                    textCol = 0xFFA6ECFF;
                }
                gg.drawCenteredString(mc.font, prompt, sw / 2, sh - 47 - yOffset, textCol);
            }
        }
    }

    private static Player findCarriedPlayer(Minecraft mc, int carrierId) {
        if (mc.level == null) return null;
        for (Player p : mc.level.players()) {
            if (ClientCarryState.getCarrierFor(p.getId()) == carrierId) {
                return p;
            }
        }
        return null;
    }

    private static void renderOffscreenKoIndicator(GuiGraphics gg, Minecraft mc, int sw, int sh, float partialTick) {
        if (mc.player == null || mc.level == null) return;
        Player nearestKo = null;
        double nearestDistSq = 64.0 * 64.0;
        int totalKoCount = 0;
        for (Player p : mc.level.players()) {
            if (p == mc.player || !p.isAlive() || p.isSpectator()) continue;
            if (!isInLocalParty(p.getUUID())) continue;
            if (!isClientPlayerKnockedOut(p)) continue;
            if (ClientCarryState.isBeingCarried(p.getId())) continue;
            double dSq = mc.player.distanceToSqr(p);
            if (dSq <= 64.0 * 64.0) {
                totalKoCount++;
                if (dSq < nearestDistSq) {
                    nearestDistSq = dSq;
                    nearestKo = p;
                }
            }
        }
        if (nearestKo == null) {
            renderOffscreenPingIndicator(gg, mc, sw, sh, partialTick);
            return;
        }

        Vec3 look = mc.player.getViewVector(partialTick);
        Vec3 toAlly = nearestKo.getPosition(partialTick).subtract(mc.player.getPosition(partialTick));
        double horizLen = Math.hypot(toAlly.x, toAlly.z);
        double lookLen = Math.hypot(look.x, look.z);
        if (horizLen < 1.5 || lookLen < 0.001) return;

        double nx = toAlly.x / horizLen;
        double nz = toAlly.z / horizLen;
        double lx = look.x / lookLen;
        double lz = look.z / lookLen;
        double forwardDot = lx * nx + lz * nz;

        // Only show edge arrow when the KO teammate is outside your forward ~55-degree view cone
        if (forwardDot >= 0.58) return;

        // Cross product Y (lx * nz - lz * nx): > 0 means to the right, < 0 means to the left
        double side = lx * nz - lz * nx;
        boolean onRight = side >= 0.0;
        int distMeters = (int) Math.round(Math.sqrt(nearestDistSq));
        String arrow = onRight ? " ▶" : "◀ ";
        String extraKo = totalKoCount > 1 ? (" (+" + (totalKoCount - 1) + ")") : "";
        String text = onRight
                ? "[KO] " + nearestKo.getGameProfile().getName() + " (" + distMeters + "m)" + extraKo + arrow
                : arrow + "[KO] " + nearestKo.getGameProfile().getName() + " (" + distMeters + "m)" + extraKo;
        Component badge = Component.literal(text).withStyle(Style.EMPTY.withFont(DMZ_FONT));

        float pulse = 0.72f + 0.28f * Mth.sin((mc.player.tickCount + partialTick) * 0.28f);
        int textCol = scaleAlpha(0xFFFF6B81, pulse);
        int bgCol = scaleAlpha(0x661A0A0E, pulse);
        int tw = mc.font.width(badge);
        int x = onRight ? (sw - tw - 12) : 12;
        int y = sh / 2 - 6;

        gg.fill(x - 4, y - 3, x + tw + 4, y + 11, bgCol);
        gg.drawString(mc.font, badge, x, y, textCol, true);
    }

    private static void renderOffscreenPingIndicator(GuiGraphics gg, Minecraft mc, int sw, int sh, float partialTick) {
        if (mc.player == null || mc.level == null || ACTIVE_PINGS.isEmpty()) return;
        Player pingedPlayer = null;
        byte pingType = 0;
        double bestDistSq = 64.0 * 64.0;
        for (Player p : mc.level.players()) {
            if (p == mc.player || !p.isAlive() || p.isSpectator()) continue;
            byte pt = getActivePingType(p.getId());
            if (pt == 0) continue;
            double dSq = mc.player.distanceToSqr(p);
            if (dSq < bestDistSq) {
                bestDistSq = dSq;
                pingedPlayer = p;
                pingType = pt;
            }
        }
        if (pingedPlayer == null) return;

        Vec3 look = mc.player.getViewVector(partialTick);
        Vec3 toAlly = pingedPlayer.getPosition(partialTick).subtract(mc.player.getPosition(partialTick));
        double horizLen = Math.hypot(toAlly.x, toAlly.z);
        double lookLen = Math.hypot(look.x, look.z);
        if (horizLen < 1.5 || lookLen < 0.001) return;

        double nx = toAlly.x / horizLen;
        double nz = toAlly.z / horizLen;
        double lx = look.x / lookLen;
        double lz = look.z / lookLen;
        if ((lx * nx + lz * nz) >= 0.58) return;

        boolean onRight = (lx * nz - lz * nx) >= 0.0;
        int distMeters = (int) Math.round(Math.sqrt(bestDistSq));
        String tagKey = pingType == CombatPingC2S.PING_SENZU
                ? "hud.dmz_teamwork.ping_tag_senzu"
                : (pingType == CombatPingC2S.PING_KO ? "hud.dmz_teamwork.ping_tag_ko" : "hud.dmz_teamwork.ping_tag_hurt");
        String tag = Component.translatable(tagKey).getString();
        String arrow = onRight ? " ▶" : "◀ ";
        String text = onRight
                ? tag + " " + pingedPlayer.getGameProfile().getName() + " (" + distMeters + "m)" + arrow
                : arrow + tag + " " + pingedPlayer.getGameProfile().getName() + " (" + distMeters + "m)";
        Component badge = Component.literal(text).withStyle(Style.EMPTY.withFont(DMZ_FONT));

        float pulse = 0.72f + 0.28f * Mth.sin((mc.player.tickCount + partialTick) * 0.30f);
        int baseCol = pingType == CombatPingC2S.PING_SENZU ? 0xFF5CFF9B
                : (pingType == CombatPingC2S.PING_KO ? 0xFFFF6B81 : 0xFFFFCA4F);
        int textCol = scaleAlpha(baseCol, pulse);
        int bgCol = scaleAlpha(0x660E1418, pulse);
        int tw = mc.font.width(badge);
        int x = onRight ? (sw - tw - 12) : 12;
        int y = sh / 2 - 6;

        gg.fill(x - 4, y - 3, x + tw + 4, y + 11, bgCol);
        gg.drawString(mc.font, badge, x, y, textCol, true);
    }

    private static String getPlayerRace(Player p) {
        if (p == null) return "";
        StatsData data = StatsProvider.get(StatsCapability.INSTANCE, p).orElse(null);
        if (data != null && data.getCharacter() != null && data.getCharacter().getRace() != null) {
            return data.getCharacter().getRace().toLowerCase(Locale.ROOT);
        }
        return "";
    }

    private static int[] raceColors(String raceLower) {
        if (raceLower == null || raceLower.isEmpty()) return new int[]{0xFF42E8FF, 0xFFB8F7FF};
        if (raceLower.contains("bio")) return new int[]{0xFF3BF56A, 0xFFB8FFC8};       // Bioandroid: Verde
        if (raceLower.contains("majin")) return new int[]{0xFFFF70C8, 0xFFFFC4E8};     // Majin: Rosado
        if (raceLower.contains("glind")) return new int[]{0xFFB06BFF, 0xFFE0C2FF};     // Glind: Morado
        if (raceLower.contains("saiyan")) return new int[]{0xFFFFD24C, 0xFFFFF0A8};    // Saiyan: Dorado
        if (raceLower.contains("frost")) return new int[]{0xFFF2F6FF, 0xFFFFFFFF};     // Frost Demon: Blanco
        if (raceLower.contains("human")) return new int[]{0xFF42E8FF, 0xFFB8F7FF};     // Humano: Celeste
        if (raceLower.contains("namek")) return new int[]{0xFF2EE68A, 0xFFA8FFD6};     // Namekian: Verde esmeralda
        return new int[]{0xFF42E8FF, 0xFFB8F7FF};
    }

    private static int scaleAlpha(int argb, float alpha) {
        int baseA = (argb >>> 24) & 0xFF;
        int scaledA = Math.max(4, Math.min(255, Math.round(baseA * alpha)));
        return (scaledA << 24) | (argb & 0x00FFFFFF);
    }

    private static void drawSubtleSleekBar(
            GuiGraphics gg, Minecraft mc, Component label,
            int barX, int barY, int barW, int barH,
            float ratio, int fillCol, int textCol, float alpha
    ) {
        if (alpha <= 0.04f) return;

        // Subtle floating label above the thin bar (with vanilla drop shadow, no bulky background box)
        gg.drawCenteredString(mc.font, label, barX + barW / 2, barY - 11, scaleAlpha(textCol, alpha));

        // 1px soft dark outline + translucent track (XP-bar inspired)
        gg.fill(barX - 1, barY - 1, barX + barW + 1, barY + barH + 1, scaleAlpha(0x7A000000, alpha));
        gg.fill(barX, barY, barX + barW, barY + barH, scaleAlpha(0x55141A1E, alpha));

        int fillW = (int) (barW * ratio);
        if (fillW > 0) {
            gg.fill(barX, barY, barX + fillW, barY + barH, scaleAlpha(fillCol, alpha));
            // 1px bright top highlight for a crisp modern look
            gg.fill(barX, barY, barX + fillW, barY + 1, scaleAlpha(0x55FFFFFF, alpha));
        }
    }
}
