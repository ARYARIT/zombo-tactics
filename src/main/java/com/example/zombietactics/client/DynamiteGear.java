package com.example.zombietactics.client;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

public final class DynamiteGear {
    private DynamiteGear() {}

    public static LayerDefinition createBelt() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("belt", CubeListBuilder.create().texOffs(0, 0)
                .addBox(-4.5F, 9.0F, -2.5F, 9.0F, 2.0F, 5.0F), PartPose.ZERO);
        CubeListBuilder sticks = CubeListBuilder.create();
        for (int i = 0; i < 4; i++) {
            sticks.texOffs(32, 0).addBox(-3.5F + i * 2.0F, 7.0F, -3.5F, 1.0F, 5.0F, 1.0F);
        }
        sticks.texOffs(32, 0).addBox(-5.0F, 7.0F, -1.0F, 1.0F, 5.0F, 1.0F);
        sticks.texOffs(32, 0).addBox(4.0F, 7.0F, -1.0F, 1.0F, 5.0F, 1.0F);
        root.addOrReplaceChild("sticks", sticks, PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 32);
    }

    public static LayerDefinition createVest() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("vest", CubeListBuilder.create().texOffs(0, 0)
                .addBox(-4.5F, 0.0F, -2.5F, 9.0F, 12.0F, 5.0F), PartPose.ZERO);
        CubeListBuilder sticks = CubeListBuilder.create();
        for (int row = 0; row < 2; row++) {
            for (int col = 0; col < 3; col++) {
                sticks.texOffs(32, 0).addBox(-3.0F + col * 2.5F, 1.5F + row * 5.0F, -3.5F, 1.0F, 4.0F, 1.0F);
            }
        }
        sticks.texOffs(32, 0).addBox(-1.5F, 0.0F, 2.5F, 3.0F, 1.0F, 1.0F);
        root.addOrReplaceChild("sticks", sticks, PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 32);
    }
}
