package com.esepibe.dmzteamwork.mixin.client;

import com.esepibe.dmzteamwork.client.ClientCarryState;
import com.esepibe.dmzteamwork.client.ClientTeamworkAnimState;
import com.esepibe.dmzteamwork.network.TeamworkActionAnimS2C;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerModel.class)
public abstract class PlayerModelCarryMixin<T extends LivingEntity> {

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void dmzTeamwork$applyTeamworkPoses(
            T entity,
            float limbSwing,
            float limbSwingAmount,
            float ageInTicks,
            float netHeadYaw,
            float headPitch,
            CallbackInfo ci
    ) {
        if (!(entity instanceof Player player)) return;
        PlayerModel<?> model = (PlayerModel<?>) (Object) this;
        int id = player.getId();

        if (ClientCarryState.isCarrying(id)) {
            // Raise right hand naturally to guide/levitate the Ki sphere while left arm & legs move freely
            float subtleFloat = Mth.sin(ageInTicks * 0.14f) * 0.05f;
            model.rightArm.xRot = -1.72f + subtleFloat;
            model.rightArm.yRot = -0.15f;
            model.rightArm.zRot = 0.12f;
            model.rightSleeve.copyFrom(model.rightArm);
            return;
        }

        if (ClientCarryState.isBeingCarried(id)) {
            float limpWave = Mth.sin(ageInTicks * 0.14f) * 0.05f;
            model.head.xRot = 0.48f + limpWave;
            model.head.yRot = 0.0f;
            model.hat.copyFrom(model.head);

            model.rightArm.xRot = 0.42f + limpWave;
            model.rightArm.zRot = 0.22f;
            model.leftArm.xRot = 0.36f - limpWave;
            model.leftArm.zRot = -0.24f;

            model.rightLeg.xRot = 0.68f + limpWave;
            model.leftLeg.xRot = 0.54f - limpWave;

            model.rightSleeve.copyFrom(model.rightArm);
            model.leftSleeve.copyFrom(model.leftArm);
            model.rightPants.copyFrom(model.rightLeg);
            model.leftPants.copyFrom(model.leftLeg);
            return;
        }

        ClientTeamworkAnimState.ActionSnapshot snap = ClientTeamworkAnimState.getActionSnapshot(id, 0.0f);
        if (snap != null && snap.envelope() > 0.01f) {
            float env = snap.envelope();
            float p = snap.progress();
            if (snap.type() == TeamworkActionAnimS2C.ACTION_THROW_SENZU) {
                float tossRot = p < 0.35f ? Mth.lerp(p / 0.35f, -0.3f, -2.45f) : Mth.lerp((p - 0.35f) / 0.65f, -2.45f, -0.95f);
                model.rightArm.xRot = Mth.lerp(env, model.rightArm.xRot, tossRot);
                model.rightArm.yRot = Mth.lerp(env, model.rightArm.yRot, 0.18f);
                model.rightSleeve.copyFrom(model.rightArm);
            } else if (snap.type() == TeamworkActionAnimS2C.ACTION_GIVE_SENZU || snap.type() == TeamworkActionAnimS2C.ACTION_GIVE_WINDUP) {
                model.rightArm.xRot = Mth.lerp(env, model.rightArm.xRot, -1.35f);
                model.body.xRot = Mth.lerp(env, model.body.xRot, 0.24f);
                model.rightSleeve.copyFrom(model.rightArm);
            } else if (snap.type() == TeamworkActionAnimS2C.ACTION_KI_HEAL) {
                float pulse = Mth.sin(ageInTicks * 0.45f) * 0.04f;
                model.body.xRot = Mth.lerp(env, model.body.xRot, 0.08f);
                model.rightArm.xRot = Mth.lerp(env, model.rightArm.xRot, -1.48f + pulse);
                model.rightArm.yRot = Mth.lerp(env, model.rightArm.yRot, -0.14f);
                model.rightArm.zRot = Mth.lerp(env, model.rightArm.zRot, 0.06f);
                model.leftArm.xRot = Mth.lerp(env, model.leftArm.xRot, -1.48f + pulse);
                model.leftArm.yRot = Mth.lerp(env, model.leftArm.yRot, 0.14f);
                model.leftArm.zRot = Mth.lerp(env, model.leftArm.zRot, -0.06f);
                model.rightSleeve.copyFrom(model.rightArm);
                model.leftSleeve.copyFrom(model.leftArm);
            } else if (snap.type() == TeamworkActionAnimS2C.ACTION_THROW_WINDUP) {
                // Pull right arm back while aiming at ally
                model.rightArm.xRot = Mth.lerp(p, model.rightArm.xRot, -2.55f);
                model.rightArm.yRot = Mth.lerp(p, model.rightArm.yRot, -0.35f);
                model.leftArm.xRot = Mth.lerp(p, model.leftArm.xRot, -1.05f);
                model.leftArm.yRot = Mth.lerp(p, model.leftArm.yRot, 0.30f);
                model.rightSleeve.copyFrom(model.rightArm);
                model.leftSleeve.copyFrom(model.leftArm);
            } else if (snap.type() == TeamworkActionAnimS2C.ACTION_CATCH_ITEM) {
                // Reach both hands forward/up to grab the item mid-air
                float grabRot = p < 0.45f ? Mth.lerp(p / 0.45f, -0.6f, -1.75f) : Mth.lerp((p - 0.45f) / 0.55f, -1.75f, -1.05f);
                model.rightArm.xRot = Mth.lerp(env, model.rightArm.xRot, grabRot);
                model.rightArm.yRot = Mth.lerp(env, model.rightArm.yRot, -0.28f);
                model.leftArm.xRot = Mth.lerp(env, model.leftArm.xRot, grabRot);
                model.leftArm.yRot = Mth.lerp(env, model.leftArm.yRot, 0.28f);
                model.rightSleeve.copyFrom(model.rightArm);
                model.leftSleeve.copyFrom(model.leftArm);
            }
        }
    }
}
