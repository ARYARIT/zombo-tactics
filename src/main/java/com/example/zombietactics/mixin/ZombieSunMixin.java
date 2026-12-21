package com.example.zombietactics.mixin;

import com.example.zombietactics.Settings;
import com.example.zombietactics.TacticalEvents;
import net.minecraft.world.entity.monster.Zombie;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Zombie.class)
public abstract class ZombieSunMixin {
    @Inject(method = "isSunSensitive", at = @At("HEAD"), cancellable = true)
    private void zombietactics$sunImmune(CallbackInfoReturnable<Boolean> cir) {
        if (Settings.sunImmune && TacticalEvents.isTactical((Zombie) (Object) this)) {
            cir.setReturnValue(false);
        }
    }
}
