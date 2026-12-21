package com.example.zombietactics.sound;

import com.example.zombietactics.Acoustics;
import com.example.zombietactics.Settings;
import com.example.zombietactics.sound.ModSounds.Tone;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

public final class VoiceMixer {
    private static final double NEAR_LIMIT = 14.0;
    private static final double FAR_LIMIT = 28.0;
    private static final double CAVE_THRESHOLD = 0.3;
    private static final double MUFFLE_LOSS_DB = 6.0;

    private VoiceMixer() {}

    public static void emit(ServerLevel level, ModSounds.Voice voice, Vec3 pos, float volume, float pitch) {
        boolean caves = Settings.caveEcho;
        double srcCave = caves ? Acoustics.caveFactor(level, pos) : 0.0;
        double maxRange = voice.range * Math.max(1.0, volume) * (1.0 + 0.35 * srcCave);
        for (ServerPlayer p : level.players()) {
            Vec3 ear = p.getEyePosition();
            double d = ear.distanceTo(pos);
            if (d > maxRange) {
                continue;
            }
            Acoustics.Path path = Acoustics.bestPath(level, pos, ear);
            double loss = path.loss();
            double mask = Acoustics.maskDb(level, ear, pos);
            double eff = maxRange * Math.max(0.0, 1.0 - (loss + mask) / 30.0);
            if (d > eff) {
                continue;
            }
            double listenerCave = caves ? Acoustics.caveFactor(level, ear) : 0.0;
            double cave = srcCave * (0.4 + 0.6 * listenerCave);
            Tone tone = pick(d, loss, cave);
            float vol = volume * (float) Math.max(0.35, 1.0 - (loss + mask) / 40.0) * (float) (1.0 + 0.35 * cave);
            Vec3 at = path.apparent() != null ? path.apparent() : pos;
            p.connection.send(new ClientboundSoundPacket(voice.tone(tone), SoundSource.HOSTILE, at.x, at.y, at.z, vol, pitch,
                    level.random.nextLong()));
        }
    }

    static Tone pick(double dist, double lossDb, double cave) {
        if (lossDb >= MUFFLE_LOSS_DB) {
            return Tone.MUFFLED;
        }
        boolean cavey = cave >= CAVE_THRESHOLD;
        double effective = dist + lossDb * 3.0;
        if (effective < NEAR_LIMIT) {
            return cavey ? Tone.CAVE : Tone.NEAR;
        }
        if (effective < FAR_LIMIT) {
            return cavey ? Tone.CAVE_FAR : Tone.FAR;
        }
        return cavey ? Tone.CAVE_FAR : Tone.DISTANT;
    }
}
