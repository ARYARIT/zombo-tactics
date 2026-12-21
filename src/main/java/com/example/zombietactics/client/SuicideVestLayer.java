package com.example.zombietactics.client;

import com.example.zombietactics.ZombieTactics;
import com.example.zombietactics.variant.SuicideZombie;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.ZombieModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;

public class SuicideVestLayer<T extends SuicideZombie> extends RenderLayer<T, ZombieModel<T>> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(ZombieTactics.MODID, "textures/entity/suicide_vest.png");

    private final ModelPart vest;
    private final ModelPart sticks;

    public SuicideVestLayer(RenderLayerParent<T, ZombieModel<T>> parent, ModelPart root) {
        super(parent);
        this.vest = root.getChild("vest");
        this.sticks = root.getChild("sticks");
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, T entity, float limbSwing,
                       float limbSwingAmount, float partialTicks, float ageInTicks, float netHeadYaw, float headPitch) {
        int overlay = LivingEntityRenderer.getOverlayCoords(entity, 0.0F);
        int period = Math.max(2, entity.getBlink());
        boolean on = ((int) Math.floor(ageInTicks)) % period < Math.max(1, period / 2);
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        poseStack.pushPose();
        getParentModel().body.translateAndRotate(poseStack);
        vest.render(poseStack, consumer, packedLight, overlay);
        if (on) {
            sticks.render(poseStack, consumer, LightTexture.FULL_BRIGHT, overlay, 0xFFFFFFFF);
        } else {
            sticks.render(poseStack, consumer, packedLight, overlay, 0xFF883333);
        }
        poseStack.popPose();
    }
}
