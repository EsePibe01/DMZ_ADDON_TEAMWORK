package com.esepibe.dmzteamwork.client;

import com.esepibe.dmzteamwork.DmzTeamworkMod;
import com.esepibe.dmzteamwork.config.TeamworkConfig;
import com.esepibe.dmzteamwork.logic.BarrierColorHelper;
import com.esepibe.dmzteamwork.network.CombatPingC2S;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Mod.EventBusSubscriber(modid = DmzTeamworkMod.MOD_ID, value = Dist.CLIENT)
public final class ClientCarryRenderHandler {

    private static boolean pushedCarryPose = false;
    private static final Map<Integer, Integer> SPHERE_START_TICK = new ConcurrentHashMap<>();

    private ClientCarryRenderHandler() {}

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        pushedCarryPose = false;
        SPHERE_START_TICK.clear();
        ClientCarryState.clear();
    }

    @SubscribeEvent
    public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        pushedCarryPose = false;
        Player target = event.getEntity();
        if (!ClientCarryState.isBeingCarried(target.getId())) return;

        Minecraft mc = Minecraft.getInstance();
        int carrierId = ClientCarryState.getCarrierFor(target.getId());
        if (mc.level == null || carrierId < 0) return;

        Entity carrierEntity = mc.level.getEntity(carrierId);
        if (!(carrierEntity instanceof Player carrier)) return;

        boolean useSphere = TeamworkConfig.ENABLE_KI_LEVITATION_SPHERE.get() || ClientTeamworkAnimState.isPlayerFlying(carrier);

        // On ground, hide carried body from carrier's first-person view so it never blocks vision
        if (!useSphere && mc.player != null && mc.player.getId() == carrier.getId() && mc.options.getCameraType().isFirstPerson()) {
            event.setCanceled(true);
            return;
        }

        float partial = event.getPartialTick();
        float bodyYaw = Mth.lerp(partial, carrier.yBodyRotO, carrier.yBodyRot);

        PoseStack ps = event.getPoseStack();
        ps.pushPose();
        pushedCarryPose = true;

        if (useSphere) {
            ps.translate(0.0, 0.65, 0.0);
            ps.mulPose(Axis.YP.rotationDegrees(-bodyYaw));
            ps.mulPose(Axis.XP.rotationDegrees(78.0f));
            ps.translate(0.0, -0.55, 0.0);
        } else {
            double walkSpeed = carrier.walkAnimation.speed(partial);
            float bob = Mth.sin(carrier.walkAnimation.position(partial) * 0.6662f * 2.0f) * 0.045f * (float) walkSpeed;
            ps.translate(0.0, 0.34 + bob, 0.0);
            ps.mulPose(Axis.YP.rotationDegrees(-bodyYaw));
            ps.translate(0.18, 0.12, -0.32);
            ps.mulPose(Axis.ZP.rotationDegrees(92.0f));
            ps.mulPose(Axis.XP.rotationDegrees(16.0f));
        }
    }

    @SubscribeEvent
    public static void onRenderPlayerPost(RenderPlayerEvent.Post event) {
        if (!pushedCarryPose) return;
        pushedCarryPose = false;
        event.getPoseStack().popPose();
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        float partial = event.getPartialTick();
        Vec3 camPos = event.getCamera().getPosition();
        PoseStack ps = event.getPoseStack();

        if (TeamworkConfig.ENABLE_KI_SENSE_COMBAT_MARKERS.get() && mc.player != null) {
            renderKiSenseCombatMarkers(mc, ps, camPos, partial);
        }

        if (!TeamworkConfig.ENABLE_KI_LEVITATION_SPHERE.get()) return;

        SPHERE_START_TICK.keySet().removeIf(id -> !ClientCarryState.isBeingCarried(id));

        for (Player carried : mc.level.players()) {
            int carriedId = carried.getId();
            if (!ClientCarryState.isBeingCarried(carriedId)) continue;
            int carrierId = ClientCarryState.getCarrierFor(carriedId);
            if (carrierId < 0) continue;

            Entity carrierEntity = mc.level.getEntity(carrierId);
            if (!(carrierEntity instanceof Player carrier)) continue;

            int startTick = SPHERE_START_TICK.computeIfAbsent(carriedId, k -> carried.tickCount);
            float age = Math.max(0.0f, (carried.tickCount - startTick) + partial);
            float t = Mth.clamp(age / 6.0f, 0.0f, 1.0f);
            float easeOut = 1.0f - (1.0f - t) * (1.0f - t) * (1.0f - t);
            float introScale = Mth.lerp(easeOut, 0.25f, 1.0f);

            Vec3 pos = carried.getPosition(partial);
            int rgb = BarrierColorHelper.resolveBarrierColorRgb(carrier);
            float pulse = 1.0f + Mth.sin((carried.tickCount + partial) * 0.18f) * 0.035f;

            boolean isLocalCarriedFirstPerson = mc.player != null
                    && mc.player.getId() == carriedId
                    && mc.options.getCameraType().isFirstPerson();
            float outerAlpha = (isLocalCarriedFirstPerson ? 0.11f : 0.22f) * easeOut;
            float innerAlpha = (isLocalCarriedFirstPerson ? 0.06f : 0.14f) * easeOut;

            ps.pushPose();
            ps.translate(pos.x - camPos.x, pos.y - camPos.y + 0.72, pos.z - camPos.z);
            ps.mulPose(Axis.YP.rotationDegrees((carried.tickCount + partial) * 2.2f));
            renderKiLevitationSphere(ps, 1.18f * pulse * introScale, rgb, outerAlpha, innerAlpha);
            ps.popPose();
        }
    }

    private static void renderKiSenseCombatMarkers(Minecraft mc, PoseStack ps, Vec3 camPos, float partial) {
        Player local = mc.player;
        if (local == null || mc.level == null || mc.level.players().size() <= 1) return;

        int lockedThrowId = ClientSenzuCatchHud.isThrowCharging() ? ClientSenzuCatchHud.getLockedThrowTargetId() : -1;
        int lockedGiveId = ClientSenzuCatchHud.isGiveCharging() ? ClientSenzuCatchHud.getGiveTargetId() : -1;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        for (Player p : mc.level.players()) {
            if (p == local || !p.isAlive() || p.isSpectator()) continue;
            Vec3 pos = p.getPosition(partial);
            double distSq = local.distanceToSqr(p);

            // 1. 3D Lock-On Ring around the selected ally while charging Throw (I) or Give Senzu (K)
            if (p.getId() == lockedThrowId || p.getId() == lockedGiveId) {
                int rgb = BarrierColorHelper.resolveBarrierColorRgb(p);
                float r = ((rgb >> 16) & 0xFF) / 255.0f;
                float g = ((rgb >> 8) & 0xFF) / 255.0f;
                float b = (rgb & 0xFF) / 255.0f;
                float spin = (p.tickCount + partial) * 5.0f;
                float bob = Mth.sin((p.tickCount + partial) * 0.25f) * 0.08f;

                ps.pushPose();
                ps.translate(pos.x - camPos.x, pos.y - camPos.y + p.getBbHeight() * 0.52 + bob, pos.z - camPos.z);
                ps.mulPose(Axis.YP.rotationDegrees(spin));
                drawEnergyRing(ps.last().pose(), 0.72f, 0.045f, 24, r, g, b, 0.65f);
                ps.mulPose(Axis.XP.rotationDegrees(18.0f));
                drawEnergyRing(ps.last().pose(), 0.82f, 0.025f, 24, Math.min(1.0f, r + 0.25f), Math.min(1.0f, g + 0.25f), Math.min(1.0f, b + 0.25f), 0.40f);
                ps.popPose();
            }

            // 1.5 Active Combat Ping 3D Ki-Sense Beacon (4 seconds)
            byte activePing = ClientSenzuCatchHud.getActivePingType(p.getId());
            if (activePing != 0 && distSq <= 64.0 * 64.0) {
                float pulse = 0.65f + 0.35f * Mth.sin((p.tickCount + partial) * 0.32f);
                float pr = activePing == CombatPingC2S.PING_SENZU ? 0.32f : 1.0f;
                float pg = activePing == CombatPingC2S.PING_SENZU ? 1.0f : (activePing == CombatPingC2S.PING_KO ? 0.30f : 0.78f);
                float pb = activePing == CombatPingC2S.PING_SENZU ? 0.62f : (activePing == CombatPingC2S.PING_KO ? 0.42f : 0.25f);
                ps.pushPose();
                ps.translate(pos.x - camPos.x, pos.y - camPos.y + 0.14, pos.z - camPos.z);
                drawEnergyRing(ps.last().pose(), 0.82f + 0.12f * pulse, 0.055f, 24, pr, pg, pb, 0.62f * pulse);
                drawEnergyRing(ps.last().pose(), 1.18f + 0.16f * (1.0f - pulse), 0.032f, 24, 1.0f, 1.0f, 1.0f, 0.28f * pulse);
                drawVerticalPillar(ps.last().pose(), 0.24f, 3.2f, 12, pr, pg, pb, 0.16f * pulse);
                ps.popPose();
            }

            if (!ClientSenzuCatchHud.isInLocalParty(p.getUUID())) continue;

            // 2. 3D KO Ki-Sense Beacon (crimson pulsing ground ring + vertical light pillar)
            if (ClientSenzuCatchHud.isClientPlayerKnockedOut(p) && distSq <= 64.0 * 64.0) {
                if (!ClientCarryState.isBeingCarried(p.getId())) {
                    float pulse = 0.65f + 0.35f * Mth.sin((p.tickCount + partial) * 0.24f);
                    float ringRadius = 0.85f + 0.14f * Mth.sin((p.tickCount + partial) * 0.18f);

                    ps.pushPose();
                    ps.translate(pos.x - camPos.x, pos.y - camPos.y + 0.12, pos.z - camPos.z);
                    drawEnergyRing(ps.last().pose(), ringRadius, 0.06f, 24, 1.0f, 0.30f, 0.42f, 0.55f * pulse);
                    drawVerticalPillar(ps.last().pose(), 0.26f, 3.2f, 12, 1.0f, 0.35f, 0.48f, 0.16f * pulse);
                    ps.popPose();
                }
                continue;
            }

            // 3. Subtle Critical-HP Ki Pulse (<= 30% HP within 28 blocks)
            if (distSq <= 28.0 * 28.0 && ClientSenzuCatchHud.getAllyHealthRatio(p) <= 0.30f) {
                float pulse = 0.55f + 0.45f * Mth.sin((p.tickCount + partial) * 0.30f);
                ps.pushPose();
                ps.translate(pos.x - camPos.x, pos.y - camPos.y + 0.18, pos.z - camPos.z);
                ps.mulPose(Axis.YP.rotationDegrees((p.tickCount + partial) * 3.0f));
                drawEnergyRing(ps.last().pose(), 0.68f, 0.04f, 20, 1.0f, 0.72f, 0.28f, 0.45f * pulse);
                ps.popPose();
            }
        }

        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static void drawVerticalPillar(Matrix4f mat, float radius, float height, int segments, float r, float g, float b, float baseAlpha) {
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.getBuilder();
        buf.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < segments; i++) {
            float a0 = (float) (2.0 * Math.PI * i / segments);
            float a1 = (float) (2.0 * Math.PI * (i + 1) / segments);
            float x0 = radius * Mth.cos(a0), z0 = radius * Mth.sin(a0);
            float x1 = radius * Mth.cos(a1), z1 = radius * Mth.sin(a1);

            buf.vertex(mat, x0, 0.0f, z0).color(r, g, b, baseAlpha).endVertex();
            buf.vertex(mat, x1, 0.0f, z1).color(r, g, b, baseAlpha).endVertex();
            buf.vertex(mat, x1 * 0.45f, height, z1 * 0.45f).color(r, g, b, 0.0f).endVertex();

            buf.vertex(mat, x0, 0.0f, z0).color(r, g, b, baseAlpha).endVertex();
            buf.vertex(mat, x1 * 0.45f, height, z1 * 0.45f).color(r, g, b, 0.0f).endVertex();
            buf.vertex(mat, x0 * 0.45f, height, z0 * 0.45f).color(r, g, b, 0.0f).endVertex();
        }
        tess.end();
    }

    private static void renderKiLevitationSphere(PoseStack ps, float radius, int rgb, float outerAlpha, float innerAlpha) {
        float r = ((rgb >> 16) & 0xFF) / 255.0f;
        float g = ((rgb >> 8) & 0xFF) / 255.0f;
        float b = (rgb & 0xFF) / 255.0f;
        float br = Math.min(1.0f, r + 0.25f);
        float bg = Math.min(1.0f, g + 0.25f);
        float bb = Math.min(1.0f, b + 0.25f);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        // Outer translucent Ki barrier shell
        drawUvSphere(ps.last().pose(), radius, 14, 20, r, g, b, outerAlpha);
        // Inner softer core glow
        drawUvSphere(ps.last().pose(), radius * 0.86f, 12, 16, br, bg, bb, innerAlpha);

        // Sleek tilted energy meridian ring accent
        ps.pushPose();
        ps.mulPose(Axis.XP.rotationDegrees(24.0f));
        ps.mulPose(Axis.ZP.rotationDegrees(-16.0f));
        drawEnergyRing(ps.last().pose(), radius * 1.02f, 0.045f, 28, br, bg, bb, outerAlpha * 1.15f);
        ps.popPose();

        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static void drawEnergyRing(Matrix4f mat, float radius, float halfHeight, int segments, float r, float g, float b, float a) {
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.getBuilder();
        buf.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < segments; i++) {
            float a0 = (float) (2.0 * Math.PI * i / segments);
            float a1 = (float) (2.0 * Math.PI * (i + 1) / segments);
            float x0 = radius * Mth.cos(a0), z0 = radius * Mth.sin(a0);
            float x1 = radius * Mth.cos(a1), z1 = radius * Mth.sin(a1);

            buf.vertex(mat, x0, -halfHeight, z0).color(r, g, b, a).endVertex();
            buf.vertex(mat, x1, -halfHeight, z1).color(r, g, b, a).endVertex();
            buf.vertex(mat, x1, halfHeight, z1).color(r, g, b, a).endVertex();

            buf.vertex(mat, x0, -halfHeight, z0).color(r, g, b, a).endVertex();
            buf.vertex(mat, x1, halfHeight, z1).color(r, g, b, a).endVertex();
            buf.vertex(mat, x0, halfHeight, z0).color(r, g, b, a).endVertex();
        }
        tess.end();
    }

    private static void drawUvSphere(Matrix4f mat, float radius, int stacks, int slices, float r, float g, float b, float a) {
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.getBuilder();
        buf.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

        for (int i = 0; i < stacks; i++) {
            float phi0 = (float) (Math.PI * i / stacks);
            float phi1 = (float) (Math.PI * (i + 1) / stacks);
            float sinPhi0 = Mth.sin(phi0);
            float cosPhi0 = Mth.cos(phi0);
            float sinPhi1 = Mth.sin(phi1);
            float cosPhi1 = Mth.cos(phi1);

            for (int j = 0; j < slices; j++) {
                float theta0 = (float) (2.0 * Math.PI * j / slices);
                float theta1 = (float) (2.0 * Math.PI * (j + 1) / slices);
                float sinT0 = Mth.sin(theta0);
                float cosT0 = Mth.cos(theta0);
                float sinT1 = Mth.sin(theta1);
                float cosT1 = Mth.cos(theta1);

                float x00 = radius * sinPhi0 * cosT0, y00 = radius * cosPhi0, z00 = radius * sinPhi0 * sinT0;
                float x10 = radius * sinPhi1 * cosT0, y10 = radius * cosPhi1, z10 = radius * sinPhi1 * sinT0;
                float x11 = radius * sinPhi1 * cosT1, y11 = radius * cosPhi1, z11 = radius * sinPhi1 * sinT1;
                float x01 = radius * sinPhi0 * cosT1, y01 = radius * cosPhi0, z01 = radius * sinPhi0 * sinT1;

                buf.vertex(mat, x00, y00, z00).color(r, g, b, a).endVertex();
                buf.vertex(mat, x10, y10, z10).color(r, g, b, a).endVertex();
                buf.vertex(mat, x11, y11, z11).color(r, g, b, a).endVertex();

                buf.vertex(mat, x00, y00, z00).color(r, g, b, a).endVertex();
                buf.vertex(mat, x11, y11, z11).color(r, g, b, a).endVertex();
                buf.vertex(mat, x01, y01, z01).color(r, g, b, a).endVertex();
            }
        }
        tess.end();
    }
}
