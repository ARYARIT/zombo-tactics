package com.example.zombietactics;

import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;

@EventBusSubscriber(modid = ZombieTactics.MODID)
public final class SoundHearing {
    public static final double MAX_RADIUS = 64.0;
    private static final Set<SoundSource> IGNORED = Set.of(SoundSource.MUSIC, SoundSource.RECORDS, SoundSource.WEATHER,
            SoundSource.AMBIENT, SoundSource.HOSTILE, SoundSource.NEUTRAL);
    private static final String[] SHARP_WORDS = {"glass", "explo", "shot", "shoot", "boom", "crack", "alarm", "bell", "siren"};

    private SoundHearing() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onSoundAtPosition(PlayLevelSoundEvent.AtPosition event) {
        if (CaveEcho.playing) {
            return;
        }
        if (event.getLevel() instanceof ServerLevel level) {
            if (event.getSound() != null) {
                CaveEcho.consider(level, event.getSound().value(), event.getSource(), event.getPosition(),
                        event.getNewVolume(), event.getNewPitch());
            }
            handle(level, event.getSound(), event.getSource(), event.getPosition(), null, event.getNewVolume(),
                    event.getNewPitch());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onSoundAtEntity(PlayLevelSoundEvent.AtEntity event) {
        if (CaveEcho.playing || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        Entity e = event.getEntity();
        if (event.getSound() != null) {
            CaveEcho.consider(level, event.getSound().value(), event.getSource(), e.position(), event.getNewVolume(),
                    event.getNewPitch());
        }
        if (e instanceof LivingEntity && !(e instanceof Player)) {
            return;
        }
        handle(level, event.getSound(), event.getSource(), e.position(), e, event.getNewVolume(), event.getNewPitch());
    }

    private static void handle(ServerLevel level, @Nullable Holder<SoundEvent> holder, SoundSource category, Vec3 pos,
                               @Nullable Entity entity, float volume, float pitch) {
        if (!Settings.hearWorldSounds || holder == null || IGNORED.contains(category) || volume <= 0.02F) {
            return;
        }
        if (SquadManager.of(level).agents.isEmpty()) {
            return;
        }
        UUID source = null;
        if (entity instanceof Player p) {
            if (p.isSpectator()) {
                return;
            }
            source = p.getUUID();
        }
        SoundEvent sound = holder.value();
        if (isModelledByBlockNoise(level, pos, sound)) {
            return;
        }
        double radius = Math.min(MAX_RADIUS, 16.0 * volume * pitchFactor(pitch));
        ResourceLocation id = sound.getLocation();
        Noise.emit(level, pos, radius, isSharp(id), source, id, volume, pitch, category);
    }

    private static double pitchFactor(float pitch) {
        if (pitch < 1.0F) {
            return 1.0 + Math.min(0.3, (1.0 - pitch) * 0.3);
        }
        return 1.0 - Math.min(0.3, (pitch - 1.0) * 0.15);
    }

    private static boolean isSharp(ResourceLocation id) {
        String path = id.getPath();
        for (String w : SHARP_WORDS) {
            if (path.contains(w)) {
                return true;
            }
        }
        return false;
    }

    
    private static boolean isModelledByBlockNoise(ServerLevel level, Vec3 pos, SoundEvent sound) {
        BlockPos here = BlockPos.containing(pos);
        for (BlockPos c : new BlockPos[] {here, here.below()}) {
            if (!level.hasChunkAt(c)) {
                continue;
            }
            SoundType st = level.getBlockState(c).getSoundType();
            if (same(sound, st.getStepSound()) || same(sound, st.getBreakSound()) || same(sound, st.getPlaceSound())
                    || same(sound, st.getHitSound())) {
                return true;
            }
        }
        return false;
    }

    private static boolean same(SoundEvent a, SoundEvent b) {
        return a == b || a.getLocation().equals(b.getLocation());
    }
}
