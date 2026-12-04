package com.jjkmod.client;

import com.jjkmod.client.model.FoxSpiritModel;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;

/**
 * Draws a player in Fox form as the Fox Spirit instead of their own body (spec 8: "transform into a fox"; their own skin
 * comes back when the form ends). The form already shrinks the player to half scale; the fox is drawn a little larger
 * than that so it is about as tall as the shrunken hitbox and reads clearly in VR.
 */
public final class FoxFormRenderer {
    private FoxFormRenderer() {}

    /** Fox size relative to the player's (already halved) render scale. */
    static final float FOX_SCALE = 1.6f;

    private static FoxSpiritModel model;

    public static void onRenderPlayer(RenderPlayerEvent.Pre<?> e) {
        AvatarRenderState s = e.getRenderState();
        if (!"fox".equals(ClientForms.get(s.id))) return;
        e.setCanceled(true);
        if (s.isInvisible) return;
        if (model == null) model = new FoxSpiritModel(Minecraft.getInstance().getEntityModels().bakeLayer(FoxSpiritModel.LAYER));
        var pose = e.getPoseStack();
        pose.pushPose();
        float scale = s.scale * FOX_SCALE;
        pose.scale(scale, scale, scale);
        pose.mulPose(Axis.YP.rotationDegrees(180f - s.bodyRot));
        pose.scale(-1, -1, 1);
        pose.translate(0, -1.501f, 0);
        var foxPose = new FoxSpiritModel.Pose(s.walkAnimationPos, s.walkAnimationSpeed, s.ageInTicks, s.yRot, s.xRot, s.isCrouching);
        e.getSubmitNodeCollector().submitModel(model, foxPose, pose, RenderTypes.entityCutoutNoCull(FoxSpiritModel.TEXTURE),
                s.lightCoords, LivingEntityRenderer.getOverlayCoords(s, 0f), s.outlineColor, null);
        pose.popPose();
    }
}
