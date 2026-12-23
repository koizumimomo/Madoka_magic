package io.madoka.magic.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.madoka.magic.MadokaMagic;
import io.madoka.magic.client.ClientMadokaState;
import io.madoka.magic.client.IdolCurtainOverlay;
import io.madoka.magic.faction.Faction;
import io.madoka.magic.network.MadokaNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static java.util.Map.entry;

/**
 * 偶像的客户端演出：敌怪头顶目光标记、周身喝彩/花瓣、背后星辉法阵、常驻头顶聚光灯与脚下光圈。
 * 魔女形态使用同一套图形的黑紫配色。
 */
@Mod.EventBusSubscriber(modid = MadokaMagic.MODID, value = Dist.CLIENT)
public final class IdolVisuals {
    private static final double VIEW_DISTANCE_SQR = 64.0D * 64.0D;
    private static final double MARK_RANGE = 24.0D;
    private static final double MARK_COS = Math.cos(Math.toRadians(40.0D));
    private static final int MARK_FADE_TICKS = 12;
    private static final int VIEWER_CAP = 20;
    private static final int BEAM_SEGMENTS = 28;
    private static final double TAU = Math.PI * 2.0D;

    private static final Map<String, Integer> FRAME_COUNTS = Map.ofEntries(
            entry("idol_spotlight", 16), entry("idol_spotlight_loop", 16), entry("idol_spotlight_ring", 16),
            entry("idol_mark", 16), entry("idol_mark_fade", 12), entry("idol_applause", 8), entry("idol_petal", 8),
            entry("idol_finale", 18), entry("idol_mote", 16), entry("idol_mote_loop", 32),
            entry("idol_witch_spotlight", 16), entry("idol_witch_spotlight_loop", 16),
            entry("idol_witch_spotlight_ring", 16), entry("idol_witch_mark", 16), entry("idol_witch_mark_fade", 12),
            entry("idol_witch_applause", 8), entry("idol_witch_petal", 8), entry("idol_witch_finale", 18),
            entry("idol_witch_mote", 16), entry("idol_witch_mote_loop", 32),
            entry("idol_half_spotlight", 16), entry("idol_half_spotlight_loop", 16), entry("idol_half_spotlight_ring", 16),
            entry("idol_half_mark", 16), entry("idol_half_mark_fade", 12), entry("idol_half_applause", 8),
            entry("idol_half_petal", 8), entry("idol_half_finale", 18), entry("idol_half_mote", 16),
            entry("idol_half_mote_loop", 32));
    private static final Map<String, ResourceLocation[]> FRAMES = new HashMap<>();

    private static final class Mark {
        final LivingEntity entity;
        long lastSeen;
        boolean witch;
        boolean half;

        Mark(LivingEntity entity, long lastSeen, boolean witch, boolean half) {
            this.entity = entity;
            this.lastSeen = lastSeen;
            this.witch = witch;
            this.half = half;
        }
    }

    private static final Map<Integer, Mark> MARKS = new HashMap<>();
    private static final Map<Integer, Integer> VIEWERS = new HashMap<>();
    private static final Map<Integer, Double> GLOW = new HashMap<>();
    private static final ResourceLocation WAVE_CUBE = ResourceLocation.fromNamespaceAndPath(MadokaMagic.MODID,
            "textures/entity/idol_wave_cube.png");
    private static final ResourceLocation WITCH_WAVE_CUBE = ResourceLocation.fromNamespaceAndPath(MadokaMagic.MODID,
            "textures/entity/idol_witch_wave_cube.png");
    private static final ResourceLocation BEAM_TEXTURE = ResourceLocation.fromNamespaceAndPath(MadokaMagic.MODID,
            "textures/entity/idol_beam.png");

    private static final class Wave {
        final ClientLevel level;
        final double x;
        final double y;
        final double z;
        final float radius;
        final int index;
        final boolean finalWave;
        final boolean witch;
        final long start;
        final int duration;

        Wave(ClientLevel level, double x, double y, double z, float radius, int index,
             boolean finalWave, boolean witch, long start, int duration) {
            this.level = level;
            this.x = x;
            this.y = y;
            this.z = z;
            this.radius = radius;
            this.index = index;
            this.finalWave = finalWave;
            this.witch = witch;
            this.start = start;
            this.duration = duration;
        }
    }

    private static final List<Wave> WAVES = new ArrayList<>();

    private IdolVisuals() {
    }

    public static void acceptFx(MadokaNetwork.IdolFx msg) {
        if (msg.kind() == MadokaNetwork.IdolFx.Kind.FINALE) {
            var self = Minecraft.getInstance().player;
            boolean half = self != null && TransformationVisuals.isHalfWitch(self);
            IdolCurtainOverlay.start(ClientMadokaState.isWitchPath() || half);
        }
    }

    public static void acceptWave(MadokaNetwork.IdolWaveFx msg) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        if (WAVES.size() >= 64) {
            WAVES.remove(0);
        }
        WAVES.add(new Wave(level, msg.x(), msg.y(), msg.z(), msg.radius(), msg.waveIndex(),
                msg.finalWave(), msg.witch(), level.getGameTime(), Math.max(1, msg.durationTicks())));
    }

    public static void reset() {
        MARKS.clear();
        VIEWERS.clear();
        GLOW.clear();
        WAVES.clear();
    }

    private static ResourceLocation frame(String id, int index) {
        ResourceLocation[] frames = FRAMES.computeIfAbsent(id, key -> {
            int count = FRAME_COUNTS.getOrDefault(key, 1);
            ResourceLocation[] out = new ResourceLocation[count];
            for (int i = 0; i < count; i++) {
                out[i] = ResourceLocation.fromNamespaceAndPath(MadokaMagic.MODID,
                        "textures/particle/idol/" + key + "/" + String.format("%02d", i) + ".png");
            }
            return out;
        });
        return frames[Math.floorMod(index, frames.length)];
    }

    private static boolean lookingAt(LivingEntity viewer, LivingEntity target) {
        if (!viewer.hasLineOfSight(target)) {
            return false;
        }
        if (viewer instanceof Mob mob && mob.getTarget() == target) {
            return true;
        }
        Vec3 to = target.getEyePosition().subtract(viewer.getEyePosition());
        double length = to.length();
        if (length < 0.01D) {
            return false;
        }
        Vec3 look = viewer.getViewVector(1.0F);
        if (look.lengthSqr() < 1.0E-6D) {
            return false;
        }
        return look.normalize().dot(to.scale(1.0D / length)) >= MARK_COS;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        ClientLevel level = client.level;
        if (level == null || client.player == null) {
            MARKS.clear();
            VIEWERS.clear();
            GLOW.clear();
            WAVES.clear();
            return;
        }
        long now = level.getGameTime();
        WAVES.removeIf(wave -> wave.level != level || now - wave.start > wave.duration + 1);
        List<AbstractClientPlayer> idols = new ArrayList<>();
        for (AbstractClientPlayer player : level.players()) {
            if (!"idol".equals(TransformationVisuals.activeTheme(player))) {
                continue;
            }
            if (!player.isAlive() || player.isSpectator() || player.isInvisible()) {
                continue;
            }
            idols.add(player);
        }
        VIEWERS.clear();
        Set<Integer> marked = new HashSet<>();
        for (AbstractClientPlayer idol : idols) {
            boolean witch = TransformationVisuals.isWitch(idol);
            boolean half = !witch && TransformationVisuals.isHalfWitch(idol);
            AABB box = idol.getBoundingBox().inflate(MARK_RANGE);
            int viewers = 0;
            for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, box,
                    e -> e != idol && e.isAlive() && !e.isSpectator() && !e.isInvisible()
                            && e.distanceToSqr(idol) <= MARK_RANGE * MARK_RANGE)) {
                if (!lookingAt(entity, idol)) {
                    continue;
                }
                if (viewers < VIEWER_CAP) {
                    viewers++;
                }
                if (!Faction.isFamiliar(entity) || !marked.add(entity.getId())) {
                    continue;
                }
                Mark mark = MARKS.get(entity.getId());
                if (mark == null || mark.entity != entity) {
                    mark = new Mark(entity, now, witch, half);
                }
                mark.lastSeen = now;
                mark.witch = witch;
                mark.half = half;
                MARKS.put(entity.getId(), mark);
            }
            VIEWERS.put(idol.getId(), viewers);
            double targetGlow = Math.min(10, viewers) / 10.0D;
            Double previousGlow = GLOW.get(idol.getId());
            GLOW.put(idol.getId(), previousGlow == null ? targetGlow
                    : previousGlow + (targetGlow - previousGlow) * 0.25D);
        }
        GLOW.keySet().removeIf(id -> !VIEWERS.containsKey(id));
        MARKS.entrySet().removeIf(entry -> {
            Mark mark = entry.getValue();
            return !mark.entity.isAlive() || mark.entity.isRemoved() || mark.entity.level() != level
                    || now - mark.lastSeen > MARK_FADE_TICKS;
        });
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        ClientLevel level = client.level;
        if (level == null || client.player == null) {
            return;
        }
        boolean hasIdol = false;
        for (AbstractClientPlayer player : level.players()) {
            if ("idol".equals(TransformationVisuals.activeTheme(player))) {
                hasIdol = true;
                break;
            }
        }
        if (!hasIdol && MARKS.isEmpty() && WAVES.isEmpty()) {
            return;
        }
        Vec3 eye = event.getCamera().getPosition();
        var buffers = client.renderBuffers().bufferSource();
        var pose = event.getPoseStack();
        var camera = event.getCamera();
        float partial = event.getPartialTick();
        double time = level.getGameTime() + partial;
        double rightX = Mth.cos(camera.getYRot() * Mth.DEG_TO_RAD);
        double rightZ = Mth.sin(camera.getYRot() * Mth.DEG_TO_RAD);
        Set<RenderType> used = new LinkedHashSet<>();

        for (Mark mark : MARKS.values()) {
            if (mark.entity.level() != level) {
                continue;
            }
            long elapsed = level.getGameTime() - mark.lastSeen;
            boolean active = elapsed <= 1L;
            String markPrefix = mark.witch ? "idol_witch_" : mark.half ? "idol_half_" : "idol_";
            String id;
            int frameIndex;
            if (active) {
                id = markPrefix + "mark";
                frameIndex = (int) ((level.getGameTime() + mark.entity.getId() * 3L) % 16L);
            } else {
                id = markPrefix + "mark_fade";
                frameIndex = Math.min(11, (int) (elapsed * 12L / MARK_FADE_TICKS));
            }
            Vec3 pos = mark.entity.getPosition(partial);
            double y = pos.y + mark.entity.getBbHeight() + 0.55D;
            if (eye.distanceToSqr(pos.x, y, pos.z) > VIEW_DISTANCE_SQR) {
                continue;
            }
            RenderType layer = RenderType.entityTranslucentEmissive(frame(id, frameIndex));
            used.add(layer);
            billboard(pose.last(), buffers.getBuffer(layer), pos.x - eye.x, y - eye.y, pos.z - eye.z,
                    0.42D, 0.42D, 0.0D, rightX, rightZ, 255, 255, 255, 255);
        }

        for (AbstractClientPlayer player : level.players()) {
            if (!"idol".equals(TransformationVisuals.activeTheme(player))) {
                continue;
            }
            if (!player.isAlive() || player.isSpectator() || player.isInvisibleTo(client.player)) {
                continue;
            }
            Vec3 pos = player.getPosition(partial);
            if (eye.distanceToSqr(pos) > VIEW_DISTANCE_SQR) {
                continue;
            }
            boolean witch = TransformationVisuals.isWitch(player);
            boolean half = !witch && TransformationVisuals.isHalfWitch(player);
            String prefix = witch ? "idol_witch_" : half ? "idol_half_" : "idol_";
            double height = player.getBbHeight();
            double ptime = time + player.getId() * 0.37D;
            int viewers = VIEWERS.getOrDefault(player.getId(), 0);
            double intensity = GLOW.getOrDefault(player.getId(), Math.min(10, viewers) / 10.0D);

            Vec3 look = player.getViewVector(partial);
            Vec3 horizontal = new Vec3(look.x, 0.0D, look.z);
            if (horizontal.lengthSqr() < 1.0E-4D) {
                horizontal = new Vec3(0.0D, 0.0D, 1.0D);
            }
            horizontal = horizontal.normalize();
            Vec3 back = pos.add(0.0D, height * 0.62D, 0.0D)
                    .subtract(horizontal.scale(0.66D + 0.05D * Math.sin(ptime * 0.05D)));
            if (eye.distanceToSqr(back) <= VIEW_DISTANCE_SQR) {
                RenderType layer = RenderType.entityTranslucentEmissive(
                        frame(prefix + "mote_loop", (int) (ptime * 0.7D)));
                used.add(layer);
                double size = 1.58D + 0.06D * Math.sin(ptime * 0.08D);
                billboard(pose.last(), buffers.getBuffer(layer), back.x - eye.x, back.y - eye.y, back.z - eye.z,
                        size, size, 0.0D, rightX, rightZ, 255, 255, 255, 235);
            }

            for (int i = 0; i < 6; i++) {
                boolean applause = i % 2 == 0;
                double angle = ptime * 0.055D + i * TAU / 6.0D;
                double radius = 0.82D + 0.12D * Math.sin(ptime * 0.06D + i * 1.7D);
                double y = pos.y + height * 0.56D + 0.26D * Math.sin(ptime * 0.075D + i * 2.1D);
                double x = pos.x + Math.cos(angle) * radius;
                double z = pos.z + Math.sin(angle) * radius;
                if (eye.distanceToSqr(x, y, z) > VIEW_DISTANCE_SQR) {
                    continue;
                }
                String id = prefix + (applause ? "applause" : "petal");
                int frameIndex = (int) (ptime * (applause ? 1.1D : 0.85D) + i * 2);
                RenderType layer = RenderType.entityTranslucentEmissive(frame(id, frameIndex));
                used.add(layer);
                double size = applause ? 0.17D : 0.12D;
                billboard(pose.last(), buffers.getBuffer(layer), x - eye.x, y - eye.y, z - eye.z,
                        size, size, Math.sin(angle) * 0.35D, rightX, rightZ, 255, 255, 255, 220);
            }

            // 常驻聚光灯：0 名观众时保留很淡的地面光圈与光锥，亮度随观众数平滑变化。
            int ringAlpha = 85 + (int) Math.round(150.0D * intensity);
            RenderType ringLayer = RenderType.entityTranslucentEmissive(
                    frame(prefix + "spotlight_ring", (int) (time * 0.65D)));
            used.add(ringLayer);
            groundRing(pose.last(), buffers.getBuffer(ringLayer), pos.x - eye.x,
                    pos.y + 0.045D - eye.y, pos.z - eye.z, 2.2D, time * 0.012D, ringAlpha);
            boolean firstPersonSelf = player == client.player && camera.getEntity() == client.player
                    && client.options.getCameraType().isFirstPerson();
            if (!firstPersonSelf) {
                RenderType coneLayer = RenderType.entityTranslucentEmissive(BEAM_TEXTURE);
                used.add(coneLayer);
                drawSpotlightCone(pose.last(), buffers.getBuffer(coneLayer), pos.x - eye.x,
                        pos.y + 0.03D - eye.y, pos.z - eye.z, intensity, witch, half);
            }
        }

        for (Wave wave : WAVES) {
            if (wave.level != level) {
                continue;
            }
            double elapsed = level.getGameTime() - wave.start + partial;
            if (elapsed < 0.0D || elapsed > wave.duration) {
                continue;
            }
            double t = elapsed / (double) wave.duration;
            double fade = Math.min(1.0D, elapsed / 1.5D) * (1.0D - smooth((t - 0.62D) / 0.38D));
            if (fade <= 0.01D) {
                continue;
            }
            RenderType layer = RenderType.entityTranslucentEmissive(wave.witch ? WITCH_WAVE_CUBE : WAVE_CUBE);
            used.add(layer);
            VertexConsumer out = buffers.getBuffer(layer);
            double spin = (wave.finalWave ? 0.060D : 0.078D) * (wave.index % 2 == 0 ? 1.0D : -1.0D);
            double expand = 0.30D + 0.74D * easeOutCubic(Math.min(1.0D, t / 0.76D));
            int count = Mth.clamp((int) Math.round(wave.radius * 12.0D), 32, 84);
            double scale = wave.finalWave ? 1.12D : 1.0D;
            drawWaveRing(pose.last(), out, wave, eye, wave.radius * expand, count, elapsed, t, fade,
                    wave.index * 0.7D, spin, scale, 0.0D);
            drawWaveRing(pose.last(), out, wave, eye, wave.radius * expand * 0.84D,
                    Math.max(20, count * 2 / 3), elapsed, t, fade * 0.72D,
                    wave.index * 0.7D + 0.5D, spin * 1.12D, scale * 0.84D, Math.PI * 0.5D);
            if (wave.finalWave) {
                drawWaveRing(pose.last(), out, wave, eye, wave.radius * expand * 0.62D,
                        Math.max(20, count * 3 / 5), elapsed, t, fade * 0.85D,
                        -wave.index * 0.5D, -spin * 0.85D, scale * 0.8D, Math.PI);
            }
        }

        for (RenderType layer : used) {
            buffers.endBatch(layer);
        }
    }

    private static void drawSpotlightCone(PoseStack.Pose pose, VertexConsumer out, double cx, double groundY,
                                          double cz, double intensity, boolean witch, boolean half) {
        int red = half ? 255 : witch ? 214 : 255;
        int green = half ? 86 : witch ? 180 : 188;
        int blue = half ? 96 : witch ? 255 : 218;
        double strength = 0.35D + 0.65D * intensity;
        double height = 5.2D;
        double reach = 2.08D;
        double[][] shells = {
                {1.0D, 0.16D, 26.0D, 55.0D},
                {0.72D, 0.12D, 30.0D, 82.0D},
                {0.44D, 0.08D, 34.0D, 112.0D}
        };
        for (double[] shell : shells) {
            double bottomRadius = reach * shell[0];
            double topRadius = shell[1];
            int bottomAlpha = clampAlpha(shell[2] * strength);
            int topAlpha = clampAlpha(shell[3] * strength);
            for (int i = 0; i < BEAM_SEGMENTS; i++) {
                double a0 = TAU * i / BEAM_SEGMENTS;
                double a1 = TAU * (i + 1) / BEAM_SEGMENTS;
                double c0 = Math.cos(a0);
                double s0 = Math.sin(a0);
                double c1 = Math.cos(a1);
                double s1 = Math.sin(a1);
                coneVertex(pose, out, cx + bottomRadius * c0, groundY, cz + bottomRadius * s0,
                        red, green, blue, bottomAlpha, c0, s0);
                coneVertex(pose, out, cx + topRadius * c0, groundY + height, cz + topRadius * s0,
                        red, green, blue, topAlpha, c0, s0);
                coneVertex(pose, out, cx + topRadius * c1, groundY + height, cz + topRadius * s1,
                        red, green, blue, topAlpha, c1, s1);
                coneVertex(pose, out, cx + bottomRadius * c1, groundY, cz + bottomRadius * s1,
                        red, green, blue, bottomAlpha, c1, s1);
            }
        }
    }

    private static void coneVertex(PoseStack.Pose pose, VertexConsumer out, double x, double y, double z,
                                   int r, int g, int b, int alpha, double nx, double nz) {
        out.vertex(pose.pose(), (float) x, (float) y, (float) z).color(r, g, b, alpha).uv(0.5F, 0.5F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT)
                .normal(pose.normal(), (float) nx, 0.08F, (float) nz).endVertex();
    }

    private static int clampAlpha(double value) {
        return Math.max(0, Math.min(255, (int) Math.round(value)));
    }

    private static void drawWaveRing(PoseStack.Pose pose, VertexConsumer out, Wave wave, Vec3 eye,
                                     double ringRadius, int count, double elapsed, double t, double alpha,
                                     double baseAngle, double spin, double scale, double phaseOffset) {
        double rotation = baseAngle + elapsed * spin;
        double maxHeight = (wave.finalWave ? 0.86D : 0.52D) * scale;
        double half = (wave.finalWave ? 0.145D : 0.105D) * scale;
        double heightEnvelope = Math.min(1.0D, elapsed / 2.5D) * (1.0D - smooth((t - 0.62D) / 0.38D));
        for (int i = 0; i < count; i++) {
            double angle = rotation + i * TAU / count;
            double bump = 0.35D + 0.65D * (0.5D + 0.5D * Math.sin(i * 1.7D + phaseOffset + elapsed * 0.55D));
            double height = Math.max(0.05D, maxHeight * bump * heightEnvelope);
            double cx = wave.x + Math.cos(angle) * ringRadius - eye.x;
            double cz = wave.z + Math.sin(angle) * ringRadius - eye.z;
            cube(pose, out, cx, wave.y + 0.03D - eye.y, cz, half, height, angle + elapsed * 0.05D, alpha);
        }
    }

    private static void cube(PoseStack.Pose pose, VertexConsumer out, double cx, double bottom, double cz,
                             double half, double height, double yaw, double alpha) {
        double cos = Math.cos(yaw);
        double sin = Math.sin(yaw);
        int a = Math.max(0, Math.min(255, (int) Math.round(alpha * 255.0D)));
        double h = half;
        face(pose, out, cx, bottom, cz, cos, sin, a, 0.0D, 1.0D, 0.0D, 1.0D, new double[] {
                -h, height, -h, 0.0D, 0.0D,
                -h, height, h, 0.0D, 1.0D,
                h, height, h, 1.0D, 1.0D,
                h, height, -h, 1.0D, 0.0D});
        face(pose, out, cx, bottom, cz, cos, sin, a, 1.0D, 0.0D, 0.0D, 0.86D, new double[] {
                h, 0.0D, h, 0.0D, 1.0D,
                h, 0.0D, -h, 1.0D, 1.0D,
                h, height, -h, 1.0D, 0.0D,
                h, height, h, 0.0D, 0.0D});
        face(pose, out, cx, bottom, cz, cos, sin, a, -1.0D, 0.0D, 0.0D, 0.78D, new double[] {
                -h, 0.0D, -h, 0.0D, 1.0D,
                -h, 0.0D, h, 1.0D, 1.0D,
                -h, height, h, 1.0D, 0.0D,
                -h, height, -h, 0.0D, 0.0D});
        face(pose, out, cx, bottom, cz, cos, sin, a, 0.0D, 0.0D, 1.0D, 0.94D, new double[] {
                -h, 0.0D, h, 1.0D, 1.0D,
                h, 0.0D, h, 0.0D, 1.0D,
                h, height, h, 0.0D, 0.0D,
                -h, height, h, 1.0D, 0.0D});
        face(pose, out, cx, bottom, cz, cos, sin, a, 0.0D, 0.0D, -1.0D, 0.72D, new double[] {
                h, 0.0D, -h, 1.0D, 1.0D,
                -h, 0.0D, -h, 0.0D, 1.0D,
                -h, height, -h, 0.0D, 0.0D,
                h, height, -h, 1.0D, 0.0D});
    }

    private static void face(PoseStack.Pose pose, VertexConsumer out, double cx, double bottom, double cz,
                             double cos, double sin, int alpha, double nx, double ny, double nz, double shade,
                             double[] vertices) {
        float normalX = (float) (nx * cos - nz * sin);
        float normalZ = (float) (nx * sin + nz * cos);
        int color = (int) Math.round(255.0D * shade);
        for (int i = 0; i < 4; i++) {
            double lx = vertices[i * 5];
            double ly = vertices[i * 5 + 1];
            double lz = vertices[i * 5 + 2];
            float u = (float) vertices[i * 5 + 3];
            float v = (float) vertices[i * 5 + 4];
            double wx = cx + lx * cos - lz * sin;
            double wz = cz + lx * sin + lz * cos;
            out.vertex(pose.pose(), (float) wx, (float) (bottom + ly), (float) wz)
                    .color(color, color, color, alpha).uv(u, v)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT)
                    .normal(pose.normal(), normalX, (float) ny, normalZ).endVertex();
        }
    }

    private static double smooth(double value) {
        double t = Math.max(0.0D, Math.min(1.0D, value));
        return t * t * (3.0D - 2.0D * t);
    }

    private static double easeOutCubic(double value) {
        double t = Math.max(0.0D, Math.min(1.0D, value));
        double inv = 1.0D - t;
        return 1.0D - inv * inv * inv;
    }

    private static void billboard(PoseStack.Pose pose, VertexConsumer out, double x, double y, double z,
                                  double halfW, double halfH, double roll, double rightX, double rightZ,
                                  int r, int g, int b, int alpha) {
        double cos = Math.cos(roll);
        double sin = Math.sin(roll);
        double[] us = {-1.0D, 1.0D, 1.0D, -1.0D};
        double[] vs = {-1.0D, -1.0D, 1.0D, 1.0D};
        float[] uv = {0.0F, 1.0F, 1.0F, 1.0F, 1.0F, 0.0F, 0.0F, 0.0F};
        for (int i = 0; i < 4; i++) {
            double sx = us[i] * halfW * cos - vs[i] * halfH * sin;
            double sy = us[i] * halfW * sin + vs[i] * halfH * cos;
            out.vertex(pose.pose(), (float) (x + rightX * sx), (float) (y + sy), (float) (z + rightZ * sx))
                    .color(r, g, b, alpha).uv(uv[i * 2], uv[i * 2 + 1])
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT)
                    .normal(pose.normal(), -(float) rightZ, 0.0F, (float) rightX).endVertex();
        }
    }

    private static void groundRing(PoseStack.Pose pose, VertexConsumer out, double x, double y, double z,
                                   double half, double angle, int alpha) {
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        groundVertex(pose, out, x, y, z, -half, -half, cos, sin, 0.0F, 0.0F, alpha);
        groundVertex(pose, out, x, y, z, -half, half, cos, sin, 0.0F, 1.0F, alpha);
        groundVertex(pose, out, x, y, z, half, half, cos, sin, 1.0F, 1.0F, alpha);
        groundVertex(pose, out, x, y, z, half, -half, cos, sin, 1.0F, 0.0F, alpha);
    }

    private static void groundVertex(PoseStack.Pose pose, VertexConsumer out, double x, double y, double z,
                                     double dx, double dz, double cos, double sin, float u, float v, int alpha) {
        out.vertex(pose.pose(), (float) (x + dx * cos - dz * sin), (float) y, (float) (z + dx * sin + dz * cos))
                .color(255, 255, 255, alpha).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT).normal(pose.normal(), 0.0F, 1.0F, 0.0F).endVertex();
    }
}
