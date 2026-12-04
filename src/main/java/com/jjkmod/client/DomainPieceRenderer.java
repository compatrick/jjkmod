package com.jjkmod.client;

import com.jjkmod.client.model.DomainPieceModel;
import com.jjkmod.client.model.DomainPieceModels;
import com.jjkmod.content.DomainPiece;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;

import java.util.HashMap;
import java.util.Map;

/** Draws a Domain Expansion's set piece, scaled to the domain's radius. */
public class DomainPieceRenderer extends EntityRenderer<DomainPiece, DomainPieceRenderer.State> {
    public static class State extends EntityRenderState {
        public String kind = "";
        public float radius = 16f;
        public float yRot;
    }

    private final Map<String, DomainPieceModel[]> models = new HashMap<>();

    public DomainPieceRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        DomainPieceModels.LAYERS.forEach((kind, l) -> models.put(kind,
                new DomainPieceModel[]{new DomainPieceModel(ctx.bakeLayer(l.solid())), new DomainPieceModel(ctx.bakeLayer(l.glow()))}));
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(DomainPiece e, State s, float partialTick) {
        super.extractRenderState(e, s, partialTick);
        s.kind = e.kind();
        s.radius = e.radius();
        s.yRot = e.getYRot();
    }

    @Override
    protected boolean affectedByCulling(DomainPiece e) {
        return false; // the piece spans the whole domain; its tiny box would cull it as soon as the centre leaves view
    }

    @Override
    public void submit(State s, PoseStack pose, SubmitNodeCollector nodes, CameraRenderState camera) {
        DomainPieceModel[] m = models.get(s.kind);
        if (m != null) {
            float scale = s.radius / DomainPieceModels.DESIGN_RADIUS;
            pose.pushPose();
            // Same orientation as mobs: the model's -z (front) faces the direction the caster faced.
            pose.mulPose(Axis.YP.rotationDegrees(180f - s.yRot));
            pose.scale(-scale, -scale, scale);
            var type = RenderTypes.entityCutoutNoCull(DomainPieceModels.TEXTURE);
            nodes.submitModel(m[0], s.ageInTicks, pose, type, s.lightCoords, OverlayTexture.NO_OVERLAY, s.outlineColor, null);
            nodes.submitModel(m[1], s.ageInTicks, pose, type, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, s.outlineColor, null);
            pose.popPose();
        }
        super.submit(s, pose, nodes, camera);
    }
}
