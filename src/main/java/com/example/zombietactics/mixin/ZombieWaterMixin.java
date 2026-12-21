package com.example.zombietactics.mixin;

import com.example.zombietactics.TacticalEvents;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.monster.Zombie;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({Zombie.class, Husk.class})
public abstract class ZombieWaterMixin {
    @Inject(method = "convertsInWater", at = @At("HEAD"), cancellable = true)
    private void zombietactics$noConversion(CallbackInfoReturnable<Boolean> cir) {
        if (com.example.zombietactics.Settings.drowning && TacticalEvents.isTactical((Zombie) (Object) this)) {
            cir.setReturnValue(false);
        }
    }
}
