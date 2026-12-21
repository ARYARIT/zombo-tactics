package com.example.zombietactics.sound;

import com.example.zombietactics.Settings;
import com.example.zombietactics.Squad;
import com.example.zombietactics.SquadManager;
import com.example.zombietactics.TacticalEvents;
import com.example.zombietactics.ZombieAgent;
import com.example.zombietactics.ZombieTactics;
import com.example.zombietactics.variant.ArcherZombie;
import com.example.zombietactics.variant.BomberZombie;
import com.example.zombietactics.variant.ClimberZombie;
import com.example.zombietactics.variant.SuicideZombie;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;

@EventBusSubscriber(modid = ZombieTactics.MODID)
public final class ZombieVoice {
    private ZombieVoice() {}

    private static ModSounds.Voice voiceOf(Zombie z) {
        if (z instanceof ArcherZombie) {
            return ModSounds.ARCHER;
        }
        if (z instanceof BomberZombie) {
            return ModSounds.BOMBER;
        }
        if (z instanceof SuicideZombie) {
            return ModSounds.SUICIDE;
        }
        if (z instanceof ClimberZombie) {
            return ModSounds.CLIMBER;
        }
        return ModSounds.ZOMBIE;
    }

    private static float pitchOf(ServerLevel level, Zombie z) {
        return 0.88F + (z.getId() % 9) * 0.03F + level.random.nextFloat() * 0.04F;
    }

    private static void play(ServerLevel level, Zombie z, ModSounds.Voice sound, float volume) {
        VoiceMixer.emit(level, sound, z.getEyePosition(), volume, pitchOf(level, z));
    }

    public static void tick(ServerLevel level, SquadManager mgr, long now) {
        if (!Settings.voices || Settings.paused || now % 10 != 5) {
            return;
        }
        int budget = 6;
        for (Squad s : mgr.squads) {
            if (budget <= 0) {
                return;
            }
            if (now < s.nextVoice || s.members.isEmpty()) {
                continue;
            }
            int n = s.members.size();
            int start = level.random.nextInt(n);
            for (int i = 0; i < n; i++) {
                ZombieAgent a = s.members.get((start + i) % n);
                Zombie z = a.zombie;
                if (!a.alive() || now < a.nextVoice || now < a.stunUntil || z.isBaby()
                        || level.getNearestPlayer(z, 56.0) == null) {
                    continue;
                }
                budget--;
                speak(level, s, a, now);
                break;
            }
        }
    }

    private static void speak(ServerLevel level, Squad s, ZombieAgent a, long now) {
        Zombie z = a.zombie;
        double r = level.random.nextDouble();
        int squadCooldown;
        switch (a.alert) {
            case COMBAT -> {
                play(level, z, voiceOf(z), 1.0F);
                squadCooldown = 50 + level.random.nextInt(60);
            }
            case INVESTIGATE, SUSPICIOUS -> {
                if (r < 0.75) {
                    play(level, z, ModSounds.SEARCH, 0.8F);
                } else {
                    play(level, z, voiceOf(z), 0.9F);
                }
                squadCooldown = 100 + level.random.nextInt(120);
            }
            default -> {
                if (r < 0.7) {
                    play(level, z, ModSounds.SEARCH, 0.7F);
                } else {
                    play(level, z, voiceOf(z), 0.8F);
                }
                squadCooldown = 180 + level.random.nextInt(240);
            }
        }
        s.nextVoice = now + squadCooldown;
        a.nextVoice = now + 160 + level.random.nextInt(200);
    }

    public static void combat(ServerLevel level, Squad s, long now) {
        if (!Settings.voices || s.target == null || s.members.isEmpty() || now - s.lastCombatSound < 200) {
            return;
        }
        ZombieAgent best = null;
        double bd = Double.MAX_VALUE;
        for (ZombieAgent a : s.members) {
            double d = a.alive() ? a.zombie.distanceToSqr(s.target) : Double.MAX_VALUE;
            if (d < bd) {
                bd = d;
                best = a;
            }
        }
        if (best == null) {
            return;
        }
        s.lastCombatSound = now;
        s.nextVoice = Math.max(s.nextVoice, now + 60);
        play(level, best.zombie, ModSounds.COMBAT, 1.3F);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void muteVanillaGroan(PlayLevelSoundEvent.AtPosition event) {
        if (!Settings.voices || !(event.getLevel() instanceof ServerLevel level) || event.getSound() == null) {
            return;
        }
        ResourceLocation id = event.getSound().value().getLocation();
        String path = id.getPath();
        if (!"minecraft".equals(id.getNamespace()) || !path.endsWith(".ambient")
                || !(path.startsWith("entity.zombie") || path.startsWith("entity.husk") || path.startsWith("entity.drowned"))) {
            return;
        }
        Vec3 p = event.getPosition();
        AABB box = new AABB(p, p).inflate(0.6);
        if (!level.getEntitiesOfClass(Zombie.class, box, TacticalEvents::isTactical).isEmpty()) {
            event.setCanceled(true);
        }
    }
}
