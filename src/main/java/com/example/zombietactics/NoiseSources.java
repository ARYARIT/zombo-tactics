package com.example.zombietactics;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid = ZombieTactics.MODID)
public final class NoiseSources {
    private static final class Dig {
        final BlockPos pos;
        long lastPulse;
        long lastSwing;

        Dig(BlockPos pos, long now) {
            this.pos = pos;
            this.lastPulse = now;
            this.lastSwing = now;
        }
    }

    private static final Map<UUID, Dig> DIGS = new HashMap<>();

    private NoiseSources() {}

    public static void clear() {
        DIGS.clear();
    }

    @SubscribeEvent
    public static void onLeftClick(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof ServerPlayer p)) {
            return;
        }
        if (event.getAction() != PlayerInteractEvent.LeftClickBlock.Action.START) {
            return;
        }
        DIGS.put(p.getUUID(), new Dig(event.getPos(), event.getLevel().getGameTime()));
    }

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getPlayer() instanceof ServerPlayer p)) {
            return;
        }
        BlockState s = event.getState();
        DIGS.remove(p.getUUID());
        Noise.emit(level, Vec3.atCenterOf(event.getPos()), Noise.materialRadius(s) * 1.1, Noise.isGlass(s), p.getUUID());
    }

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof ServerPlayer p)) {
            return;
        }
        double r = Noise.materialRadius(event.getPlacedBlock());
        if (p.isCrouching()) {
            r *= 0.6;
        }
        Noise.emit(level, Vec3.atCenterOf(event.getPos()), r, false, p.getUUID());
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.isSpectator() || !(p.level() instanceof ServerLevel level)) {
            return;
        }
        long now = level.getGameTime();

        Dig d = DIGS.get(p.getUUID());
        if (d != null) {
            BlockState bs = level.getBlockState(d.pos);
            if (p.swinging) {
                d.lastSwing = now;
            }
            if (bs.isAir() || now - d.lastSwing > 15 || p.distanceToSqr(Vec3.atCenterOf(d.pos)) > 64.0) {
                DIGS.remove(p.getUUID());
            } else if (now - d.lastPulse >= 12) {
                d.lastPulse = now;
                Noise.emit(level, Vec3.atCenterOf(d.pos), Math.max(1.5, Noise.materialRadius(bs) * 0.35), false,
                        p.getUUID());
            }
        }

        if (now % 10 == p.getId() % 10 && p.onGround() && !p.isCrouching() && !p.isInWater()
                && !p.getAbilities().flying && Perception.horizontalSpeed(p, level) > 0.05) {
            double base = p.isSprinting() ? 8.0 : 3.5;
            base *= Noise.floorFactor(level.getBlockState(p.blockPosition().below()));
            Noise.emit(level, p.position(), base, false, p.getUUID());
        }
    }
}
