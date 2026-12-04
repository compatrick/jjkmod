package com.jjkmod.client;

import com.jjkmod.client.model.GodRegaliaModel;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;

/** Draws the Full God regalia on any player whose synced form is "god" (Phase 9). */
public class GodRegaliaLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    private final GodRegaliaModel robes;
    private final GodRegaliaModel glow;

    public GodRegaliaLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent, EntityModelSet models) {
        super(parent);
        this.robes = new GodRegaliaModel(models.bakeLayer(GodRegaliaModel.ROBES));
        this.glow = new GodRegaliaModel(models.bakeLayer(GodRegaliaModel.GLOW));
    }

    /** Entity id -> form, from the server's FormSync messages. Cleared when leaving a world (ids are per-world). */
    private static final java.util.Map<Integer, String> FORMS = new java.util.concurrent.ConcurrentHashMap<>();

    public static void setForm(int entityId, String form) {
        if (form == null || form.isEmpty()) FORMS.remove(entityId);
        else FORMS.put(entityId, form);
    }

    public static void clearForms() {
        FORMS.clear();
    }

    static boolean isGod(int entityId) {
        return "god".equals(FORMS.get(entityId));
    }

    @Override
    public void submit(PoseStack pose, SubmitNodeCollector nodes, int light, AvatarRenderState s, float yRot, float xRot) {
        if (s.isInvisible || !isGod(s.id)) return;
        GodRegaliaModel.Pose p = GodRegaliaModel.Pose.of(getParentModel(), s.ageInTicks);
        nodes.submitModel(robes, p, pose, RenderTypes.entityCutoutNoCull(GodRegaliaModel.TEXTURE), light,
                OverlayTexture.NO_OVERLAY, s.outlineColor, null);
        nodes.submitModel(glow, p, pose, RenderTypes.entityCutoutNoCull(GodRegaliaModel.TEXTURE), LightTexture.FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY, s.outlineColor, null);
    }
}
