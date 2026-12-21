package com.example.zombietactics.client;

import com.example.zombietactics.variant.BomberZombie;
import net.minecraft.client.model.ZombieModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

public class BomberModel extends ZombieModel<BomberZombie> {
    public BomberModel(ModelPart root) {
        super(root);
    }

    @Override
    public void setupAnim(BomberZombie entity, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        super.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
        if (entity.isWindingUp()) {
            float shake = Mth.sin(ageInTicks * 2.4F) * 0.1F;
            this.rightArm.xRot = -3.4F + shake;
            this.leftArm.xRot = -3.4F - shake;
            this.rightArm.yRot = 0.0F;
            this.leftArm.yRot = 0.0F;
            this.rightArm.zRot = 0.05F;
            this.leftArm.zRot = -0.05F;
        } else if (entity.isArmed()) {
            float x = -2.9F + this.attackTime * 1.6F;
            this.rightArm.xRot = x;
            this.leftArm.xRot = x;
            this.rightArm.yRot = 0.0F;
            this.leftArm.yRot = 0.0F;
            this.rightArm.zRot = 0.05F;
            this.leftArm.zRot = -0.05F;
        }
    }
}
