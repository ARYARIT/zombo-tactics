package com.example.zombietactics.client;

import com.example.zombietactics.ZombieTactics;
import com.example.zombietactics.variant.BomberZombie;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;

public class BomberGearLayer extends RenderLayer<BomberZombie, BomberModel> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(ZombieTactics.MODID, "textures/entity/dynamite_belt.png");

    private final ModelPart belt;
    private final ModelPart sticks;

    public BomberGearLayer(RenderLayerParent<BomberZombie, BomberModel> parent, ModelPart root) {
        super(parent);
        this.belt = root.getChild("belt");
        this.sticks = root.getChild("sticks");
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, BomberZombie entity,
                       float limbSwing, float limbSwingAmount, float partialTicks, float ageInTicks, float netHeadYaw,
                       float headPitch) {
        int overlay = LivingEntityRenderer.getOverlayCoords(entity, 0.0F);
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        poseStack.pushPose();
        getParentModel().body.translateAndRotate(poseStack);
        belt.render(poseStack, consumer, packedLight, overlay);
        sticks.render(poseStack, consumer, packedLight, overlay);
        poseStack.popPose();
        if (!entity.isArmed()) {
            return;
        }
        float swing = entity.getAttackAnim(partialTicks);
        poseStack.pushPose();
        getParentModel().body.translateAndRotate(poseStack);
        poseStack.translate(0.0F, -0.35F + swing * 0.2F, -swing * 0.5F);
        poseStack.scale(0.6F, -0.6F, -0.6F);
        poseStack.translate(-0.5F, 0.0F, -0.5F);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(Blocks.TNT.defaultBlockState(), poseStack, buffer,
                packedLight, OverlayTexture.NO_OVERLAY);
        poseStack.popPose();
    }
}
