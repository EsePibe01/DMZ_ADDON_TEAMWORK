package com.esepibe.dmzteamwork.entity;

import com.dragonminez.common.init.MainItems;
import com.dragonminez.common.init.MainParticles;
import com.esepibe.dmzteamwork.config.TeamworkConfig;
import com.esepibe.dmzteamwork.logic.KnockoutHelper;
import com.esepibe.dmzteamwork.logic.SenzuTeamworkManager;
import com.esepibe.dmzteamwork.network.SenzuCatchPromptS2C;
import com.esepibe.dmzteamwork.network.TeamworkNetwork;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import org.joml.Vector3f;
import net.minecraft.tags.FluidTags;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class ThrownSenzuEntity extends Entity {

    private static final EntityDataAccessor<ItemStack> DATA_ITEM =
            SynchedEntityData.defineId(ThrownSenzuEntity.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<Byte> DATA_KIND =
            SynchedEntityData.defineId(ThrownSenzuEntity.class, EntityDataSerializers.BYTE);

    private UUID throwerUUID;
    private String throwerName = "";
    private UUID preferredTargetUUID;
    private boolean consumed = false;
    private final Set<UUID> promptedPlayers = new HashSet<>();

    public ThrownSenzuEntity(EntityType<? extends ThrownSenzuEntity> type, Level level) {
        super(type, level);
        this.noPhysics = false;
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(DATA_ITEM, new ItemStack(MainItems.SENZU_BEAN.get()));
        this.entityData.define(DATA_KIND, SenzuCatchPromptS2C.KIND_SENZU);
    }

    public void initThrow(ServerPlayer thrower, ServerPlayer preferredTarget, ItemStack thrownStack, byte itemKind) {
        this.throwerUUID = thrower.getUUID();
        this.throwerName = thrower.getGameProfile().getName();
        this.preferredTargetUUID = preferredTarget != null ? preferredTarget.getUUID() : null;
        if (thrownStack != null && !thrownStack.isEmpty()) {
            this.entityData.set(DATA_ITEM, thrownStack.copy());
        }
        this.entityData.set(DATA_KIND, itemKind);
    }

    public ItemStack getBeanStack() {
        ItemStack st = this.entityData.get(DATA_ITEM);
        return st.isEmpty() ? new ItemStack(MainItems.SENZU_BEAN.get()) : st;
    }

    public byte getItemKind() {
        return this.entityData.get(DATA_KIND);
    }

    public UUID getThrowerUUID() {
        return this.throwerUUID;
    }

    public boolean isConsumed() {
        return this.consumed;
    }

    public void markConsumedAndDiscard() {
        this.consumed = true;
        this.discard();
    }

    @Override
    public void tick() {
        super.tick();
        if (this.consumed) return;

        // Parabolic soft-homing up to 40 ticks with gentle deceleration near the ally for fair, cinematic catches
        if (!this.level().isClientSide() && this.preferredTargetUUID != null && this.tickCount <= 70 && this.level() instanceof ServerLevel sl && sl.getServer() != null) {
            ServerPlayer target = sl.getServer().getPlayerList().getPlayer(this.preferredTargetUUID);
            if (target != null && target.isAlive() && target.level() == sl) {
                Vec3 toTarget = target.position().add(0.0, target.getBbHeight() * 0.65, 0.0).subtract(this.position());
                double dist = toTarget.length();
                if (dist > 0.35) {
                    double desiredSpeed = dist < 4.0 ? Mth.lerp(dist / 4.0, 0.56, 0.92) : 0.96;
                    double arcLift = dist > 5.0 ? 0.10 : 0.02;
                    Vec3 desired = toTarget.normalize().scale(desiredSpeed).add(0.0, arcLift, 0.0);
                    Vec3 cur = this.getDeltaMovement();
                    double blend = dist < 4.0 ? 0.22 : 0.14;
                    this.setDeltaMovement(cur.lerp(desired, blend));
                }
            }
        }

        // Apply gentle gravity arc
        Vec3 vel = this.getDeltaMovement();
        this.setDeltaMovement(vel.x * 0.990, vel.y - 0.025, vel.z * 0.990);
        this.move(MoverType.SELF, this.getDeltaMovement());

        byte kind = getItemKind();

        if (this.level().isClientSide()) {
            if (kind == SenzuCatchPromptS2C.KIND_POTHARA) {
                this.level().addParticle(new DustParticleOptions(new Vector3f(1.0f, 0.85f, 0.28f), 0.72f), this.getX(), this.getY() + 0.12, this.getZ(), 0.0, 0.01, 0.0);
                if (this.tickCount % 2 == 0) {
                    this.level().addParticle(ParticleTypes.END_ROD, this.getX(), this.getY() + 0.12, this.getZ(), 0.0, 0.015, 0.0);
                }
            } else if (kind == SenzuCatchPromptS2C.KIND_BEETLE) {
                this.level().addParticle(new DustParticleOptions(new Vector3f(0.76f, 0.96f, 0.28f), 0.68f), this.getX(), this.getY() + 0.12, this.getZ(), 0.0, 0.01, 0.0);
                if (this.tickCount % 3 == 0) {
                    this.level().addParticle(ParticleTypes.WAX_ON, this.getX(), this.getY() + 0.12, this.getZ(), 0.0, 0.015, 0.0);
                }
            } else {
                this.level().addParticle(new DustParticleOptions(new Vector3f(0.36f, 1.0f, 0.64f), 0.65f), this.getX(), this.getY() + 0.10, this.getZ(), 0.0, 0.01, 0.0);
                if (this.tickCount % 4 == 0) {
                    this.level().addParticle(ParticleTypes.HAPPY_VILLAGER, this.getX(), this.getY() + 0.10, this.getZ(), 0.0, 0.015, 0.0);
                }
            }
            return;
        }

        if (this.level() instanceof ServerLevel sl) {
            if (this.tickCount % 2 == 0) {
                if (kind == SenzuCatchPromptS2C.KIND_POTHARA && MainParticles.DIVINE.get() != null) {
                    sl.sendParticles(MainParticles.DIVINE.get(), this.getX(), this.getY() + 0.12, this.getZ(), 1, 0.04, 0.04, 0.04, 0.01);
                } else if (MainParticles.KI_TRAIL.get() != null) {
                    sl.sendParticles(MainParticles.KI_TRAIL.get(), this.getX(), this.getY() + 0.1, this.getZ(), 1, 0.03, 0.03, 0.03, 0.01);
                }
            }

            // Notify nearby teammates so they get the mid-air Catch Minigame prompt
            double promptRadius = TeamworkConfig.SENZU_CATCH_WINDOW_RADIUS.get();
            AABB scanBox = this.getBoundingBox().inflate(promptRadius);
            List<ServerPlayer> nearby = sl.getEntitiesOfClass(ServerPlayer.class, scanBox,
                    p -> p.isAlive() && !p.isSpectator() && !p.getUUID().equals(this.throwerUUID) && !KnockoutHelper.isPlayerKnockedOut(p) && SenzuTeamworkManager.canPlayerCatchThrown(sl, this.throwerUUID, p, kind));
            for (ServerPlayer ally : nearby) {
                if (this.promptedPlayers.add(ally.getUUID())) {
                    TeamworkNetwork.sendToPlayer(ally, new SenzuCatchPromptS2C(this.getId(), this.throwerName, 28, kind));
                }
            }

            boolean inHazard = this.isInLava() || this.getY() < sl.getMinBuildHeight() + 1;
            // If it hits the ground/wall, enters a hazard, or expires without being caught (90 ticks = 4.5s)
            if (inHazard || this.onGround() || this.horizontalCollision || this.verticalCollision || this.tickCount >= 130) {
                dropAsItemAndDiscard(sl);
            }
        }
    }

    private void dropAsItemAndDiscard(ServerLevel sl) {
        if (this.consumed) return;
        this.consumed = true;
        ItemStack drop = getBeanStack().copy();
        drop.setCount(1);
        byte kind = getItemKind();

        if (kind != SenzuCatchPromptS2C.KIND_SENZU && TeamworkConfig.PROTECT_FUSION_ITEMS_FROM_HAZARDS.get()) {
            boolean hazard = this.isInLava()
                    || this.getY() < sl.getMinBuildHeight() + 1
                    || sl.getFluidState(this.blockPosition()).is(FluidTags.LAVA)
                    || sl.getFluidState(this.blockPosition().below()).is(FluidTags.LAVA);
            if (hazard && SenzuTeamworkManager.returnHazardFusionItemToThrower(sl, this.throwerUUID, drop)) {
                this.discard();
                return;
            }
        }

        ItemEntity itemEntity = new ItemEntity(sl, this.getX(), this.getY() + 0.1, this.getZ(), drop);
        itemEntity.setDefaultPickUpDelay();
        sl.addFreshEntity(itemEntity);
        SenzuTeamworkManager.registerRecentDrop(this.getId(), itemEntity.getUUID(), this.throwerUUID, kind, sl.getServer().getTickCount());
        this.discard();
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("Thrower")) {
            this.throwerUUID = tag.getUUID("Thrower");
        }
        this.throwerName = tag.getString("ThrowerName");
        if (tag.contains("Bean")) {
            ItemStack loaded = ItemStack.of(tag.getCompound("Bean"));
            this.entityData.set(DATA_ITEM, loaded);
            byte kind = tag.contains("ItemKind") ? tag.getByte("ItemKind") : SenzuTeamworkManager.detectItemKind(loaded);
            this.entityData.set(DATA_KIND, kind);
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (this.throwerUUID != null) {
            tag.putUUID("Thrower", this.throwerUUID);
        }
        tag.putString("ThrowerName", this.throwerName);
        tag.putByte("ItemKind", getItemKind());
        CompoundTag itemTag = new CompoundTag();
        getBeanStack().save(itemTag);
        tag.put("Bean", itemTag);
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
