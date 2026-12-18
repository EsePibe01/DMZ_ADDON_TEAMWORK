package com.esepibe.dmzteamwork.client;

import com.dragonminez.client.animation.IPlayerAnimatable;
import com.dragonminez.client.events.FlySkillEvent;
import com.dragonminez.common.stats.StatsCapability;
import com.dragonminez.common.stats.StatsData;
import com.dragonminez.common.stats.StatsProvider;
import com.esepibe.dmzteamwork.DmzTeamworkMod;
import com.esepibe.dmzteamwork.config.TeamworkConfig;
import com.esepibe.dmzteamwork.network.TeamworkActionAnimS2C;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Mod.EventBusSubscriber(modid = DmzTeamworkMod.MOD_ID, value = Dist.CLIENT)
public final class ClientTeamworkAnimState {

    public record ActionSnapshot(byte type, float progress, float envelope) {}

    private static final class ActiveAction {
        final byte type;
        final int totalTicks;
        final String dmzAnimName;
        final boolean hold;
        int ageTicks = 0;

        ActiveAction(byte type, int totalTicks, String dmzAnimName, boolean hold) {
            this.type = type;
            this.totalTicks = totalTicks;
            this.dmzAnimName = dmzAnimName;
            this.hold = hold;
        }
    }

    private static final Map<Integer, ActiveAction> ACTIONS = new ConcurrentHashMap<>();
    private static final Set<Integer> ACTIVE_CARRY_ANIM_IDS = new HashSet<>();

    private ClientTeamworkAnimState() {}

    private static String safeAnim(String configured, String fallback) {
        return (configured != null && !configured.isBlank()) ? configured.trim() : fallback;
    }

    public static boolean isPlayerFlying(Entity e) {
        if (e instanceof IPlayerAnimatable anim && anim.dragonminez$isFlying()) return true;
        if (e instanceof Player p) {
            if (p.getAbilities().flying || p.isFallFlying()) return true;
            if (!p.onGround()) {
                try {
                    StatsData data = StatsProvider.get(StatsCapability.INSTANCE, p).orElse(null);
                    if (data != null && data.getSkills() != null && data.getSkills().isSkillActive("fly")) {
                        return true;
                    }
                } catch (Throwable ignored) {
                }
            }
            try {
                if (p instanceof AbstractClientPlayer acp && FlySkillEvent.getInstance().isFlyingFast(acp)) return true;
            } catch (Throwable ignored) {
            }
        }
        return false;
    }

    private static String resolveDmzAnimName(Entity e, byte actionType) {
        boolean flying = isPlayerFlying(e);
        return switch (actionType) {
            case TeamworkActionAnimS2C.ACTION_THROW_WINDUP -> flying ? "ki.kienzan_cast" : "base.charge_light_punch";
            case TeamworkActionAnimS2C.ACTION_THROW_SENZU -> flying ? "ki.kienzan_fire" : "base.charge_light_punch_fire";
            case TeamworkActionAnimS2C.ACTION_CATCH_ITEM -> "ki.hellzone_grenade_clench";
            case TeamworkActionAnimS2C.ACTION_GIVE_SENZU, TeamworkActionAnimS2C.ACTION_GIVE_WINDUP -> safeAnim(TeamworkConfig.GIVE_SENZU_ANIMATION.get(), "ki.bigbang_cast");
            case TeamworkActionAnimS2C.ACTION_CARRY_CAST -> "ki.barrier_cast";
            case TeamworkActionAnimS2C.ACTION_KI_HEAL -> "ki.finalflash_fire";
            default -> "";
        };
    }

    public static void triggerAction(int playerId, byte actionType, int durationTicks) {
        if (playerId < 0 || durationTicks <= 0) return;
        Minecraft mc = Minecraft.getInstance();
        Entity e = mc.level != null ? mc.level.getEntity(playerId) : null;
        String animName = resolveDmzAnimName(e, actionType);
        boolean hold = actionType == TeamworkActionAnimS2C.ACTION_THROW_WINDUP || actionType == TeamworkActionAnimS2C.ACTION_GIVE_WINDUP || actionType == TeamworkActionAnimS2C.ACTION_KI_HEAL;

        ActiveAction existing = ACTIONS.get(playerId);
        boolean isSameOngoing = existing != null && existing.type == actionType && existing.dmzAnimName.equals(animName);
        ACTIONS.put(playerId, new ActiveAction(actionType, durationTicks, animName, hold));

        if (!isSameOngoing && e instanceof IPlayerAnimatable anim && !animName.isEmpty()) {
            anim.dragonminez$playKiAnimation(animName, hold);
        } else if (isSameOngoing && hold && e instanceof IPlayerAnimatable anim && !animName.isEmpty()) {
            // Re-assert if DMZ flight or movement cleared the held wind-up animation
            String cur = anim.dragonminez$getCurrentKiAnimation();
            if (cur == null || !cur.equals(animName)) {
                anim.dragonminez$playKiAnimation(animName, true);
            }
        }
    }

    public static void cancelAction(int playerId, byte actionType) {
        ActiveAction existing = ACTIONS.get(playerId);
        if (existing != null && existing.type == actionType) {
            ACTIONS.remove(playerId);
            if (!ClientCarryState.isBeingCarried(playerId)) {
                stopNativeDmzAnim(playerId);
            }
        }
    }

    private static void stopNativeDmzAnim(int playerId) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Entity e = mc.level.getEntity(playerId);
        if (e instanceof IPlayerAnimatable anim) {
            anim.dragonminez$stopKiAnimation();
        }
    }

    public static void clear() {
        ACTIONS.clear();
        ACTIVE_CARRY_ANIM_IDS.clear();
    }

    public static ActionSnapshot getActionSnapshot(int playerId, float partialTick) {
        ActiveAction a = ACTIONS.get(playerId);
        if (a == null) return null;
        float p = Mth.clamp((a.ageTicks + partialTick) / (float) Math.max(1, a.totalTicks), 0.0f, 1.0f);
        float env = a.hold ? 1.0f : Mth.sin(p * Mth.PI);
        return new ActionSnapshot(a.type, p, env);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused() || mc.level == null) return;

        // 1. Tick one-shot action animations and stop DMZ Ki animation cleanly on finish
        if (!ACTIONS.isEmpty()) {
            Iterator<Map.Entry<Integer, ActiveAction>> it = ACTIONS.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<Integer, ActiveAction> entry = it.next();
                ActiveAction a = entry.getValue();
                a.ageTicks++;
                int id = entry.getKey();
                if (a.ageTicks >= a.totalTicks) {
                    it.remove();
                    if (!ClientCarryState.isBeingCarried(id)) {
                        stopNativeDmzAnim(id);
                    }
                } else if (a.hold && !a.dmzAnimName.isEmpty()) {
                    // Keep held animations (Throw windup, Give Senzu, Dende Ki Heal) synced even while flying!
                    Entity ent = mc.level.getEntity(id);
                    if (ent instanceof IPlayerAnimatable anim) {
                        String cur = anim.dragonminez$getCurrentKiAnimation();
                        if (cur == null || !cur.equals(a.dmzAnimName)) {
                            anim.dragonminez$playKiAnimation(a.dmzAnimName, true);
                        }
                    }
                }
            }
        }

        // 2. Maintain native DMZ animations for carrying & carried KO players (re-asserting if flight/movement clears them)
        Set<Integer> seenPlayerIds = new HashSet<>();
        for (Player p : mc.level.players()) {
            int id = p.getId();
            seenPlayerIds.add(id);
            if (!(p instanceof IPlayerAnimatable anim)) continue;

            boolean carried = ClientCarryState.isBeingCarried(id);

            // Only apply faint pose to the KO teammate; let the carrier's native walk/run/fly animations flow naturally!
            if (carried) {
                String desiredAnim = "base.faint_horizontal";
                boolean added = ACTIVE_CARRY_ANIM_IDS.add(id);
                String cur = anim.dragonminez$getCurrentKiAnimation();
                if (added || cur == null || !cur.equals(desiredAnim)) {
                    anim.dragonminez$playKiAnimation(desiredAnim, true);
                }
            } else if (ACTIVE_CARRY_ANIM_IDS.remove(id)) {
                if (!ACTIONS.containsKey(id)) {
                    anim.dragonminez$stopKiAnimation();
                }
            }
        }
        ACTIVE_CARRY_ANIM_IDS.removeIf(id -> !seenPlayerIds.contains(id));
    }
}
