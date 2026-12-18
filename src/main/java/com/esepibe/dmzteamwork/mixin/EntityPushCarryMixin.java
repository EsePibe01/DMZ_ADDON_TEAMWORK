package com.esepibe.dmzteamwork.mixin;

import com.esepibe.dmzteamwork.client.ClientCarryState;
import com.esepibe.dmzteamwork.logic.TeamworkCarryManager;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class EntityPushCarryMixin {

    @Inject(method = "push(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true)
    private void dmzTeamwork$preventCarryPush(Entity other, CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        if (!(self instanceof Player p1) || !(other instanceof Player p2)) return;

        if (self.level().isClientSide()) {
            Boolean isPair = DistExecutor.unsafeCallWhenOn(Dist.CLIENT,
                    () -> () -> ClientCarryState.isCarryPair(p1.getId(), p2.getId()));
            if (Boolean.TRUE.equals(isPair)) {
                ci.cancel();
            }
        } else if (TeamworkCarryManager.isCarryPair(p1.getUUID(), p2.getUUID())) {
            ci.cancel();
        }
    }
}
