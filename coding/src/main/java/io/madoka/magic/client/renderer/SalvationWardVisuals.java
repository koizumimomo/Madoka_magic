package io.madoka.magic.client.renderer;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import io.madoka.magic.MadokaMagic;
import io.madoka.magic.network.SalvationWardFx;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 跟随玩家的六瓣玻璃；破盾残片固定在受击位置，不跟着角色移动。 */
@Mod.EventBusSubscriber(modid = MadokaMagic.MODID, value = Dist.CLIENT)
public final class SalvationWardVisuals {
    private static final int PETALS = 6;
    private static final double SECTOR = 2 * Math.PI / PETALS;
    private static final int SHELL_ROWS = 8;
    private static final int BREAK_TICKS = 21;
    private static final double[] GLASS_COLUMNS = {-1, -.94, -.48, -.36, -.18, .25, .94, 1};
    private static final int[] GLASS_OPACITY = {106, 33, 59, 41, 28, 37, 106};
    private static final Vec3[][] SHELL = makeShell();
    private static final Map<Integer, Ward> WARDS = new HashMap<>();

    private record Ward(ClientLevel level, UUID owner, long received, long start, long end, Burst burst) {}
    private record Burst(Vec3 center, float angle, double height, double radius) {}

    private SalvationWardVisuals() {}

    public static void accept(SalvationWardFx msg) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        var present = WARDS.get(msg.entityId());
        if (msg.kind() == SalvationWardFx.Kind.CLEAR) {
            if (present != null && present.level == level && present.owner.equals(msg.playerId())) {
                WARDS.remove(msg.entityId());
            }
            return;
        }
        long now = level.getGameTime();
        if (msg.kind() == SalvationWardFx.Kind.OPEN) {
            if (msg.end() > now) {
                WARDS.put(msg.entityId(), new Ward(level, msg.playerId(), now, msg.start(), msg.end(), null));
            }
        } else if (level.getEntity(msg.entityId()) instanceof Player p && p.getUUID().equals(msg.playerId())) {
            var burst = new Burst(p.position(), msg.angle(), p.getBbHeight(), shellRadius(p));
            // 同一击展开并打破护盾时，直接显示裂开，不需要等玩家看到展开动画。
            WARDS.put(msg.entityId(), new Ward(level, msg.playerId(), now, now, now + BREAK_TICKS, burst));
        }
    }

    @SubscribeEvent
    public static void clientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || WARDS.isEmpty()) return;
        var level = Minecraft.getInstance().level;
        if (level == null) {
            WARDS.clear();
            return;
        }
        long now = level.getGameTime();
        WARDS.entrySet().removeIf(entry -> {
            var ward = entry.getValue();
            return ward.level != level || now >= ward.end || now - ward.received > 20
                    && level.getEntity(entry.getKey()) == null;
        });
    }

    @SubscribeEvent
    public static void leaveLevel(EntityLeaveLevelEvent event) {
        // 集成服务端也会触发此事件，但不能访问客户端效果表。
        if (!event.getLevel().isClientSide() || !(event.getEntity() instanceof Player p)) return;
        var ward = WARDS.get(p.getId());
        if (ward != null && ward.level == p.level() && ward.owner.equals(p.getUUID())) WARDS.remove(p.getId());
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || WARDS.isEmpty()) return;
        var client = Minecraft.getInstance();
        var level = client.level;
        if (level == null || client.player == null) return;
        var camera = event.getCamera();
        var eye = camera.getPosition();
        var poses = event.getPoseStack();
        var buffers = client.renderBuffers().bufferSource();
        var layer = GlassLayer.LAYER;
        VertexConsumer out = null;
        float partial = event.getPartialTick();
        double now = level.getGameTime() + partial;
        for (var entry : WARDS.entrySet()) {
            var ward = entry.getValue();
            if (ward.level != level || now >= ward.end || !(level.getEntity(entry.getKey()) instanceof Player p)
                    || !p.isAlive() || !p.getUUID().equals(ward.owner) || p.isInvisibleTo(client.player)) continue;
            var burst = ward.burst;
            Vec3 center = burst == null ? p.getPosition(partial) : burst.center;
            if (eye.distanceToSqr(center) > 48 * 48) continue;
            double height = burst == null ? p.getBbHeight() : burst.height;
            double radius = burst == null ? shellRadius(p) : burst.radius;
            if (!event.getFrustum().isVisible(new AABB(center, center).inflate(radius + 1.8, height + 0.8, radius + 1.8))) continue;
            boolean firstPerson = camera.getEntity() == p && client.options.getCameraType().isFirstPerson();
            // 第一人称只保留低位玻璃，不在准星前叠一整面罩子。
            if (firstPerson) height = Math.min(height * .46, p.getEyeHeight() * .54);
            double opacity = firstPerson ? .76 : 1;
            double age = Math.max(0, now - ward.start);
            double phase = (p.getId() & 31) * SECTOR / 32;
            if (out == null) out = buffers.getBuffer(layer);
            poses.pushPose();
            poses.translate(center.x - eye.x, center.y - eye.y, center.z - eye.z);
            if (burst == null) {
                double intro = smooth(age / 5);
                double outro = smooth((ward.end - now) / 10);
                double tint = opacity * intro * outro * (.91 + .09 * Math.sin(age * .17));
                for (int i = 0; i < PETALS; i++) {
                    poses.pushPose();
                    poses.mulPose(Axis.YP.rotation((float) -(phase + i * SECTOR)));
                    petal(poses.last().pose(), out, radius * (.82 + .18 * intro), height, tint, i);
                    poses.popPose();
                }
            } else {
                drawBreak(poses, out, burst.angle, phase, radius, height, age, opacity);
            }
            poses.popPose();
        }
        if (out != null) buffers.endBatch(layer);
    }

    private static double shellRadius(Player p) {
        return Math.max(.72, p.getBbWidth() * .78 + .28);
    }

    private static Vec3 shellPoint(double v, double u) {
        double width = .047 + .410 * Math.pow(Math.max(0, Math.sin(Math.PI * v)), .70);
        double angle = .08 * (v - .3) + u * width;
        double radius = .83 + .36 * Math.sin(Math.PI * v * .80) + .09 * v * v;
        double y = .1 + .95 * v - .12 * Math.abs(u) * v * v * v;
        return new Vec3(radius * Math.cos(angle), y, radius * Math.sin(angle));
    }

    private static Vec3[][] makeShell() {
        var points = new Vec3[SHELL_ROWS + 1][GLASS_COLUMNS.length];
        for (int row = 0; row <= SHELL_ROWS; row++) {
            for (int col = 0; col < GLASS_COLUMNS.length; col++) {
                points[row][col] = shellPoint((double) row / SHELL_ROWS, GLASS_COLUMNS[col]);
            }
        }
        return points;
    }

    private static void petal(Matrix4f pose, VertexConsumer out, double radius, double height, double fade, int index) {
        if (fade <= .005) return;
        for (int row = 0; row < SHELL_ROWS; row++) {
            double light = .80 + .20 * (row + 1) / SHELL_ROWS;
            for (int col = 0; col < GLASS_COLUMNS.length - 1; col++) {
                int alpha = (int) (GLASS_OPACITY[col] * fade * light);
                int rgb = col == 0 || col == GLASS_COLUMNS.length - 2 ? 0xffc5df
                        : col == 2 ? 0xffe5f2 : (index & 1) == 0 ? 0xeb8fb8 : 0xf5a7cc;
                shellVertex(pose, out, SHELL[row][col], radius, height, rgb, alpha);
                shellVertex(pose, out, SHELL[row + 1][col], radius, height, rgb, alpha);
                shellVertex(pose, out, SHELL[row + 1][col + 1], radius, height, rgb, alpha);
                shellVertex(pose, out, SHELL[row][col + 1], radius, height, rgb, alpha);
            }
        }
    }

    private static void drawBreak(PoseStack poses, VertexConsumer out, double direction, double phase,
                                  double radius, double height, double age, double opacity) {
        for (int i = 0; i < PETALS; i++) {
            double angle = phase + i * SECTOR;
            double hit = Math.cos(direction - angle);
            double t = age - 2.8 * (1 - hit);
            poses.pushPose();
            poses.mulPose(Axis.YP.rotation((float) -angle));
            var pose = poses.last().pose();
            if (t < 3.4) {
                petal(pose, out, radius, height, opacity * (1 - .25 * smooth(t / 3.4)), i);
                if (t >= 0) {
                    int alpha = (int) (226 * opacity * (.65 + .35 * smooth(t / 1.6)));
                    crack(pose, out, radius, height, alpha, t);
                }
            } else {
                shards(pose, out, radius, height, i, hit, t - 3.4, opacity);
            }
            poses.popPose();
        }
    }

    private static void crack(Matrix4f pose, VertexConsumer out, double r, double h, int alpha, double age) {
        seam(pose, out, r, h, alpha, .80, .57, .64, .08);
        seam(pose, out, r, h, alpha, .64, .08, .50, .26);
        if (age > .65) {
            seam(pose, out, r, h, alpha, .64, .08, .45, -.62);
            seam(pose, out, r, h, alpha, .50, .26, .31, -.12);
            seam(pose, out, r, h, alpha, .50, .26, .40, .79);
        }
        if (age > 1.5) seam(pose, out, r, h, alpha, .31, -.12, .18, .12);
    }

    private static void seam(Matrix4f pose, VertexConsumer out, double r, double h, int alpha,
                             double v0, double u0, double v1, double u1) {
        // 小段贴合曲面，不把玻璃中央画成平面。
        for (int i = 0; i < 3; i++) {
            double a = i / 3.0, b = (i + 1) / 3.0;
            double vA = v0 + (v1 - v0) * a, uA = u0 + (u1 - u0) * a;
            double vB = v0 + (v1 - v0) * b, uB = u0 + (u1 - u0) * b;
            shellVertex(pose, out, shellPoint(vA, uA - .028), r + .018, h, 0xfff0fa, alpha);
            shellVertex(pose, out, shellPoint(vB, uB - .028), r + .018, h, 0xfff0fa, alpha);
            shellVertex(pose, out, shellPoint(vB, uB + .028), r + .018, h, 0xfff0fa, alpha);
            shellVertex(pose, out, shellPoint(vA, uA + .028), r + .018, h, 0xfff0fa, alpha);
        }
    }

    private static void shards(Matrix4f pose, VertexConsumer out, double radius, double height,
                               int petal, double hit, double time, double opacity) {
        double fade = opacity * (1 - smooth(time / 12));
        if (fade <= .005) return;
        for (int i = 0; i < 7; i++) {
            double side = ((i * 7 + petal * 3) % 13 - 6) / 8.0;
            var start = shellPoint(.24 + (i * 3 % 7) * .095, side);
            double x = start.x * radius + time * (.044 + i * .004 + .018 * (1 + hit));
            double y = start.y * height + time * (.024 + i % 3 * .016) - .006 * time * time;
            double z = start.z * radius + time * side * .049;
            double spin = time * (.19 + i * .032) + i * 1.7;
            double size = (.062 + .025 * (i % 3)) * (.75 + .25 * height);
            int rgb = (i & 1) == 0 ? 0xffc0dc : 0xffe4f0;
            int alpha = (int) (162 * fade);
            shardVertex(pose, out, x, y, z, spin, size * .38, size, rgb, alpha);
            shardVertex(pose, out, x, y, z, spin, -size * .62, -size * .56, rgb, alpha);
            shardVertex(pose, out, x, y, z, spin, size * .78, -size * .25, rgb, alpha);
            // 以退化四边形绘制三角残片，沿用同一层的半透明排序。
            shardVertex(pose, out, x, y, z, spin, size * .78, -size * .25, rgb, alpha);
        }
    }

    private static void shardVertex(Matrix4f pose, VertexConsumer out, double x, double y, double z,
                                    double spin, double side, double up, int rgb, int alpha) {
        vertex(pose, out, x + side * Math.sin(spin), y + up * Math.cos(spin * .82),
                z + side * Math.cos(spin) + up * Math.sin(spin * .82) * .38, rgb, alpha);
    }

    private static void shellVertex(Matrix4f pose, VertexConsumer out, Vec3 point, double radius, double height,
                                    int rgb, int alpha) {
        vertex(pose, out, point.x * radius, point.y * height, point.z * radius, rgb, alpha);
    }

    private static void vertex(Matrix4f pose, VertexConsumer out, double x, double y, double z, int rgb, int alpha) {
        out.vertex(pose, (float) x, (float) y, (float) z)
                .color(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, alpha).endVertex();
    }

    private static double smooth(double x) {
        x = Math.min(1, Math.max(0, x));
        return x * x * (3 - 2 * x);
    }

    private static final class GlassLayer extends RenderType {
        private static final RenderType LAYER = create("madoka_salvation_glass", DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS, 4096, false, true, CompositeState.builder()
                        .setShaderState(POSITION_COLOR_SHADER)
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setDepthTestState(LEQUAL_DEPTH_TEST)
                        .setCullState(NO_CULL)
                        .setWriteMaskState(COLOR_WRITE)
                        .setOutputState(PARTICLES_TARGET)
                        .createCompositeState(false));

        private GlassLayer() {
            super("unused", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 4096,
                    false, true, () -> {}, () -> {});
        }
    }
}
