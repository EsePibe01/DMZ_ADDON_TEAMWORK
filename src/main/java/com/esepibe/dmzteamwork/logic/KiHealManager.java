package com.esepibe.dmzteamwork.logic;

import com.dragonminez.common.combat.HealContext;
import com.dragonminez.common.init.MainParticles;
import com.dragonminez.common.init.MainSounds;
import com.dragonminez.common.network.NetworkHandler;
import com.dragonminez.common.network.S2C.StatsSyncS2C;
import com.dragonminez.common.quest.PartyManager;
import com.dragonminez.server.world.worldboss.WorldBossManager;
import com.dragonminez.common.stats.StatsCapability;
import com.dragonminez.common.stats.StatsData;
import com.dragonminez.common.stats.StatsProvider;
import com.dragonminez.common.stats.character.Cooldowns;
import com.dragonminez.server.util.BabaReviveService;
import com.esepibe.dmzteamwork.config.TeamworkConfig;
import com.esepibe.dmzteamwork.event.TeamworkDmzEvents;
import com.esepibe.dmzteamwork.network.TeamworkActionAnimS2C;
import com.esepibe.dmzteamwork.network.TeamworkNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import org.joml.Vector3f;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class KiHealManager {

    private record ClassHealProfile(
            double healMult,
            double kiCostMult,
            double cooldownMult,
            double kiToHpRatio,
            double staminaBonusRatio
    ) {}

    // Balanced specifically around DragonMineZ 2.2.1 where players heavily prioritize leveling Ki (ENE/PWR):
    // Cleric       -> Dedicated Healer/Support: best heal & conversion, lowest Ki cost & CD, +8% stamina pulse
    // Spiritualist -> Offensive Ki specialist: strong Ki efficiency, clearly below Cleric in pure healing
    // Paladin      -> Protective hybrid: solid heal & slight stamina support
    // Unversed     -> Ki/Physical hybrid: slightly above baseline
    // MartialArtist-> Technique fighter: below baseline, higher cost/CD
    // Warrior      -> Melee fighter: emergency heal only
    // Tank         -> Frontline defender: weak outgoing heal (receives +25% incoming heal via DMZ TankPassive)
    // Berserker    -> Rage bruiser: weakest outgoing heal & highest cost
    // +5% buffed across every class; classes with higher Ki mastery heal significantly more & spend less Ki
    private static final ClassHealProfile PROFILE_CLERIC         = new ClassHealProfile(1.84, 0.72, 0.75, 1.52, 0.08);
    private static final ClassHealProfile PROFILE_SPIRITUALIST   = new ClassHealProfile(1.42, 0.82, 0.90, 1.16, 0.00);
    private static final ClassHealProfile PROFILE_PALADIN        = new ClassHealProfile(1.21, 0.98, 1.00, 1.00, 0.03);
    private static final ClassHealProfile PROFILE_UNVERSED       = new ClassHealProfile(1.16, 0.95, 1.00, 0.95, 0.00);
    private static final ClassHealProfile PROFILE_MARTIAL_ARTIST = new ClassHealProfile(0.95, 1.08, 1.15, 0.79, 0.00);
    private static final ClassHealProfile PROFILE_WARRIOR        = new ClassHealProfile(0.84, 1.15, 1.15, 0.71, 0.00);
    private static final ClassHealProfile PROFILE_TANK           = new ClassHealProfile(0.74, 1.25, 1.30, 0.63, 0.00);
    private static final ClassHealProfile PROFILE_BERSERKER      = new ClassHealProfile(0.68, 1.30, 1.30, 0.58, 0.00);

    private static final Map<UUID, Long> COOLDOWN_UNTIL_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> CHANNEL_PULSE_COUNTER = new ConcurrentHashMap<>();

    private KiHealManager() {}

    public static void clearPlayer(UUID playerId) {
        if (playerId != null) {
            COOLDOWN_UNTIL_TICK.remove(playerId);
            CHANNEL_PULSE_COUNTER.remove(playerId);
        }
    }

    public static void clearAll() {
        COOLDOWN_UNTIL_TICK.clear();
        CHANNEL_PULSE_COUNTER.clear();
    }

    public static void purgeExpiredData(long nowTick) {
        if (!COOLDOWN_UNTIL_TICK.isEmpty()) {
            COOLDOWN_UNTIL_TICK.entrySet().removeIf(e -> {
                if (nowTick >= e.getValue() + 40L) {
                    CHANNEL_PULSE_COUNTER.remove(e.getKey());
                    return true;
                }
                return false;
            });
        }
    }

    public static Component buildStatusSummary(ServerPlayer player) {
        StatsData data = StatsProvider.get(StatsCapability.INSTANCE, player).orElse(null);
        String cls = (data != null && data.getCharacter() != null && data.getCharacter().getCharacterClass() != null)
                ? data.getCharacter().getCharacterClass() : "warrior";
        String race = (data != null && data.getCharacter() != null && data.getCharacter().getRace() != null)
                ? data.getCharacter().getRace() : "human";
        ClassHealProfile p = resolveProfile(data, cls.toLowerCase(Locale.ROOT));
        double raceMult = resolveRaceHealBonus(race.toLowerCase(Locale.ROOT));
        double healPct = Math.min(TeamworkConfig.KI_HEAL_MAX_HP_PERCENT_CAP.get(),
                TeamworkConfig.KI_HEAL_BASE_HP_PERCENT.get() * p.healMult() * raceMult) * 100.0;
        double kiPct = TeamworkConfig.KI_HEAL_KI_COST_PERCENT.get() * p.kiCostMult() * 0.35 * 100.0;
        double pulseSec = Math.max(8, (int) Math.round((TeamworkConfig.KI_HEAL_COOLDOWN_TICKS.get() / 4.0) * p.cooldownMult())) / 20.0;
        return Component.literal(String.format(
                "[DMZ Teamwork] Clase: %s | Raza: %s (x%.2f) | Curación Ki: %.1f%% PS/pulso (máx %.0f%%) | Costo: %.1f%% Ki/pulso | Pulso: %.2fs",
                cls, race, raceMult, healPct, TeamworkConfig.KI_HEAL_MAX_HP_PERCENT_CAP.get() * 100.0,
                kiPct, pulseSec
        )).withStyle(ChatFormatting.AQUA);
    }

    private static boolean isHostileTarget(LivingEntity target) {
        if (target instanceof Monster || target instanceof Enemy) return true;
        if (target instanceof Mob mob && mob.getTarget() instanceof Player) return true;
        String clsName = target.getClass().getName().toLowerCase(Locale.ROOT);
        return clsName.contains("worldboss") || clsName.contains("dbsagas") || clsName.contains("redribbon")
                || clsName.contains("evilclone") || clsName.contains("celljr") || clsName.contains("bandit");
    }

    public static void tryKiHeal(ServerPlayer healer, int targetEntityId) {
        if (!TeamworkConfig.ENABLE_KI_HEALING.get()) return;
        if (healer == null || healer.isSpectator() || !healer.isAlive() || healer.isDeadOrDying() || KnockoutHelper.isPlayerKnockedOut(healer)) return;
        if (TeamworkCarryManager.isCarrying(healer.getUUID()) || TeamworkCarryManager.isBeingCarried(healer.getUUID())) return;
        if (!(healer.level() instanceof ServerLevel sl)) return;

        Entity rawTarget = sl.getEntity(targetEntityId);
        if (!(rawTarget instanceof LivingEntity target) || target == healer || !target.isAlive() || target.isDeadOrDying()) return;

        // Never heal hostile monsters, bosses, or aggressive DMZ enemies
        if (isHostileTarget(target)) return;

        // If healer is in a Party, never accidentally heal enemy/non-party players (PvP/Tournaments)
        if (target instanceof ServerPlayer spTarget && TeamworkConfig.ONLY_HEAL_PARTY_PLAYERS.get()) {
            if (PartyManager.isInParty(healer) && !PartyManager.areInSameParty(healer, spTarget) && !WorldBossManager.areTruceAllies(healer.getUUID(), spTarget.getUUID(), sl.getGameTime())) {
                return;
            }
        }

        double maxRange = TeamworkConfig.KI_HEAL_RANGE.get() + 1.0;
        if (healer.distanceToSqr(target) > maxRange * maxRange) return;

        long now = sl.getServer().getTickCount();
        long readyAt = COOLDOWN_UNTIL_TICK.getOrDefault(healer.getUUID(), 0L);
        if (now < readyAt) {
            return;
        }

        if (target.getHealth() >= target.getMaxHealth() - 0.01f) {
            healer.displayClientMessage(Component.translatable("message.dmz_teamwork.ki_heal_full", target.getDisplayName()).withStyle(ChatFormatting.GRAY), true);
            return;
        }

        StatsData healerData = StatsProvider.get(StatsCapability.INSTANCE, healer).orElse(null);
        if (healerData == null || healerData.getResources() == null) return;
        if (healerData.getStatus() != null && (healerData.getStatus().isStunned() || healerData.getStatus().isBlocking())) return;

        // Respect DragonMineZ healing-block debuffs on player targets
        StatsData targetData = (target instanceof Player p)
                ? StatsProvider.get(StatsCapability.INSTANCE, p).orElse(null)
                : null;
        if (targetData != null) {
            try {
                if (BabaReviveService.isHealingBlocked(targetData)) {
                    healer.displayClientMessage(Component.translatable("message.dmz_teamwork.ki_heal_blocked").withStyle(ChatFormatting.RED), true);
                    return;
                }
            } catch (Throwable ignored) {
            }
        }

        String charClass = "";
        String raceName = "";
        if (healerData.getCharacter() != null) {
            if (healerData.getCharacter().getCharacterClass() != null) {
                charClass = healerData.getCharacter().getCharacterClass().toLowerCase(Locale.ROOT);
            }
            if (healerData.getCharacter().getRace() != null) {
                raceName = healerData.getCharacter().getRace().toLowerCase(Locale.ROOT);
            }
        }

        ClassHealProfile profile = resolveProfile(healerData, charClass);

        // 1. Real resource cost: percentage-based Ki + small Stamina cost so high Ki pools never make healing free
        float maxEnergy = Math.max(1.0f, healerData.getMaxEnergy());
        float kiCostRatio = (float) (TeamworkConfig.KI_HEAL_KI_COST_PERCENT.get() * profile.kiCostMult() * 0.35);
        float kiCost = Math.max(10.0f, maxEnergy * kiCostRatio);

        if (healerData.getResources().getCurrentEnergy() < kiCost) {
            healer.displayClientMessage(Component.translatable("message.dmz_teamwork.ki_heal_no_ki").withStyle(ChatFormatting.RED), true);
            return;
        }

        float maxStamina = Math.max(1.0f, healerData.getMaxStamina());
        float staminaCost = (float) (maxStamina * TeamworkConfig.KI_HEAL_STAMINA_COST_PERCENT.get() * 0.25);
        if (staminaCost > 0.0f && healerData.getResources().getCurrentStamina() < staminaCost) {
            healer.displayClientMessage(Component.translatable("message.dmz_teamwork.ki_heal_no_stamina").withStyle(ChatFormatting.RED), true);
            return;
        }

        // 2. Diminishing logarithmic KiPower bonus: capped at +12% even at 1,000,000+ KiPower
        double kiPower = healerData.getStats() != null ? Math.max(1, healerData.getStats().getKiPower()) : 1;
        double statBonus = 1.0 + Math.min(0.12, Math.log10(kiPower) * 0.02);
        double raceBonus = resolveRaceHealBonus(raceName);

        // 4. In-combat dampening when target is actively taking/dealing combat damage
        double combatMult = 1.0;
        if (targetData != null && targetData.getCooldowns() != null) {
            try {
                if (targetData.getCooldowns().hasCooldown(Cooldowns.COMBAT)) {
                    combatMult = TeamworkConfig.KI_HEAL_IN_COMBAT_MULTIPLIER.get();
                }
            } catch (Throwable ignored) {
            }
        }

        // 5. Dual-Anchor Balance Cap:
        //    - Anchor A: Strict percentage of target's Max HP (prevents endgame Ki from making Senzu obsolete)
        //    - Anchor B: Healer's actual Ki invested * class conversion ratio (prevents level-1 players full-healing endgame tanks)
        double basePct = TeamworkConfig.KI_HEAL_BASE_HP_PERCENT.get();
        double maxPctCap = TeamworkConfig.KI_HEAL_MAX_HP_PERCENT_CAP.get();
        double effectivePct = Math.min(maxPctCap, basePct * profile.healMult() * statBonus * raceBonus);

        double targetBasedHeal = target.getMaxHealth() * effectivePct;
        double healerPowerCap = (kiCost * profile.kiToHpRatio() * statBonus * raceBonus * 2.5) + 6.0;
        double anchoredHeal = Math.min(targetBasedHeal, healerPowerCap);

        float healAmount = Math.max(2.0f, (float) (anchoredHeal * combatMult));

        float beforeHp = target.getHealth();
        final float finalHeal = healAmount;
        // Native DMZ ally heal hook: integrates with World Boss contribution, Tank passive & healing reduction debuffs
        HealContext.asAllyHeal(healer, target, () -> target.heal(finalHeal));
        float actualHealed = Math.max(0.0f, target.getHealth() - beforeHp);
        if (actualHealed <= 0.01f) return;

        int pulseNum = (now - readyAt > 24L)
                ? 1
                : CHANNEL_PULSE_COUNTER.getOrDefault(healer.getUUID(), 0) + 1;
        CHANNEL_PULSE_COUNTER.put(healer.getUUID(), pulseNum);

        // Support classes (Cleric / Paladin) also restore a clean stamina pulse
        if (profile.staminaBonusRatio() > 0.0 && targetData != null && targetData.getResources() != null) {
            float stmGain = (float) (targetData.getMaxStamina() * profile.staminaBonusRatio() * 0.50);
            targetData.getResources().addStamina(stmGain);
        }

        // Consume Ki & Stamina continuously per pulse
        healerData.getResources().removeEnergy(kiCost);
        if (staminaCost > 0.0f) {
            healerData.getResources().removeStamina(staminaCost);
        }

        int pulseCdTicks = Math.max(8, (int) Math.round((TeamworkConfig.KI_HEAL_COOLDOWN_TICKS.get() / 4.0) * profile.cooldownMult()));
        COOLDOWN_UNTIL_TICK.put(healer.getUUID(), now + pulseCdTicks);

        NetworkHandler.sendToTrackingEntityAndSelf(new StatsSyncS2C(healer), healer);
        if (target instanceof ServerPlayer spTarget) {
            NetworkHandler.sendToTrackingEntityAndSelf(new StatsSyncS2C(spTarget), spTarget);
            spTarget.displayClientMessage(Component.translatable("message.dmz_teamwork.ki_heal_received", healer.getDisplayName(), String.valueOf(Math.round(actualHealed))).withStyle(ChatFormatting.GREEN), true);
        }

        healer.displayClientMessage(Component.translatable("message.dmz_teamwork.ki_heal_sent", target.getDisplayName(), String.valueOf(Math.round(actualHealed)), String.valueOf(Math.round(kiCost))).withStyle(ChatFormatting.AQUA), true);

        // Sync Dende-style dual-palm Ki healing pose to nearby players
        TeamworkNetwork.sendToTrackingAndSelf(healer, new TeamworkActionAnimS2C(healer.getId(), TeamworkActionAnimS2C.ACTION_KI_HEAL, pulseCdTicks + 6));

        // Soft, serene Dende-inspired Namekian healing audio (plays smoothly every 2nd pulse while channeling)
        if (pulseNum % 2 == 1) {
            if (MainSounds.AURA_START.get() != null) {
                sl.playSound(null, healer.getX(), healer.getY() + 1.0, healer.getZ(), MainSounds.AURA_START.get(), SoundSource.PLAYERS, TeamworkDmzEvents.soundVol(0.22f), 1.55f);
            }
            if (MainSounds.KI_BEAM_CHARGE.get() != null) {
                sl.playSound(null, target.getX(), target.getY() + 1.0, target.getZ(), MainSounds.KI_BEAM_CHARGE.get(), SoundSource.PLAYERS, TeamworkDmzEvents.soundVol(0.12f), 1.50f);
            }
            sl.playSound(null, target.getX(), target.getY() + 1.0, target.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, TeamworkDmzEvents.soundVol(0.26f), 1.40f);
        }

        TeamworkSessionStats.recordKiHeal(healer);

        // Soft, delicate Dende-style jade & pale-white healing light stream
        DustParticleOptions dendeJade = new DustParticleOptions(new Vector3f(0.42f, 1.0f, 0.74f), 0.75f);
        DustParticleOptions dendeMist = new DustParticleOptions(new Vector3f(0.84f, 1.0f, 0.94f), 0.58f);
        Vec3 streamStart = healer.getEyePosition().add(0.0, -0.22, 0.0).add(healer.getLookAngle().scale(0.45));
        Vec3 streamEnd = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0);
        sl.sendParticles(dendeMist, streamStart.x, streamStart.y, streamStart.z, 4, 0.12, 0.08, 0.12, 0.008);
        int steps = 7;
        for (int i = 1; i <= steps; i++) {
            double t = i / (double) (steps + 1);
            double px = streamStart.x + (streamEnd.x - streamStart.x) * t;
            double py = streamStart.y + (streamEnd.y - streamStart.y) * t;
            double pz = streamStart.z + (streamEnd.z - streamStart.z) * t;
            sl.sendParticles(i % 2 == 0 ? dendeJade : dendeMist, px, py, pz, 1, 0.05, 0.05, 0.05, 0.005);
            if (MainParticles.KI_TRAIL.get() != null && i % 3 == 0) {
                sl.sendParticles(MainParticles.KI_TRAIL.get(), px, py, pz, 1, 0.02, 0.02, 0.02, 0.005);
            }
        }
        // Gentle jade veil wrapping the healed ally
        sl.sendParticles(dendeJade, target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ(), 10, 0.36, 0.45, 0.36, 0.015);
        sl.sendParticles(ParticleTypes.END_ROD, target.getX(), target.getY() + 0.55, target.getZ(), 5, 0.28, 0.45, 0.28, 0.015);
        // Subtle rising peripheral healing sparkles specifically for the healed player's camera feedback
        if (target instanceof ServerPlayer spTarget) {
            sl.sendParticles(spTarget, dendeMist, false, spTarget.getX(), spTarget.getEyeY() - 0.15, spTarget.getZ(), 5, 0.45, 0.22, 0.45, 0.012);
        }
    }

    private static double resolveRaceHealBonus(String raceName) {
        if (!TeamworkConfig.ENABLE_NAMEKIAN_HEAL_BONUS.get() || raceName == null) return 1.0;
        if (raceName.contains("namek")) return 1.15;
        if (raceName.contains("glind")) return 1.12;
        if (raceName.contains("majin")) return 1.10;
        return 1.0;
    }

    private static ClassHealProfile resolveProfile(StatsData data, String cls) {
        if (cls.contains("cleric")) return PROFILE_CLERIC;
        if (cls.contains("spirit")) return PROFILE_SPIRITUALIST;
        if (cls.contains("paladin")) return PROFILE_PALADIN;
        if (cls.contains("unversed")) return PROFILE_UNVERSED;
        if (cls.contains("martial")) return PROFILE_MARTIAL_ARTIST;
        if (cls.contains("warrior")) return PROFILE_WARRIOR;
        if (cls.contains("tank")) return PROFILE_TANK;
        if (cls.contains("berserk")) return PROFILE_BERSERKER;

        // Dynamic fallback for any custom classes added by datapacks/configs
        try {
            double pwrScale = data.getStatScaling("PWR");
            double eneScale = data.getStatScaling("ENE");
            double kiAffinity = Math.max(0.4, Math.min(2.4, (pwrScale * 0.55) + (eneScale * 0.25)));
            double healMult = Math.max(0.68, Math.min(1.75, (0.50 + kiAffinity * 0.48) * 1.05));
            double costMult = Math.max(0.75, Math.min(1.30, 1.35 - kiAffinity * 0.25));
            double cdMult = Math.max(0.80, Math.min(1.30, 1.30 - kiAffinity * 0.20));
            double ratio = Math.max(0.58, Math.min(1.42, (0.45 + kiAffinity * 0.38) * 1.05));
            return new ClassHealProfile(healMult, costMult, cdMult, ratio, 0.0);
        } catch (Throwable ignored) {
            return PROFILE_WARRIOR;
        }
    }
}
