package com.example.zombietactics;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.entity.vehicle.Boat;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.living.LivingBreatheEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

@EventBusSubscriber(modid = ZombieTactics.MODID)
public final class AntiCheese {
    private static final String SEATED = "ztSeated";
    private static final String NO_SEAT_UNTIL = "ztNoSeatUntil";

    private AntiCheese() {}

    private static boolean trap(Entity e) {
        return e instanceof Boat || e instanceof AbstractMinecart;
    }

    @SubscribeEvent
    public static void onTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Zombie z) || !(z.level() instanceof ServerLevel level)
                || !Settings.boatEscape || !TacticalEvents.isTactical(z) || Settings.paused || z.isNoAi()) {
            return;
        }
        if (z.getVehicle() == null || !trap(z.getVehicle())) {
            z.getPersistentData().remove(SEATED);
            return;
        }
        int seated = z.getPersistentData().getInt(SEATED) + 1;
        z.getPersistentData().putInt(SEATED, seated);
        double maturity = com.example.zombietactics.learning.Evolution.maturity(
                com.example.zombietactics.learning.Evolution.day(level));
        if (seated >= 60 - (int) (40 * maturity)) {
            z.stopRiding();
            z.getPersistentData().remove(SEATED);
            z.getPersistentData().putLong(NO_SEAT_UNTIL, level.getGameTime() + 200);
        }
    }

    @SubscribeEvent
    public static void onBreathe(LivingBreatheEvent event) {
        if (Settings.drowning && event.getEntity() instanceof Zombie z && TacticalEvents.isTactical(z) && z.getType() != EntityType.DROWNED
                && z.isEyeInFluid(FluidTags.WATER)) {
            event.setCanBreathe(false);
            event.setConsumeAirAmount(1);
        }
    }

    @SubscribeEvent
    public static void onMount(EntityMountEvent event) {
        if (event.isMounting() && trap(event.getEntityBeingMounted())
                && event.getEntityMounting() instanceof Zombie z && TacticalEvents.isTactical(z)
                && z.getPersistentData().getLong(NO_SEAT_UNTIL) > z.level().getGameTime()) {
            event.setCanceled(true);
        }
    }
}
