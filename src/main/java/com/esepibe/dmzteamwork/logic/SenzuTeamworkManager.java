package com.esepibe.dmzteamwork.logic;

import com.dragonminez.common.init.MainItems;
import com.dragonminez.common.init.MainParticles;
import com.dragonminez.common.init.MainSounds;
import com.dragonminez.common.init.item.MediBugBeetlePairItem;
import com.dragonminez.common.init.item.PothalaPairItem;
import com.dragonminez.common.init.item.consumables.MediBugBeetleItem;
import com.dragonminez.common.init.item.consumables.SenzuBagItem;
import com.dragonminez.common.init.item.consumables.SenzuBeanItem;
import com.dragonminez.common.network.NetworkHandler;
import com.dragonminez.common.network.S2C.StatsSyncS2C;
import com.dragonminez.common.quest.PartyManager;
import com.dragonminez.server.world.worldboss.WorldBossContribution;
import com.dragonminez.server.world.worldboss.WorldBossManager;
import com.dragonminez.server.world.worldboss.WorldBossSession;
import com.dragonminez.common.stats.StatsCapability;
import com.dragonminez.common.stats.StatsData;
import com.dragonminez.common.stats.StatsProvider;
import com.dragonminez.server.util.BeetleFusionTracker;
import com.esepibe.dmzteamwork.config.TeamworkConfig;
import com.esepibe.dmzteamwork.event.TeamworkDmzEvents;
import com.esepibe.dmzteamwork.entity.ThrownSenzuEntity;
import com.esepibe.dmzteamwork.network.SenzuCatchPromptS2C;
import com.esepibe.dmzteamwork.network.TeamworkActionAnimS2C;
import com.esepibe.dmzteamwork.network.TeamworkNetwork;
import com.esepibe.dmzteamwork.network.ThrowCooldownSyncS2C;
import com.esepibe.dmzteamwork.registry.TeamworkEntities;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.LazyOptional;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

public final class SenzuTeamworkManager {

    private record PreparedThrow(ItemStack thrownStack, byte itemKind, boolean wasSplitFromPair) {}
    private record RecentDrop(UUID itemEntityUuid, UUID throwerUuid, byte itemKind, long expiresAtTick) {}

    private static final Map<UUID, Long> LAST_THROW_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_GIVE_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> GIVE_WINDUP_START_TICK = new ConcurrentHashMap<>();
    private static final Map<Integer, RecentDrop> RECENT_DROPS = new ConcurrentHashMap<>();

    private SenzuTeamworkManager() {}

    public static void clearPlayer(UUID playerId) {
        if (playerId != null) {
            LAST_THROW_TICK.remove(playerId);
        }
    }

    public static void clearAll() {
        LAST_THROW_TICK.clear();
        LAST_GIVE_TICK.clear();
        GIVE_WINDUP_START_TICK.clear();
        RECENT_DROPS.clear();
    }

    public static void purgeExpiredCooldowns(long nowTick) {
        int throwCd = TeamworkConfig.SENZU_THROW_COOLDOWN_TICKS.get();
        int giveCd = TeamworkConfig.SENZU_GIVE_COOLDOWN_TICKS.get();
        LAST_THROW_TICK.values().removeIf(t -> nowTick - t >= throwCd + 40L);
        LAST_GIVE_TICK.values().removeIf(t -> nowTick - t >= giveCd + 40L);
        RECENT_DROPS.values().removeIf(d -> nowTick >= d.expiresAtTick());
        GIVE_WINDUP_START_TICK.entrySet().removeIf(e -> nowTick - e.getValue() > 200L);
    }

    public static void syncThrowCooldownTo(ServerPlayer player) {
        if (player == null || !(player.level() instanceof ServerLevel sl)) return;
        long now = sl.getServer().getTickCount();
        int cdTicks = TeamworkConfig.SENZU_THROW_COOLDOWN_TICKS.get();
        Long last = LAST_THROW_TICK.get(player.getUUID());
        if (last != null && now - last < cdTicks) {
            int rem = (int) Math.max(0L, cdTicks - (now - last));
            TeamworkNetwork.sendToPlayer(player, new ThrowCooldownSyncS2C(rem));
        }
    }

    public static void handleThrowWindupSync(ServerPlayer player, boolean charging) {
        if (player == null || player.isSpectator()) return;
        if (!charging) {
            TeamworkNetwork.sendToTrackingAndSelf(player, new TeamworkActionAnimS2C(player.getId(), TeamworkActionAnimS2C.ACTION_CANCEL_WINDUP, 1));
            return;
        }
        if (KnockoutHelper.isPlayerKnockedOut(player) || TeamworkCarryManager.isCarrying(player.getUUID()) || TeamworkCarryManager.isBeingCarried(player.getUUID())) return;
        StatsData data = StatsProvider.get(StatsCapability.INSTANCE, player).orElse(null);
        if (data != null && data.getStatus() != null && (data.getStatus().isStunned() || data.getStatus().isBlocking())) return;
        TeamworkNetwork.sendToTrackingAndSelf(player, new TeamworkActionAnimS2C(player.getId(), TeamworkActionAnimS2C.ACTION_THROW_WINDUP, 60));
    }

    public static void handleGiveWindupSync(ServerPlayer player, boolean charging) {
        if (player == null || player.isSpectator() || !player.isAlive() || player.isDeadOrDying()) return;
        if (!charging) {
            GIVE_WINDUP_START_TICK.remove(player.getUUID());
            TeamworkNetwork.sendToTrackingAndSelf(player, new TeamworkActionAnimS2C(player.getId(), TeamworkActionAnimS2C.ACTION_CANCEL_GIVE_WINDUP, 1));
            return;
        }
        if (KnockoutHelper.isPlayerKnockedOut(player)) return;
        StatsData data = StatsProvider.get(StatsCapability.INSTANCE, player).orElse(null);
        if (data != null && data.getStatus() != null && data.getStatus().isStunned()) return;
        if (player.getServer() != null) {
            GIVE_WINDUP_START_TICK.put(player.getUUID(), (long) player.getServer().getTickCount());
        }
        int dur = Math.max(20, TeamworkConfig.SENZU_GIVE_CHARGE_TICKS.get() + 10);
        TeamworkNetwork.sendToTrackingAndSelf(player, new TeamworkActionAnimS2C(player.getId(), TeamworkActionAnimS2C.ACTION_GIVE_WINDUP, dur));
    }

    public static void clearWindupState(UUID playerUuid) {
        if (playerUuid != null) {
            GIVE_WINDUP_START_TICK.remove(playerUuid);
        }
    }

    public static boolean returnHazardFusionItemToThrower(ServerLevel sl, UUID throwerUuid, ItemStack item) {
        if (throwerUuid == null || sl.getServer() == null || item == null || item.isEmpty()) return false;
        ServerPlayer thrower = sl.getServer().getPlayerList().getPlayer(throwerUuid);
        if (thrower == null || !thrower.isAlive()) return false;
        giveToHandOrInventory(thrower, item);
        thrower.displayClientMessage(Component.translatable("message.dmz_teamwork.fusion_item_returned").withStyle(ChatFormatting.GOLD), true);
        return true;
    }

    public static void registerRecentDrop(int projEntityId, UUID itemEntityUuid, UUID throwerUuid, byte itemKind, long nowTick) {
        RECENT_DROPS.put(projEntityId, new RecentDrop(itemEntityUuid, throwerUuid, itemKind, nowTick + 8L));
        if (RECENT_DROPS.size() > 64) {
            RECENT_DROPS.values().removeIf(d -> nowTick >= d.expiresAtTick());
        GIVE_WINDUP_START_TICK.entrySet().removeIf(e -> nowTick - e.getValue() > 200L);
        }
    }

    public static boolean canPlayerCatchThrown(ServerLevel sl, UUID throwerUuid, ServerPlayer catcher, byte itemKind) {
        if (itemKind == SenzuCatchPromptS2C.KIND_SENZU) return true;
        if (!TeamworkConfig.ONLY_PARTY_CAN_CATCH_FUSION_ITEMS.get()) return true;
        if (throwerUuid == null || sl.getServer() == null) return true;
        ServerPlayer thrower = sl.getServer().getPlayerList().getPlayer(throwerUuid);
        if (thrower == null || !PartyManager.isInParty(thrower)) return true;
        return PartyManager.areInSameParty(thrower, catcher) || WorldBossManager.areTruceAllies(thrower.getUUID(), catcher.getUUID(), sl.getGameTime());
    }

    public static boolean isSenzuOrBag(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (stack.getItem() instanceof SenzuBeanItem) return true;
        return stack.getItem() instanceof SenzuBagItem && SenzuBagItem.getContentCount(stack) > 0;
    }

    public static boolean isSinglePothara(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        Item item = stack.getItem();
        return item == MainItems.POTHALA_LEFT.get()
                || item == MainItems.POTHALA_RIGHT.get()
                || item == MainItems.GREEN_POTHALA_LEFT.get()
                || item == MainItems.GREEN_POTHALA_RIGHT.get();
    }

    public static boolean isSingleBeetle(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.getItem() instanceof MediBugBeetleItem;
    }

    public static byte detectItemKind(ItemStack stack) {
        if (isSinglePothara(stack)) return SenzuCatchPromptS2C.KIND_POTHARA;
        if (isSingleBeetle(stack)) return SenzuCatchPromptS2C.KIND_BEETLE;
        return SenzuCatchPromptS2C.KIND_SENZU;
    }

    public static ItemStack consumeOneSenzuFromStack(ItemStack stack, boolean creative) {
        if (stack == null || stack.isEmpty()) return ItemStack.EMPTY;
        if (stack.getItem() instanceof SenzuBeanItem) {
            ItemStack single = stack.copy();
            single.setCount(1);
            if (!creative) {
                stack.shrink(1);
            }
            return single;
        }
        if (stack.getItem() instanceof SenzuBagItem && SenzuBagItem.getContentCount(stack) > 0) {
            ItemStack first = SenzuBagItem.getContents(stack).findFirst().map(s -> {
                ItemStack c = s.copy();
                c.setCount(1);
                return c;
            }).orElse(ItemStack.EMPTY);
            if (first.isEmpty()) return ItemStack.EMPTY;
            if (!creative) {
                if (!shrinkBagEntry(stack, 0, 1)) {
                    return ItemStack.EMPTY;
                }
            }
            return first;
        }
        return ItemStack.EMPTY;
    }

    private static boolean shrinkBagEntry(ItemStack bag, int index, int amount) {
        try {
            Method m = SenzuBagItem.class.getDeclaredMethod("shrinkEntry", ItemStack.class, int.class, int.class);
            m.setAccessible(true);
            m.invoke(null, bag, index, amount);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static ItemStack extractOneSenzuFromPlayer(ServerPlayer player) {
        boolean creative = player.getAbilities().instabuild;
        ItemStack main = consumeOneSenzuFromStack(player.getMainHandItem(), creative);
        if (!main.isEmpty()) return main;

        ItemStack off = consumeOneSenzuFromStack(player.getOffhandItem(), creative);
        if (!off.isEmpty()) return off;

        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.items.size(); i++) {
            ItemStack extracted = consumeOneSenzuFromStack(inv.items.get(i), creative);
            if (!extracted.isEmpty()) {
                player.inventoryMenu.broadcastChanges();
                return extracted;
            }
        }
        return ItemStack.EMPTY;
    }

    private static PreparedThrow tryPrepareHeldFusionItem(ServerPlayer player, ServerLevel sl, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (held.isEmpty()) return null;
        boolean creative = player.getAbilities().instabuild;

        // 1. Paired Potara or Paired Fusion Beetle -> split automatically, keep one half, throw matching half!
        if (held.getItem() instanceof PothalaPairItem pairItem) {
            int pairId = PothalaPairItem.ensurePairId(held, sl);
            boolean isBeetlePair = pairItem instanceof MediBugBeetlePairItem;

            Item leftItem;
            Item rightItem;
            if (isBeetlePair) {
                leftItem = MainItems.MEDI_BUG_BEETLE.get();
                rightItem = MainItems.MEDI_BUG_BEETLE.get();
            } else if (held.getItem() == MainItems.GREEN_POTHALA_PAIR.get()) {
                leftItem = MainItems.GREEN_POTHALA_LEFT.get();
                rightItem = MainItems.GREEN_POTHALA_RIGHT.get();
            } else if (held.getItem() == MainItems.POTHALA_PAIR.get()) {
                leftItem = MainItems.POTHALA_LEFT.get();
                rightItem = MainItems.POTHALA_RIGHT.get();
            } else {
                leftItem = readPairItemSupplier(pairItem, "leftEarring", MainItems.POTHALA_LEFT.get());
                rightItem = readPairItemSupplier(pairItem, "rightEarring", MainItems.POTHALA_RIGHT.get());
            }

            // For Potara pairs: thrower keeps & auto-equips RIGHT earring immediately, throwing LEFT earring so fusion triggers on catch!
            ItemStack kept = new ItemStack(isBeetlePair ? leftItem : rightItem);
            ItemStack thrown = new ItemStack(isBeetlePair ? rightItem : leftItem);
            PothalaPairItem.setPairId(kept, pairId);
            PothalaPairItem.setPairId(thrown, pairId);

            if (!creative) {
                held.shrink(1);
            }
            boolean autoEquipped = !isBeetlePair && tryEquipInCuriosHeadTech(player, kept);
            if (!autoEquipped) {
                if (held.isEmpty()) {
                    player.setItemInHand(hand, kept);
                } else if (!player.getInventory().add(kept)) {
                    player.drop(kept, false);
                }
            }
            player.inventoryMenu.broadcastChanges();

            byte kind = isBeetlePair ? SenzuCatchPromptS2C.KIND_BEETLE : SenzuCatchPromptS2C.KIND_POTHARA;
            return new PreparedThrow(thrown, kind, true);
        }

        // 2. Already-split single Potara Earring or single Fusion Beetle -> preserve exact PothalaPairId NBT!
        if (isSinglePothara(held) || isSingleBeetle(held)) {
            PothalaPairItem.reservePairId(held, sl);
            ItemStack thrown = held.copy();
            thrown.setCount(1);
            if (!creative) {
                held.shrink(1);
            }
            player.inventoryMenu.broadcastChanges();
            byte kind = isSingleBeetle(thrown) ? SenzuCatchPromptS2C.KIND_BEETLE : SenzuCatchPromptS2C.KIND_POTHARA;
            return new PreparedThrow(thrown, kind, false);
        }

        return null;
    }

    private static Item readPairItemSupplier(PothalaPairItem pairItem, String fieldName, Item fallback) {
        try {
            Field f = PothalaPairItem.class.getDeclaredField(fieldName);
            f.setAccessible(true);
            Object val = f.get(pairItem);
            if (val instanceof Supplier<?> sup && sup.get() instanceof Item item) {
                return item;
            }
        } catch (Throwable ignored) {
        }
        return fallback;
    }

    public static void handleThrowSenzuRequest(ServerPlayer thrower, int preferredTargetEntityId) {
        if (thrower == null || thrower.isSpectator() || !thrower.isAlive() || thrower.isDeadOrDying() || KnockoutHelper.isPlayerKnockedOut(thrower)) return;
        if (TeamworkCarryManager.isCarrying(thrower.getUUID()) || TeamworkCarryManager.isBeingCarried(thrower.getUUID())) return;
        StatsData tData = StatsProvider.get(StatsCapability.INSTANCE, thrower).orElse(null);
        if (tData != null && tData.getStatus() != null && tData.getStatus().isStunned()) return;
        if (!(thrower.level() instanceof ServerLevel sl)) return;

        long now = sl.getServer().getTickCount();
        int cdTicks = TeamworkConfig.SENZU_THROW_COOLDOWN_TICKS.get();
        long last = LAST_THROW_TICK.getOrDefault(thrower.getUUID(), -99999L);
        if (now - last < cdTicks) {
            int remTicks = (int) Math.max(1L, cdTicks - (now - last));
            TeamworkNetwork.sendToPlayer(thrower, new ThrowCooldownSyncS2C(remTicks));
            thrower.displayClientMessage(Component.translatable("message.dmz_teamwork.throw_cooldown", String.format(Locale.ROOT, "%.1f", remTicks / 20.0f)).withStyle(ChatFormatting.YELLOW), true);
            return;
        }

        PreparedThrow prepared = null;

        // Priority 1: Held Potara (pair or single) or Fusion Beetle (pair or single)
        if (TeamworkConfig.ENABLE_FUSION_ITEM_THROW.get()) {
            prepared = tryPrepareHeldFusionItem(thrower, sl, InteractionHand.MAIN_HAND);
            if (prepared == null) {
                prepared = tryPrepareHeldFusionItem(thrower, sl, InteractionHand.OFF_HAND);
            }
        }

        // Priority 2: Senzu Bean (hand, offhand, bag, or inventory)
        if (prepared == null) {
            if (!TeamworkConfig.ENABLE_SENZU_THROW_MINIGAME.get()) return;
            ItemStack bean = extractOneSenzuFromPlayer(thrower);
            if (bean.isEmpty()) {
                thrower.displayClientMessage(Component.translatable("message.dmz_teamwork.no_senzu").withStyle(ChatFormatting.RED), true);
                return;
            }
            prepared = new PreparedThrow(bean, SenzuCatchPromptS2C.KIND_SENZU, false);
        }

        LAST_THROW_TICK.put(thrower.getUUID(), now);
        TeamworkNetwork.sendToPlayer(thrower, new ThrowCooldownSyncS2C(cdTicks));

        boolean prioritizeWounded = prepared.itemKind() == SenzuCatchPromptS2C.KIND_SENZU;
        ServerPlayer targetAlly = null;
        if (preferredTargetEntityId >= 0) {
            Entity cand = sl.getEntity(preferredTargetEntityId);
            if (cand instanceof ServerPlayer sp && sp != thrower && sp.isAlive() && !sp.isSpectator()
                    && sp.level() == sl) {
                double maxPrefRange = TeamworkConfig.SENZU_THROW_RANGE.get() + 4.0;
                if (thrower.distanceToSqr(sp) <= maxPrefRange * maxPrefRange) {
                    targetAlly = sp;
                }
            }
        }
        if (targetAlly == null && preferredTargetEntityId != -2) {
            targetAlly = findBestAllyTarget(thrower, sl, prioritizeWounded);
        }

        ThrownSenzuEntity proj = new ThrownSenzuEntity(TeamworkEntities.THROWN_SENZU.get(), sl);
        Vec3 eye = thrower.getEyePosition();
        Vec3 look = thrower.getLookAngle().normalize();
        Vec3 spawnDir = look;
        if (targetAlly != null) {
            Vec3 toTarget = targetAlly.position().add(0.0, targetAlly.getBbHeight() * 0.65, 0.0).subtract(eye);
            if (toTarget.lengthSqr() > 0.01) {
                spawnDir = toTarget.normalize();
            }
        }
        proj.setPos(eye.x + spawnDir.x * 0.45, eye.y - 0.1 + spawnDir.y * 0.45, eye.z + spawnDir.z * 0.45);
        proj.initThrow(thrower, targetAlly, prepared.thrownStack(), prepared.itemKind());

        Vec3 launchVel;
        if (targetAlly != null) {
            Vec3 aimPoint = targetAlly.position().add(0.0, targetAlly.getBbHeight() * 0.65, 0.0);
            Vec3 toAim = aimPoint.subtract(proj.position());
            double dist = toAim.length();
            double speed = Math.min(1.65, 1.05 + Math.max(0.0, dist - 14.0) * 0.022);
            double arcY = Math.min(0.42, 0.08 + dist * 0.011);
            launchVel = toAim.normalize().scale(speed).add(0.0, arcY, 0.0);
        } else {
            launchVel = look.scale(1.28).add(0.0, 0.15, 0.0);
        }
        proj.setDeltaMovement(launchVel);
        sl.addFreshEntity(proj);

        TeamworkNetwork.sendToTrackingAndSelf(thrower, new TeamworkActionAnimS2C(thrower.getId(), TeamworkActionAnimS2C.ACTION_THROW_SENZU, 10));
        sl.playSound(null, thrower.getX(), thrower.getY(), thrower.getZ(), SoundEvents.SNOWBALL_THROW, SoundSource.PLAYERS, TeamworkDmzEvents.soundVol(0.65f), 1.25f);
        if (MainSounds.KI_DISK_FIRE.get() != null) {
            sl.playSound(null, thrower.getX(), thrower.getY() + 1.0, thrower.getZ(), MainSounds.KI_DISK_FIRE.get(), SoundSource.PLAYERS, TeamworkDmzEvents.soundVol(0.30f), 1.55f);
        }

        if (prepared.itemKind() == SenzuCatchPromptS2C.KIND_POTHARA) {
            String key = prepared.wasSplitFromPair() ? "message.dmz_teamwork.pothara_split_thrown" : "message.dmz_teamwork.pothara_thrown";
            thrower.displayClientMessage(Component.translatable(key).withStyle(ChatFormatting.GOLD), true);
        } else if (prepared.itemKind() == SenzuCatchPromptS2C.KIND_BEETLE) {
            String key = prepared.wasSplitFromPair() ? "message.dmz_teamwork.beetle_split_thrown" : "message.dmz_teamwork.beetle_thrown";
            thrower.displayClientMessage(Component.translatable(key).withStyle(ChatFormatting.YELLOW), true);
        } else {
            thrower.displayClientMessage(Component.translatable("message.dmz_teamwork.senzu_thrown").withStyle(ChatFormatting.GREEN), true);
        }
    }

    private static ServerPlayer findBestAllyTarget(ServerPlayer thrower, ServerLevel level, boolean prioritizeWounded) {
        double maxDist = TeamworkConfig.SENZU_THROW_RANGE.get();
        Vec3 eye = thrower.getEyePosition();
        Vec3 look = thrower.getLookAngle().normalize();
        AABB box = thrower.getBoundingBox().inflate(maxDist);
        List<ServerPlayer> candidates = level.getEntitiesOfClass(ServerPlayer.class, box,
                p -> p != thrower && p.isAlive() && !p.isSpectator() && !KnockoutHelper.isPlayerKnockedOut(p));

        ServerPlayer best = null;
        double bestScore = -1.0;
        for (ServerPlayer cand : candidates) {
            Vec3 toCand = cand.position().add(0.0, cand.getBbHeight() * 0.5, 0.0).subtract(eye);
            double dist = toCand.length();
            if (dist < 0.8 || dist > maxDist) continue;
            double dot = look.dot(toCand.normalize());
            if (dot < 0.80) continue; // ~36 deg cone
            boolean sameParty = PartyManager.areInSameParty(thrower, cand) || WorldBossManager.areTruceAllies(thrower.getUUID(), cand.getUUID(), level.getGameTime());
            double woundedBonus = prioritizeWounded
                    ? (1.0 - Math.min(1.0, cand.getHealth() / Math.max(1.0, cand.getMaxHealth()))) * 0.45
                    : 0.0;
            double score = dot * 2.0 - (dist / maxDist) * 0.4 + (sameParty ? 0.65 : 0.0) + woundedBonus;
            if (score > bestScore) {
                bestScore = score;
                best = cand;
            }
        }
        return best;
    }

    public static void handleCatchSenzuRequest(ServerPlayer catcher, int entityId) {
        if (catcher == null || catcher.isSpectator() || !catcher.isAlive() || catcher.isDeadOrDying()) return;
        if (!(catcher.level() instanceof ServerLevel sl)) return;
        double maxCatchDist = TeamworkConfig.SENZU_CATCH_WINDOW_RADIUS.get() + 2.0;
        ItemStack stack;
        byte kind;
        UUID throwerUuid;

        Entity e = sl.getEntity(entityId);
        if (e instanceof ThrownSenzuEntity thrown && thrown.isAlive() && !thrown.isConsumed()) {
            if (catcher.getUUID().equals(thrown.getThrowerUUID()) && thrown.tickCount < 6) return;
            if (!canPlayerCatchThrown(sl, thrown.getThrowerUUID(), catcher, thrown.getItemKind())) return;
            if (catcher.distanceToSqr(thrown) > maxCatchDist * maxCatchDist) return;
            stack = thrown.getBeanStack().copy();
            stack.setCount(1);
            kind = thrown.getItemKind();
            throwerUuid = thrown.getThrowerUUID();
            thrown.markConsumedAndDiscard();
        } else {
            // 8-tick ping grace window for e4mc/Essential if the item landed just before the C2S packet arrived
            RecentDrop drop = RECENT_DROPS.get(entityId);
            if (drop == null || sl.getServer().getTickCount() > drop.expiresAtTick()) return;
            if (!canPlayerCatchThrown(sl, drop.throwerUuid(), catcher, drop.itemKind())) return;
            Entity dropped = sl.getEntity(drop.itemEntityUuid());
            if (!(dropped instanceof net.minecraft.world.entity.item.ItemEntity ie) || !ie.isAlive() || ie.getItem().isEmpty()) return;
            if (catcher.distanceToSqr(ie) > maxCatchDist * maxCatchDist) return;
            RECENT_DROPS.remove(entityId);
            stack = ie.getItem().copy();
            stack.setCount(1);
            kind = drop.itemKind();
            throwerUuid = drop.throwerUuid();
            ie.getItem().shrink(1);
            if (ie.getItem().isEmpty()) {
                ie.discard();
            }
        }

        ServerPlayer thrower = throwerUuid != null && sl.getServer() != null
                ? sl.getServer().getPlayerList().getPlayer(throwerUuid)
                : null;

        TeamworkNetwork.sendToPlayer(catcher, new SenzuCatchPromptS2C(entityId, "", 0, kind));

        // Broadcast mid-air catch animation to nearby players
        TeamworkNetwork.sendToTrackingAndSelf(catcher, new TeamworkActionAnimS2C(catcher.getId(), TeamworkActionAnimS2C.ACTION_CATCH_ITEM, 12));

        if (kind == SenzuCatchPromptS2C.KIND_POTHARA) {
            handleCaughtPothara(sl, thrower, catcher, stack);
            return;
        }
        if (kind == SenzuCatchPromptS2C.KIND_BEETLE) {
            handleCaughtBeetle(sl, thrower, catcher, stack);
            return;
        }

        boolean wasKo = KnockoutHelper.isPlayerKnockedOut(catcher);
        float prevHp = catcher.getHealth();
        boolean ateSenzu = false;
        if (wasKo || TeamworkConfig.AUTO_EAT_CAUGHT_SENZU.get()) {
            applySenzuEffectsToPlayer(thrower, catcher, stack, wasKo);
            ateSenzu = true;
            catcher.displayClientMessage(Component.translatable("message.dmz_teamwork.senzu_caught_self").withStyle(ChatFormatting.GREEN), true);
        } else {
            boolean stored = giveToHandOrInventory(catcher, stack);
            if (stored) {
                catcher.displayClientMessage(Component.translatable("message.dmz_teamwork.senzu_caught_inv").withStyle(ChatFormatting.GREEN), true);
            }
        }

        sl.playSound(null, catcher.getX(), catcher.getY(), catcher.getZ(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, TeamworkDmzEvents.soundVol(0.65f), 1.35f);
        sl.playSound(null, catcher.getX(), catcher.getY() + 1.0, catcher.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, TeamworkDmzEvents.soundVol(0.28f), 1.50f);
        sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, catcher.getX(), catcher.getY() + 1.15, catcher.getZ(), 6, 0.28, 0.28, 0.28, 0.03);
        sl.sendParticles(ParticleTypes.END_ROD, catcher.getX(), catcher.getY() + 1.1, catcher.getZ(), 4, 0.22, 0.25, 0.22, 0.02);
        if (thrower != null && thrower != catcher) {
            TeamworkSessionStats.recordCatch(catcher);
            thrower.displayClientMessage(Component.translatable("message.dmz_teamwork.senzu_caught_other", catcher.getDisplayName()).withStyle(ChatFormatting.GREEN), true);
            if (TeamworkConfig.ENABLE_WORLDBOSS_SUPPORT_CONTRIBUTION.get() && ateSenzu) {
                WorldBossSession wb = WorldBossManager.activeFor(catcher);
                if (wb != null) {
                    double actualHealed = Math.max(0.0, catcher.getHealth() - prevHp);
                    if (actualHealed > 0.0) {
                        WorldBossContribution.addHealed(wb.bossKey(), thrower, catcher, actualHealed, WorldBossContribution.HealKind.ALLY);
                    }
                }
            }
        }
    }

    private static void handleCaughtPothara(ServerLevel sl, ServerPlayer thrower, ServerPlayer catcher, ItemStack earring) {
        boolean equipped = false;
        if (TeamworkConfig.AUTO_EQUIP_CAUGHT_POTHARA.get()) {
            equipped = tryEquipInCuriosHeadTech(catcher, earring);
        }
        boolean stored = equipped;
        if (!equipped) {
            stored = giveToHandOrInventory(catcher, earring);
        }

        sl.playSound(null, catcher.getX(), catcher.getY() + 1.0, catcher.getZ(),
                equipped ? SoundEvents.ARMOR_EQUIP_GOLD : SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, TeamworkDmzEvents.soundVol(1.0f), 1.25f);
        sl.sendParticles(ParticleTypes.END_ROD, catcher.getX(), catcher.getY() + 1.25, catcher.getZ(), 8, 0.30, 0.32, 0.30, 0.03);
        sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, catcher.getX(), catcher.getY() + 1.2, catcher.getZ(), 5, 0.28, 0.30, 0.28, 0.02);

        if (stored) {
            String selfKey = equipped ? "message.dmz_teamwork.pothara_caught_equipped" : "message.dmz_teamwork.pothara_caught_inv";
            catcher.displayClientMessage(Component.translatable(selfKey).withStyle(ChatFormatting.GOLD), true);
        }
        if (thrower != null && thrower != catcher) {
            thrower.displayClientMessage(Component.translatable("message.dmz_teamwork.pothara_caught_other", catcher.getDisplayName()).withStyle(ChatFormatting.GOLD), true);
        }
    }

    private static void handleCaughtBeetle(ServerLevel sl, ServerPlayer thrower, ServerPlayer catcher, ItemStack beetle) {
        boolean eaten = false;
        if (TeamworkConfig.AUTO_EAT_CAUGHT_BEETLE.get()) {
            try {
                int pairId = PothalaPairItem.getPairId(beetle);
                BeetleFusionTracker.onBeetleEaten(catcher, pairId);
                catcher.getCooldowns().addCooldown(beetle.getItem(), 600);
                eaten = true;
            } catch (Throwable ignored) {
                eaten = false;
            }
        }
        boolean stored = eaten;
        if (!eaten) {
            stored = giveToHandOrInventory(catcher, beetle);
        }

        sl.playSound(null, catcher.getX(), catcher.getY() + 1.0, catcher.getZ(),
                eaten ? SoundEvents.GENERIC_EAT : SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, TeamworkDmzEvents.soundVol(0.95f), 1.2f);
        sl.sendParticles(ParticleTypes.WAX_ON, catcher.getX(), catcher.getY() + 1.1, catcher.getZ(), 8, 0.28, 0.35, 0.28, 0.03);
        sl.sendParticles(ParticleTypes.END_ROD, catcher.getX(), catcher.getY() + 1.15, catcher.getZ(), 4, 0.24, 0.28, 0.24, 0.02);

        if (stored) {
            String selfKey = eaten ? "message.dmz_teamwork.beetle_caught_eaten" : "message.dmz_teamwork.beetle_caught_inv";
            catcher.displayClientMessage(Component.translatable(selfKey).withStyle(ChatFormatting.YELLOW), true);
        }
        if (thrower != null && thrower != catcher) {
            thrower.displayClientMessage(Component.translatable("message.dmz_teamwork.beetle_caught_other", catcher.getDisplayName()).withStyle(ChatFormatting.YELLOW), true);
        }
    }

    private static boolean giveToHandOrInventory(ServerPlayer player, ItemStack stack) {
        boolean stored = true;
        if (player.getMainHandItem().isEmpty()) {
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        } else if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
            player.displayClientMessage(
                    Component.translatable("message.dmz_teamwork.inventory_full_dropped").withStyle(ChatFormatting.RED),
                    true
            );
            stored = false;
        }
        player.inventoryMenu.broadcastChanges();
        return stored;
    }

    private static boolean tryEquipInCuriosHeadTech(ServerPlayer player, ItemStack earring) {
        try {
            Class<?> curiosApi = Class.forName("top.theillusivec4.curios.api.CuriosApi");
            Method getInv = curiosApi.getMethod("getCuriosInventory", LivingEntity.class);
            Object lazyObj = getInv.invoke(null, player);
            if (!(lazyObj instanceof LazyOptional<?> lazy)) return false;
            Optional<?> handlerOpt = lazy.resolve();
            if (handlerOpt.isEmpty()) return false;

            Object handler = handlerOpt.get();
            Method getStacksHandler = handler.getClass().getMethod("getStacksHandler", String.class);
            Object shOptObj = getStacksHandler.invoke(handler, "head_tech");
            if (!(shOptObj instanceof Optional<?> shOpt) || shOpt.isEmpty()) return false;

            Object stacksHandler = shOpt.get();
            Object dynHandler = stacksHandler.getClass().getMethod("getStacks").invoke(stacksHandler);
            int slots = (int) dynHandler.getClass().getMethod("getSlots").invoke(dynHandler);
            Method getStackInSlot = dynHandler.getClass().getMethod("getStackInSlot", int.class);
            Method setStackInSlot = dynHandler.getClass().getMethod("setStackInSlot", int.class, ItemStack.class);

            for (int i = 0; i < slots; i++) {
                ItemStack existing = (ItemStack) getStackInSlot.invoke(dynHandler, i);
                if (existing == null || existing.isEmpty()) {
                    setStackInSlot.invoke(dynHandler, i, earring.copy());
                    try {
                        stacksHandler.getClass().getMethod("update").invoke(stacksHandler);
                    } catch (Throwable ignored) {
                    }
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean hasAnySenzuInPlayer(ServerPlayer player) {
        for (ItemStack st : player.getInventory().items) {
            if (!st.isEmpty() && (st.getItem() instanceof SenzuBeanItem || (st.getItem() instanceof SenzuBagItem && SenzuBagItem.getContentCount(st) > 0))) {
                return true;
            }
        }
        for (ItemStack st : player.getInventory().offhand) {
            if (!st.isEmpty() && (st.getItem() instanceof SenzuBeanItem || (st.getItem() instanceof SenzuBagItem && SenzuBagItem.getContentCount(st) > 0))) {
                return true;
            }
        }
        return false;
    }

    public static void handleGiveSenzuRequest(ServerPlayer rescuer, int preferredTargetEntityId) {
        if (!TeamworkConfig.ENABLE_SENZU_KO_REVIVE.get()) return;
        if (rescuer == null || rescuer.isSpectator() || !rescuer.isAlive() || rescuer.isDeadOrDying() || KnockoutHelper.isPlayerKnockedOut(rescuer)) return;
        StatsData rData = StatsProvider.get(StatsCapability.INSTANCE, rescuer).orElse(null);
        if (rData != null && rData.getStatus() != null && (rData.getStatus().isStunned() || rData.getStatus().isBlocking())) return;
        if (!(rescuer.level() instanceof ServerLevel sl)) return;

        long now = sl.getServer().getTickCount();
        int giveCd = TeamworkConfig.SENZU_GIVE_COOLDOWN_TICKS.get();
        long lastGive = LAST_GIVE_TICK.getOrDefault(rescuer.getUUID(), -99999L);
        if (now - lastGive < giveCd) {
            float remSec = (giveCd - (now - lastGive)) / 20.0f;
            rescuer.displayClientMessage(Component.translatable("message.dmz_teamwork.give_cooldown", String.format(Locale.ROOT, "%.1f", remSec)).withStyle(ChatFormatting.YELLOW), true);
            return;
        }

        ServerPlayer target = null;
        if (preferredTargetEntityId >= 0) {
            Entity e = sl.getEntity(preferredTargetEntityId);
            if (e instanceof ServerPlayer sp && sp != rescuer && sp.isAlive() && !sp.isSpectator()
                    && rescuer.distanceToSqr(sp) <= 30.25 && KnockoutHelper.isPlayerKnockedOut(sp)) {
                target = sp;
            }
        }

        if (target == null) {
            AABB box = rescuer.getBoundingBox().inflate(5.0);
            List<ServerPlayer> nearbyKo = sl.getEntitiesOfClass(ServerPlayer.class, box,
                    p -> p != rescuer && p.isAlive() && !p.isSpectator() && KnockoutHelper.isPlayerKnockedOut(p));
            double bestScore = -9999.0;
            for (ServerPlayer cand : nearbyKo) {
                double d = rescuer.distanceToSqr(cand);
                boolean sameParty = PartyManager.areInSameParty(rescuer, cand) || WorldBossManager.areTruceAllies(rescuer.getUUID(), cand.getUUID(), sl.getGameTime());
                double score = (sameParty ? 20.0 : 0.0) - d;
                if (score > bestScore) {
                    bestScore = score;
                    target = cand;
                }
            }
        }

        if (target == null) {
            rescuer.displayClientMessage(Component.translatable("message.dmz_teamwork.no_ko_ally").withStyle(ChatFormatting.YELLOW), true);
            return;
        }

        if (!hasAnySenzuInPlayer(rescuer)) {
            rescuer.displayClientMessage(Component.translatable("message.dmz_teamwork.no_senzu").withStyle(ChatFormatting.RED), true);
            return;
        }

        // Anti-exploit: verify the player held the revive windup on the server (4-tick tolerance for e4mc/Essential ping)
        int minRequiredTicks = Math.max(4, TeamworkConfig.SENZU_GIVE_CHARGE_TICKS.get() - 4);
        Long windupStart = GIVE_WINDUP_START_TICK.remove(rescuer.getUUID());
        if (windupStart == null || (now - windupStart) < minRequiredTicks) {
            return;
        }

        ItemStack bean = extractOneSenzuFromPlayer(rescuer);
        if (bean.isEmpty()) {
            rescuer.displayClientMessage(Component.translatable("message.dmz_teamwork.no_senzu").withStyle(ChatFormatting.RED), true);
            return;
        }

        LAST_GIVE_TICK.put(rescuer.getUUID(), now);
        TeamworkNetwork.sendToTrackingAndSelf(rescuer, new TeamworkActionAnimS2C(rescuer.getId(), TeamworkActionAnimS2C.ACTION_GIVE_SENZU, 14));
        applySenzuEffectsToPlayer(rescuer, target, bean, true);

        if (TeamworkCarryManager.isCarryPair(rescuer.getUUID(), target.getUUID())) {
            TeamworkCarryManager.stopCarryForCarrier(rescuer, false);
        }
        TeamworkSessionStats.recordRevive(rescuer);
        rescuer.displayClientMessage(Component.translatable("message.dmz_teamwork.senzu_revive_other", target.getDisplayName()).withStyle(ChatFormatting.GREEN), true);
        if (TeamworkConfig.ENABLE_WORLDBOSS_SUPPORT_CONTRIBUTION.get()) {
            WorldBossSession wb = WorldBossManager.activeFor(target);
            if (wb != null) {
                double actualHealed = Math.max(0.0, target.getMaxHealth() * 0.35);
                WorldBossContribution.addHealed(wb.bossKey(), rescuer, target, actualHealed, WorldBossContribution.HealKind.ALLY);
            }
        }
        target.displayClientMessage(Component.translatable("message.dmz_teamwork.senzu_revive_self", rescuer.getDisplayName()).withStyle(ChatFormatting.GREEN), true);
    }

    public static void applySenzuEffectsToPlayer(ServerPlayer rescuer, ServerPlayer target, ItemStack beanStack, boolean wasKnockedOut) {
        if (target == null || !(target.level() instanceof ServerLevel sl)) return;

        if (wasKnockedOut) {
            KnockoutHelper.reviveFromKnockout(rescuer, target);
        }

        boolean restHp = true;
        boolean restKi = true;
        boolean restStm = true;
        if (beanStack != null && beanStack.getItem() instanceof SenzuBeanItem sbi) {
            SenzuBeanItem.SenzuType t = sbi.getSenzuType();
            if (t != null) {
                restHp = t.restoresHealth();
                restKi = t.restoresKi();
                restStm = t.restoresStamina();
            }
        }

        float minKoPct = TeamworkConfig.SENZU_KO_REVIVE_MIN_PERCENT.get().floatValue();
        StatsData data = StatsProvider.get(StatsCapability.INSTANCE, target).orElse(null);

        if (restHp || wasKnockedOut) {
            float targetHp = restHp ? target.getMaxHealth() : Math.max(target.getHealth(), target.getMaxHealth() * minKoPct);
            target.setHealth(targetHp);
        }

        if (data != null && data.getResources() != null) {
            float maxKi = data.getMaxEnergy();
            float maxStm = data.getMaxStamina();
            if (restKi || wasKnockedOut) {
                float newKi = restKi ? maxKi : Math.max(data.getResources().getCurrentEnergy(), maxKi * minKoPct);
                data.getResources().setCurrentEnergy(newKi);
            }
            if (restStm || wasKnockedOut) {
                float newStm = restStm ? maxStm : Math.max(data.getResources().getCurrentStamina(), maxStm * minKoPct);
                data.getResources().setCurrentStamina(newStm);
            }
            NetworkHandler.sendToTrackingEntityAndSelf(new StatsSyncS2C(target), target);
        }

        target.getFoodData().eat(20, 1.0f);
        target.clearFire();

        sl.playSound(null, target.getX(), target.getY(), target.getZ(), MainSounds.SENZU_BEAN.get(), SoundSource.PLAYERS, TeamworkDmzEvents.soundVol(1.0f), 1.0f);
        sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, target.getX(), target.getY() + 1.0, target.getZ(), 18, 0.45, 0.65, 0.45, 0.08);
        if (MainParticles.KI_EXPLOSION_FLASH.get() != null) {
            sl.sendParticles(MainParticles.KI_EXPLOSION_FLASH.get(), target.getX(), target.getY() + 1.0, target.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
        }
    }
}
