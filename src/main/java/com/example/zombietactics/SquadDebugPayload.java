package com.example.zombietactics;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record SquadDebugPayload(List<SquadInfo> squads, float[] zones, List<VoiceInfo> voices,
                                List<NoiseInfo> noises)
        implements CustomPacketPayload {
    public record MemberInfo(int entityId, byte role, boolean hasWaypoint, int wx, int wy, int wz,
                             boolean inPlace, boolean hidden, byte awareness, boolean heard, byte alert) {}

    public record NoiseInfo(float x, float y, float z, float radius, boolean sharp, byte age) {}

    public record VoiceInfo(int entityId, float range, boolean whisper, short db) {}

    public record SquadInfo(int id, byte tactic, byte phase, double cx, double cy, double cz,
                            boolean hasTarget, double tx, double ty, double tz,
                            boolean hasKnown, double kx, double ky, double kz, double kdx, double kdz, String note,
                            List<MemberInfo> members) {}

    public static final CustomPacketPayload.Type<SquadDebugPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(ZombieTactics.MODID, "squad_debug"));

    public static final StreamCodec<FriendlyByteBuf, SquadDebugPayload> CODEC =
            StreamCodec.of(SquadDebugPayload::write, SquadDebugPayload::read);

    private static void write(FriendlyByteBuf buf, SquadDebugPayload p) {
        for (int i = 0; i < 6; i++) {
            buf.writeFloat(p.zones[i]);
        }
        buf.writeVarInt(p.noises.size());
        for (NoiseInfo n : p.noises) {
            buf.writeFloat(n.x);
            buf.writeFloat(n.y);
            buf.writeFloat(n.z);
            buf.writeFloat(n.radius);
            buf.writeBoolean(n.sharp);
            buf.writeByte(n.age);
        }
        buf.writeVarInt(p.voices.size());
        for (VoiceInfo v : p.voices) {
            buf.writeVarInt(v.entityId);
            buf.writeFloat(v.range);
            buf.writeBoolean(v.whisper);
            buf.writeShort(v.db);
        }
        buf.writeVarInt(p.squads.size());
        for (SquadInfo s : p.squads) {
            buf.writeVarInt(s.id);
            buf.writeByte(s.tactic);
            buf.writeByte(s.phase);
            buf.writeDouble(s.cx);
            buf.writeDouble(s.cy);
            buf.writeDouble(s.cz);
            buf.writeBoolean(s.hasTarget);
            buf.writeDouble(s.tx);
            buf.writeDouble(s.ty);
            buf.writeDouble(s.tz);
            buf.writeBoolean(s.hasKnown);
            buf.writeDouble(s.kx);
            buf.writeDouble(s.ky);
            buf.writeDouble(s.kz);
            buf.writeDouble(s.kdx);
            buf.writeDouble(s.kdz);
            buf.writeUtf(s.note.length() > 64 ? s.note.substring(0, 64) : s.note, 64);
            buf.writeVarInt(s.members.size());
            for (MemberInfo m : s.members) {
                buf.writeVarInt(m.entityId);
                buf.writeByte(m.role);
                buf.writeBoolean(m.hasWaypoint);
                buf.writeInt(m.wx);
                buf.writeInt(m.wy);
                buf.writeInt(m.wz);
                buf.writeBoolean(m.inPlace);
                buf.writeBoolean(m.hidden);
                buf.writeByte(m.awareness);
                buf.writeBoolean(m.heard);
                buf.writeByte(m.alert);
            }
        }
    }

    private static SquadDebugPayload read(FriendlyByteBuf buf) {
        float[] zones = new float[6];
        for (int i = 0; i < 6; i++) {
            zones[i] = buf.readFloat();
        }
        int nc = buf.readVarInt();
        List<NoiseInfo> noises = new ArrayList<>(nc);
        for (int i = 0; i < nc; i++) {
            noises.add(new NoiseInfo(buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
                    buf.readBoolean(), buf.readByte()));
        }
        int vc = buf.readVarInt();
        List<VoiceInfo> voices = new ArrayList<>(vc);
        for (int i = 0; i < vc; i++) {
            voices.add(new VoiceInfo(buf.readVarInt(), buf.readFloat(), buf.readBoolean(), buf.readShort()));
        }
        int sc = buf.readVarInt();
        List<SquadInfo> squads = new ArrayList<>(sc);
        for (int i = 0; i < sc; i++) {
            int id = buf.readVarInt();
            byte tactic = buf.readByte();
            byte phase = buf.readByte();
            double cx = buf.readDouble();
            double cy = buf.readDouble();
            double cz = buf.readDouble();
            boolean hasTarget = buf.readBoolean();
            double tx = buf.readDouble();
            double ty = buf.readDouble();
            double tz = buf.readDouble();
            boolean hasKnown = buf.readBoolean();
            double kx = buf.readDouble();
            double ky = buf.readDouble();
            double kz = buf.readDouble();
            double kdx = buf.readDouble();
            double kdz = buf.readDouble();
            String note = buf.readUtf(64);
            int mc = buf.readVarInt();
            List<MemberInfo> ms = new ArrayList<>(mc);
            for (int j = 0; j < mc; j++) {
                ms.add(new MemberInfo(buf.readVarInt(), buf.readByte(), buf.readBoolean(),
                        buf.readInt(), buf.readInt(), buf.readInt(), buf.readBoolean(), buf.readBoolean(),
                        buf.readByte(), buf.readBoolean(), buf.readByte()));
            }
            squads.add(new SquadInfo(id, tactic, phase, cx, cy, cz, hasTarget, tx, ty, tz,
                    hasKnown, kx, ky, kz, kdx, kdz, note, ms));
        }
        return new SquadDebugPayload(squads, zones, voices, noises);
    }

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
