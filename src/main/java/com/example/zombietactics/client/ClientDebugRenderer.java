package com.example.zombietactics.client;

import com.example.zombietactics.Squad;
import com.example.zombietactics.SquadDebugPayload;
import com.example.zombietactics.Tactic;
import com.example.zombietactics.ZombieAgent;
import com.example.zombietactics.ZombieAgent.Role;
import com.example.zombietactics.ZombieTactics;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.debug.DebugRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

@EventBusSubscriber(modid = ZombieTactics.MODID, value = Dist.CLIENT)
public final class ClientDebugRenderer {
    private static SquadDebugPayload data;
    private static long receivedAt;
    private static final long EXPIRE_MS = 1500;

    private ClientDebugRenderer() {}

    public static void accept(SquadDebugPayload payload) {
        data = payload;
        receivedAt = System.currentTimeMillis();
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || data == null) {
            return;
        }
        if (System.currentTimeMillis() - receivedAt > EXPIRE_MS) {
            data = null;
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            data = null;
            return;
        }
        PoseStack ps = event.getPoseStack();
        Vec3 cam = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();

        int[] lines = {0};
        for (SquadDebugPayload.SquadInfo s : data.squads()) {
            drawSquad(mc, ps, buf, cam, s, lines);
        }
        for (SquadDebugPayload.NoiseInfo n : data.noises()) {
            drawNoise(ps, buf, cam, n, mc);
        }
        for (SquadDebugPayload.VoiceInfo v : data.voices()) {
            drawVoice(mc, ps, buf, cam, v);
        }
        buf.endBatch();
    }

    private static void drawVision(PoseStack ps, MultiBufferSource buf, Vec3 cam, Entity z, float[] zn,
                                   boolean alerted) {
        Vec3 eye = z.getEyePosition();
        Vec3 look = z.getViewVector(1.0F).normalize();
        Vec3 up = Math.abs(look.y) > 0.95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 right = look.cross(up).normalize();
        Vec3 up2 = right.cross(look).normalize();
        if (zn[5] > 0.5F) {
            cone(ps, buf, cam, eye, look, right, up2, zn[4], zn[5], 0.3F, 0.5F, 1F, 0.6F);
        }
        cone(ps, buf, cam, eye, look, right, up2, zn[2], zn[3], alerted ? 1F : 0.2F, alerted ? 0.2F : 1F, 0.2F, 0.9F);
        cone(ps, buf, cam, eye, look, right, up2, zn[0], zn[1], 1F, 0.9F, 0.1F, 0.9F);
        rawLine(ps, buf, cam, eye, eye.add(look.scale(zn[1])), 1F, 0.9F, 0.1F, 0.4F);
    }

    private static void cone(PoseStack ps, MultiBufferSource buf, Vec3 cam, Vec3 eye, Vec3 look, Vec3 right, Vec3 up2,
                             double halfDeg, double range, float r, float g, float b, float a) {
        double half = Math.toRadians(halfDeg);
        double ringR = Math.sin(half) * range;
        Vec3 center = eye.add(look.scale(Math.cos(half) * range));
        Vec3 prev = null;
        int seg = 16;
        for (int i = 0; i <= seg; i++) {
            double ang = Math.PI * 2.0 * i / seg;
            Vec3 pt = center.add(right.scale(Math.cos(ang) * ringR)).add(up2.scale(Math.sin(ang) * ringR));
            if (prev != null) {
                rawLine(ps, buf, cam, prev, pt, r, g, b, a);
            }
            if (i % 4 == 0 && i < seg) {
                rawLine(ps, buf, cam, eye, pt, r, g, b, a);
            }
            prev = pt;
        }
    }

    private static void drawVoice(Minecraft mc, PoseStack ps, MultiBufferSource buf, Vec3 cam,
                                  SquadDebugPayload.VoiceInfo v) {
        Entity p = mc.level.getEntity(v.entityId());
        if (p == null) {
            return;
        }
        float r = v.whisper() ? 0.3F : 1F;
        float g = v.whisper() ? 1F : 0.8F;
        float b = v.whisper() ? 1F : 0.1F;
        Vec3 mouth = p.getEyePosition();
        double R = v.range();
        int seg = 48;
        Vec3 pa = null;
        Vec3 pb = null;
        Vec3 pc = null;
        Vec3 pd = null;
        for (int i = 0; i <= seg; i++) {
            double a = Math.PI * 2.0 * i / seg;
            double cs = Math.cos(a) * R;
            double sn = Math.sin(a) * R;
            Vec3 a1 = new Vec3(p.getX() + cs, p.getY() + 0.1, p.getZ() + sn);
            Vec3 b1 = new Vec3(mouth.x + cs, mouth.y, mouth.z + sn);
            Vec3 c1 = new Vec3(mouth.x + cs, mouth.y + sn, mouth.z);
            Vec3 d1 = new Vec3(mouth.x, mouth.y + sn, mouth.z + cs);
            if (pa != null) {
                rawLine(ps, buf, cam, pa, a1, r, g, b, 0.9F);
                rawLine(ps, buf, cam, pb, b1, r, g, b, 0.5F);
                rawLine(ps, buf, cam, pc, c1, r, g, b, 0.4F);
                rawLine(ps, buf, cam, pd, d1, r, g, b, 0.4F);
            }
            pa = a1;
            pb = b1;
            pc = c1;
            pd = d1;
        }
        String text = String.format("ГОЛОС %.0f бл. (%d дБ)%s", R, v.db(), v.whisper() ? " шёпот" : "");
        DebugRenderer.renderFloatingText(ps, buf, text, p.getX(), p.getY() + p.getBbHeight() + 0.8, p.getZ(),
                v.whisper() ? 0xFF55FFFF : 0xFFFFD955);
    }

    private static void drawNoise(PoseStack ps, MultiBufferSource buf, Vec3 cam, SquadDebugPayload.NoiseInfo n,
                                  Minecraft mc) {
        Vec3 c = new Vec3(n.x(), n.y(), n.z());
        if (c.distanceToSqr(cam) > 100.0 * 100.0) {
            return;
        }
        float fade = Math.max(0.2F, 1F - n.age() / 30F);
        float r = n.sharp() ? 1F : n.radius() >= 17 ? 1F : 0.7F;
        float g = n.sharp() ? 0.2F : n.radius() >= 17 ? 0.55F : 0.7F;
        float b = n.sharp() ? 0.2F : n.radius() >= 17 ? 0.1F : 0.7F;
        double R = n.radius();
        Vec3 prev = null;
        int seg = 36;
        for (int i = 0; i <= seg; i++) {
            double a = Math.PI * 2.0 * i / seg;
            Vec3 pt = new Vec3(c.x + Math.cos(a) * R, c.y + 0.1, c.z + Math.sin(a) * R);
            if (prev != null) {
                rawLine(ps, buf, cam, prev, pt, r, g, b, fade);
            }
            prev = pt;
        }
        DebugRenderer.renderFloatingText(ps, buf, String.format("ШУМ %.0f бл.%s", R, n.sharp() ? " (резкий)" : ""),
                c.x, c.y + 1.2, c.z, n.sharp() ? 0xFFFF5555 : 0xFFFFAA55);
    }

    private static void rawLine(PoseStack ps, MultiBufferSource buf, Vec3 cam, Vec3 a, Vec3 b,
                                float r, float g, float bl, float alpha) {
        VertexConsumer vc = buf.getBuffer(RenderType.lines());
        PoseStack.Pose pose = ps.last();
        float x1 = (float) (a.x - cam.x);
        float y1 = (float) (a.y - cam.y);
        float z1 = (float) (a.z - cam.z);
        float x2 = (float) (b.x - cam.x);
        float y2 = (float) (b.y - cam.y);
        float z2 = (float) (b.z - cam.z);
        Vec3 n = b.subtract(a);
        double len = Math.max(1e-6, n.length());
        float nx = (float) (n.x / len);
        float ny = (float) (n.y / len);
        float nz = (float) (n.z / len);
        vc.addVertex(pose, x1, y1, z1).setColor(r, g, bl, alpha).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x2, y2, z2).setColor(r, g, bl, alpha).setNormal(pose, nx, ny, nz);
    }

    private static void drawSquad(Minecraft mc, PoseStack ps, MultiBufferSource buf, Vec3 cam,
                                  SquadDebugPayload.SquadInfo s, int[] lines) {
        Vec3 c = new Vec3(s.cx(), s.cy(), s.cz());
        if (c.distanceToSqr(cam) > 160.0 * 160.0) {
            return;
        }
        String tactic = Tactic.values()[s.tactic()].label;
        String phase = Squad.Phase.values()[s.phase()].label;
        String title = "#" + s.id() + " " + tactic + " | " + phase + " | n=" + s.members().size()
                + (s.note().isEmpty() ? "" : " | " + s.note());

        box(ps, buf, cam, c.x - 0.4, c.y + 0.0, c.z - 0.4, c.x + 0.4, c.y + 0.8, c.z + 0.4, 1F, 1F, 1F, 0.5F);
        DebugRenderer.renderFloatingText(ps, buf, title, c.x, c.y + 3.2, c.z, 0xFFFFFF55);

        if (s.hasTarget()) {
            line(ps, buf, cam, c.add(0, 0.4, 0), new Vec3(s.tx(), s.ty() + 0.4, s.tz()), 1F, 0.2F, 0.2F, 0.8F, lines);
        }

        if (s.hasKnown()) {
            Vec3 k = new Vec3(s.kx(), s.ky(), s.kz());
            box(ps, buf, cam, k.x - 0.3, k.y, k.z - 0.3, k.x + 0.3, k.y + 1.6, k.z + 0.3, 1F, 0.6F, 0F, 0.5F);
            DebugRenderer.renderFloatingText(ps, buf, "ПОСЛ. МЕСТО", k.x, k.y + 2.0, k.z, 0xFFFFAA00);
            if (s.kdx() != 0.0 || s.kdz() != 0.0) {
                rawLine(ps, buf, cam, k.add(0, 0.5, 0), k.add(s.kdx() * 5.0, 0.5, s.kdz() * 5.0), 1F, 0.6F, 0F, 1F);
            }
        }

        for (SquadDebugPayload.MemberInfo m : s.members()) {
            Entity z = mc.level.getEntity(m.entityId());
            Role role = Role.values()[m.role()];
            float[] col = color(role, m.hidden());
            if (z != null) {
                if (z.distanceToSqr(cam.x, cam.y, cam.z) < 30.0 * 30.0) {
                    drawVision(ps, buf, cam, z, data.zones(), m.awareness() >= 100);
                }
                if (z.distanceToSqr(cam.x, cam.y, cam.z) < 40.0 * 40.0) {
                    String label = role.label + " " + ZombieAgent.Alert.values()[m.alert()].label
                            + (m.awareness() > 0 ? " " + m.awareness() + "%" : "")
                            + (m.heard() ? " УХО" : "");
                    DebugRenderer.renderFloatingText(ps, buf, label, z.getX(), z.getY() + z.getBbHeight() + 0.5,
                            z.getZ(), m.heard() ? 0xFF55FFFF : m.awareness() >= 100 ? 0xFFFF5555
                                    : m.inPlace() ? 0xFF55FF55 : 0xFFFFFFFF);
                }
            }
            if (m.hasWaypoint()) {
                box(ps, buf, cam, m.wx() + 0.15, m.wy(), m.wz() + 0.15, m.wx() + 0.85, m.wy() + 0.25, m.wz() + 0.85,
                        col[0], col[1], col[2], 0.8F);
                if (m.inPlace()) {
                    box(ps, buf, cam, m.wx() + 0.35, m.wy() + 0.25, m.wz() + 0.35, m.wx() + 0.65, m.wy() + 0.45,
                            m.wz() + 0.65, 0.3F, 1F, 0.3F, 0.9F);
                }
                if (z != null) {
                    line(ps, buf, cam, new Vec3(z.getX(), z.getY() + 0.3, z.getZ()),
                            new Vec3(m.wx() + 0.5, m.wy() + 0.3, m.wz() + 0.5), col[0], col[1], col[2], 0.8F, lines);
                }
            } else if (z != null && s.hasTarget()) {
                line(ps, buf, cam, new Vec3(z.getX(), z.getY() + 0.3, z.getZ()),
                        new Vec3(s.tx(), s.ty() + 0.3, s.tz()), 0.8F, 0.1F, 0.1F, 0.7F, lines);
            }
        }
    }

    private static float[] color(Role role, boolean hidden) {
        return switch (role) {
            case RALLY -> new float[] {1F, 1F, 1F};
            case FRONT -> new float[] {1F, 0.2F, 0.2F};
            case FLANKER -> hidden ? new float[] {0.7F, 0.3F, 1F} : new float[] {0.2F, 0.5F, 1F};
            case RING -> new float[] {1F, 0.6F, 0.1F};
            case RETREAT -> new float[] {1F, 0.9F, 0.1F};
            case SEARCH -> new float[] {0.3F, 0.9F, 0.9F};
            default -> new float[] {0.6F, 0.6F, 0.6F};
        };
    }

    private static void line(PoseStack ps, MultiBufferSource buf, Vec3 cam, Vec3 a, Vec3 b,
                             float r, float g, float bl, float alpha, int[] lines) {
        double len = a.distanceTo(b);
        int steps = Math.max(1, Math.min(40, (int) Math.ceil(len / 0.5)));
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            double x = a.x + (b.x - a.x) * t;
            double y = a.y + (b.y - a.y) * t;
            double z = a.z + (b.z - a.z) * t;
            box(ps, buf, cam, x - 0.04, y - 0.04, z - 0.04, x + 0.04, y + 0.04, z + 0.04, r, g, bl, alpha);
        }
    }

    private static void box(PoseStack ps, MultiBufferSource buf, Vec3 cam,
                            double x1, double y1, double z1, double x2, double y2, double z2,
                            float r, float g, float b, float a) {
        DebugRenderer.renderFilledBox(ps, buf,
                new AABB(x1 - cam.x, y1 - cam.y, z1 - cam.z, x2 - cam.x, y2 - cam.y, z2 - cam.z), r, g, b, a);
    }
}
