package com.jjkmod.client;

import com.jjkmod.client.model.GodRegaliaModel;
import com.jjkmod.client.model.HeianArmsModel;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;

/**
 * Sukuna's markings (spec 5): drawn over the player's own skin, never replacing it. Sukuna: red eyes, the black lines
 * under the eyes, forehead and chest marks, wrist bands. Heian Era adds a second pair of red eyes above the first, a
 * mouth on the stomach, and a second, animated pair of arms wearing the player's own arm skin.
 */
public class SukunaMarkingsLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    public static final Identifier SUKUNA = Identifier.fromNamespaceAndPath("jjkmod", "textures/entity/sukuna_markings.png");
    public static final Identifier HEIAN = Identifier.fromNamespaceAndPath("jjkmod", "textures/entity/heian_markings.png");

    private final HeianArmsModel wideArms;
    private final HeianArmsModel slimArms;

    public SukunaMarkingsLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent, EntityModelSet models) {
        super(parent);
        this.wideArms = new HeianArmsModel(models.bakeLayer(HeianArmsModel.WIDE));
        this.slimArms = new HeianArmsModel(models.bakeLayer(HeianArmsModel.SLIM));
    }

    @Override
    public void submit(PoseStack pose, SubmitNodeCollector nodes, int light, AvatarRenderState s, float yRot, float xRot) {
        String form = ClientForms.get(s.id);
        boolean heian = "heian".equals(form);
        if (s.isInvisible || !(heian || "sukuna".equals(form))) return;
        // The player model re-drawn with the markings texture, in a later order bucket so it sits on top of the skin.
        coloredCutoutModelCopyLayerRender(getParentModel(), heian ? HEIAN : SUKUNA, pose, nodes, light, s, 0xFFFFFFFF, 1);
        if (heian) {
            HeianArmsModel arms = s.skin.model() == PlayerModelType.SLIM ? slimArms : wideArms;
            nodes.submitModel(arms, GodRegaliaModel.Pose.of(getParentModel(), s.ageInTicks), pose,
                    RenderTypes.entityCutoutNoCull(s.skin.body().texturePath()), light,
                    LivingEntityRenderer.getOverlayCoords(s, 0f), s.outlineColor, null);
        }
    }
}
