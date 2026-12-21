package com.example.zombietactics.client;

import com.example.zombietactics.variant.ClimberZombie;
import net.minecraft.client.model.ZombieModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

public class ClimberModel extends ZombieModel<ClimberZombie> {
    public ClimberModel(ModelPart root) {
        super(root);
    }

    @Override
    public void setupAnim(ClimberZombie entity, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        super.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
        int state = entity.getClimbState();
        if (state == 1) {
            float phase = ageInTicks * 0.4F;
            this.rightArm.xRot = -2.7F + Mth.sin(phase) * 0.55F;
            this.leftArm.xRot = -2.7F - Mth.sin(phase) * 0.55F;
            this.rightArm.zRot = 0.12F;
            this.leftArm.zRot = -0.12F;
            this.rightLeg.xRot = Mth.sin(phase) * 0.7F;
            this.leftLeg.xRot = -Mth.sin(phase) * 0.7F;
        } else if (state == 2) {
            this.rightArm.xRot = -2.4F + Mth.sin(ageInTicks * 1.9F) * 0.9F;
            this.leftArm.xRot = -2.4F + Mth.cos(ageInTicks * 1.7F) * 0.9F;
            this.rightArm.zRot = 0.5F + Mth.sin(ageInTicks * 1.3F) * 0.4F;
            this.leftArm.zRot = -0.5F - Mth.cos(ageInTicks * 1.5F) * 0.4F;
            this.rightLeg.xRot = Mth.sin(ageInTicks * 1.6F) * 0.8F;
            this.leftLeg.xRot = Mth.cos(ageInTicks * 1.4F) * 0.8F;
        }
    }
}
