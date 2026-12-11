package com.companheira.client;

import com.companheira.CompanionEntity;
import com.companheira.CompanionMod;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

public class CompanionRenderer extends EntityRenderer<CompanionEntity> {
    private static final Identifier TEXTURE = Identifier.of(CompanionMod.MODID, "textures/entity/companion.png");
    /** Se o modelo aparecer virado pro lado errado, ajuste aqui (90, 180, 270). */
    private static final float MODEL_YAW_OFFSET = 0f;

    public CompanionRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.4f;
    }

    @Override
    public void render(CompanionEntity e, float yaw, float tickDelta, MatrixStack m, VertexConsumerProvider vcp, int light) {
        CompanionModel model = CompanionModel.get();
        float bodyYaw = MathHelper.lerpAngleDegrees(tickDelta, e.prevBodyYaw, e.bodyYaw);
        m.push();
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-bodyYaw + MODEL_YAW_OFFSET));
        float s = e.getHeight() / model.height;
        m.scale(s, s, s);
        model.render(m.peek(), vcp.getBuffer(RenderLayer.getEntityCutoutNoCull(TEXTURE)), light, OverlayTexture.DEFAULT_UV);
        m.pop();
        super.render(e, yaw, tickDelta, m, vcp, light);
    }

    @Override
    public Identifier getTexture(CompanionEntity e) {
        return TEXTURE;
    }
}
