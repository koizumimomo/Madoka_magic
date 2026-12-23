package io.madoka.magic.client.renderer;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.madoka.magic.MadokaMagic;
import io.madoka.magic.dimension.MadokaDimensions;
import io.madoka.magic.entity.WitchTypes;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FogType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.Map;

@Mod.EventBusSubscriber(modid = MadokaMagic.MODID, value = Dist.CLIENT)
public final class WitchBarrierSky {
    private static final ResourceKey<Level> MERMAID_DIMENSION = MadokaDimensions.witchLevel(WitchTypes.MERMAID);
    private static final ResourceKey<Level> ABYSS_DIMENSION = MadokaDimensions.witchLevel("the_leviathan");
    private static final ResourceKey<Level> STORM_DIMENSION = MadokaDimensions.witchLevel("scylla");
    private static final ResourceKey<Level> CATHEDRAL = MadokaDimensions.witchLevel(WitchTypes.SALVATION);
    private static final ResourceKey<Level> RECEPTION = MadokaDimensions.witchLevel("candeloro");
    private static final ResourceKey<Level> CALDERA = MadokaDimensions.witchLevel("brunhilde");
    private static final ResourceLocation METEOR = ResourceLocation.fromNamespaceAndPath(
            MadokaMagic.MODID, "textures/environment/brunhilde_meteor.png");
    private static final ResourceKey<Level> TEA_DIMENSION = MadokaDimensions.witchLevel("annegret");
    private static final ResourceLocation TEA_DIAL = ResourceLocation.fromNamespaceAndPath(
            MadokaMagic.MODID, "textures/environment/tea_dial.png");
    private static final ResourceKey<Level> TOMB_DIMENSION = MadokaDimensions.witchLevel("ancient_remnant");
    private static final ResourceKey<Level> IDOL_DIMENSION = MadokaDimensions.witchLevel("idol");
    private static final Map<ResourceKey<Level>, Sky> SKIES = Map.ofEntries(
            sky("sacrifice", 0x5a493d, 0x543319, 0x372619),
            sky("take", 0x58362a, 0x4d2b1c, 0x2b1712),
            sky("atonement", 0x3a4c60, 0x293d56, 0x1e2f48),
            sky(WitchTypes.WITHER, 0x3b3137, 0x2d252d, 0x211b22),
            sky(WitchTypes.SALVATION, 0xab344a, 0x4b182c, 0x130e20),
            sky(WitchTypes.NUTCRACKER, 0x513643, 0x372133, 0x2b1929),
            sky("candeloro", 0xffc37e, 0x995039, 0x30162b),
            sky(WitchTypes.MERMAID, 0x375f61, 0x112931, 0x071016),
            sky(WitchTypes.OPHELIA, 0x421f23, 0x3c1d20, 0x271417),
            sky("idol", 0x5a1c34, 0x3a1a30, 0x1a0d29),
            sky(WitchTypes.GLUTTONY, 0x3c4327, 0x2c321e, 0x202618),
            sky("brunhilde", 0xf88345, 0x9b3430, 0x24142b),
            sky("sieglinde", 0x77705a, 0x5c594c, 0x393a37),
            sky("annegret", 0xffbb99, 0xb85979, 0x381d41),
            sky("netherite_monstrosity", 0x654536, 0x4d302a, 0x261d24),
            sky("ignis", 0x79412f, 0x572b2d, 0x2b1925),
            sky("the_leviathan", 0x372940, 0x281a38, 0x151222),
            sky("amethyst_crab", 0x65516e, 0x4b385c, 0x251d34),
            sky("ancient_remnant", 0x875638, 0x623729, 0x231c27),
            sky("scylla", 0x2d505b, 0x1b3545, 0x112333),
            sky("ender_guardian", 0x4f5d52, 0x34473f, 0x1e302d),
            sky("the_harbinger", 0x62505e, 0x443849, 0x292535),
            sky("maledictus", 0x46545a, 0x2c3c46, 0x192a35));
    private static final ResourceLocation STAFF = ResourceLocation.fromNamespaceAndPath(
            MadokaMagic.MODID, "textures/environment/oktavia_staff.png");
    private static final float RADIUS = 32.0F;
    private static final float TURN = (float) (Math.PI * 2.0);
    private static final int PANORAMA_COPIES = 2;
    private static final int COLUMNS = 48;
    private static final int ROWS = 20;
    private static final float LOW_ELEVATION = -4.0F;
    private static final float HIGH_ELEVATION = 48.0F;
    private static final float CAP_START = 56.0F;
    private static final float[] GRADIENT_ELEVATIONS = {-90.0F, 0.0F, 23.0F, 52.0F, 90.0F};

    private WitchBarrierSky() {}

    private static Map.Entry<ResourceKey<Level>, Sky> sky(String theme, int horizon, int mid, int zenith) {
        var texture = ResourceLocation.fromNamespaceAndPath(MadokaMagic.MODID, "textures/environment/" + theme + "_sky.png");
        return Map.entry(MadokaDimensions.witchLevel(theme), new Sky(texture, horizon, mid, zenith));
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) {
            return;
        }
        Sky sky = visibleSky(event.getCamera());
        if (sky == null) {
            return;
        }

        Matrix4f view = event.getPoseStack().last().pose();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        try {
            drawGradient(view, sky);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            var mc = Minecraft.getInstance();
            var key = mc.level.dimension();
            // 未附带远景画时保留渐变天空，不画紫黑缺图。
            if (CATHEDRAL.equals(key)) {
                if (mc.getResourceManager().getResource(sky.panorama()).isPresent()) {
                    drawPanorama(view, sky.panorama());
                }
                drawVeils(view, mc.level.getGameTime(), event.getPartialTick());
            } else if (RECEPTION.equals(key)) {
                if (mc.getResourceManager().getResource(sky.panorama()).isPresent()) {
                    drawPanorama(view, sky.panorama());
                }
                drawInvitations(view, mc.level.getGameTime(), event.getPartialTick());
            } else if (CALDERA.equals(key)) {
                drawLastImpact(view, mc.level.getGameTime(), event.getPartialTick());
            } else if (!(IDOL_DIMENSION.equals(key) || TEA_DIMENSION.equals(key) || STORM_DIMENSION.equals(key) || TOMB_DIMENSION.equals(key) || ABYSS_DIMENSION.equals(key))
                    || mc.getResourceManager().getResource(sky.panorama()).isPresent()) {
                drawPanorama(view, sky.panorama());
            }
            if (TEA_DIMENSION.equals(key)) {
                drawTeaTime(view, mc.level.getGameTime(), event.getPartialTick());
            }
            if (STORM_DIMENSION.equals(key)) {
                drawSquall(view, mc.level.getGameTime(), event.getPartialTick());
            }
            if (MERMAID_DIMENSION.equals(Minecraft.getInstance().level.dimension())) {
                double time = (Minecraft.getInstance().level.getGameTime() % 72000L + event.getPartialTick()) / 20.0;
                drawStaves(view, time);
            }
        } finally {
            RenderSystem.disableBlend();
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
        }
    }

    @SubscribeEvent
    public static void colorFog(ViewportEvent.ComputeFogColor event) {
        Sky sky = visibleSky(event.getCamera());
        if (sky != null) {
            int horizon = sky.horizon();
            event.setRed((horizon >> 16 & 255) / 255.0F);
            event.setGreen((horizon >> 8 & 255) / 255.0F);
            event.setBlue((horizon & 255) / 255.0F);
        }
    }

    @SubscribeEvent
    public static void extendHorizonFog(ViewportEvent.RenderFog event) {
        float far = event.getFarPlaneDistance();
        if (event.getMode() == FogRenderer.FogMode.FOG_TERRAIN && far > 36.0F && visibleSky(event.getCamera()) != null) {
            event.setNearPlaneDistance(Math.min(event.getNearPlaneDistance(), Math.max(26.0F, far * 0.56F)));
            event.setFarPlaneDistance(far * 0.90F);
            event.setCanceled(true);
        }
    }

    private static Sky visibleSky(Camera camera) {
        var level = Minecraft.getInstance().level;
        if (level == null) return null;
        FogType fluid = camera.getFluidInCamera();
        boolean aquaticBarrier = fluid == FogType.WATER && ABYSS_DIMENSION.equals(level.dimension());
        if (fluid != FogType.NONE && !aquaticBarrier
                || camera.getEntity() instanceof LivingEntity viewer
                && (viewer.hasEffect(MobEffects.BLINDNESS) || viewer.hasEffect(MobEffects.DARKNESS))) {
            return null;
        }
        return SKIES.get(level.dimension());
    }

    private static void drawGradient(Matrix4f view, Sky sky) {
        int[] colors = {sky.horizon(), sky.horizon(), sky.mid(), sky.zenith(), sky.zenith()};
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int column = 0; column < COLUMNS; column++) {
            float start = TURN * column / COLUMNS;
            float end = TURN * (column + 1) / COLUMNS;
            for (int row = 0; row < GRADIENT_ELEVATIONS.length - 1; row++) {
                float bottom = GRADIENT_ELEVATIONS[row];
                float top = GRADIENT_ELEVATIONS[row + 1];
                int lowerColor = colors[row];
                int upperColor = colors[row + 1];
                gradientVertex(buffer, view, start, bottom, lowerColor);
                gradientVertex(buffer, view, end, bottom, lowerColor);
                gradientVertex(buffer, view, end, top, upperColor);
                gradientVertex(buffer, view, start, top, upperColor);
            }
        }
        BufferUploader.drawWithShader(buffer.end());
    }

    private static void drawPanorama(Matrix4f view, ResourceLocation panorama) {
        RenderSystem.setShaderTexture(0, panorama);
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (int panel = 0; panel < PANORAMA_COPIES; panel++) {
            float origin = TURN * (panel / (float) PANORAMA_COPIES - 0.25F);
            float span = TURN / PANORAMA_COPIES;
            // Adjacent panels share their edge pixels to keep the panorama continuous.
            boolean mirrored = panel % 2 != 0;
            for (int column = 0; column < COLUMNS; column++) {
                float left = column / (float) COLUMNS;
                float right = (column + 1) / (float) COLUMNS;
                float uLeft = mirrored ? 1 - left : left;
                float uRight = mirrored ? 1 - right : right;
                for (int row = 0; row < ROWS; row++) {
                    float lower = row / (float) ROWS;
                    float upper = (row + 1) / (float) ROWS;
                    float bottom = panoramaElevation(lower);
                    float top = panoramaElevation(upper);
                    int lowerAlpha = panoramaAlpha(lower);
                    int upperAlpha = panoramaAlpha(upper);
                    texturedVertex(buffer, view, origin + span * left, bottom, uLeft, 1 - lower, lowerAlpha);
                    texturedVertex(buffer, view, origin + span * right, bottom, uRight, 1 - lower, lowerAlpha);
                    texturedVertex(buffer, view, origin + span * right, top, uRight, 1 - upper, upperAlpha);
                    texturedVertex(buffer, view, origin + span * left, top, uLeft, 1 - upper, upperAlpha);
                }
            }
        }
        drawZenithCap(buffer, view);
        BufferUploader.drawWithShader(buffer.end());
    }

    private static float panoramaElevation(float height) {
        float dome = Mth.clamp((height - 0.65F) / 0.35F, 0, 1);
        return Mth.lerp(height, LOW_ELEVATION, HIGH_ELEVATION) + 20 * smooth(dome);
    }

    private static int panoramaAlpha(float height) {
        float vertical = Mth.clamp(Math.min(height / 0.24F, (1 - height) / 0.30F), 0, 1);
        return Math.round(255 * smooth(vertical));
    }

    private static float smooth(float value) {
        return value * value * (3 - 2 * value);
    }

    private static void drawZenithCap(BufferBuilder buffer, Matrix4f view) {
        // Project the center of the artwork onto the cap to avoid pinching the panorama at the pole.
        int rings = 8;
        for (int column = 0; column < COLUMNS; column++) {
            float start = TURN * column / COLUMNS;
            float end = TURN * (column + 1) / COLUMNS;
            for (int ring = 0; ring < rings; ring++) {
                float bottom = Mth.lerp(ring / (float) rings, CAP_START, 90.0F);
                float top = Mth.lerp((ring + 1) / (float) rings, CAP_START, 90.0F);
                capVertex(buffer, view, start, bottom);
                capVertex(buffer, view, end, bottom);
                capVertex(buffer, view, end, top);
                capVertex(buffer, view, start, top);
            }
        }
    }

    private static void capVertex(BufferBuilder buffer, Matrix4f view, float angle, float elevation) {
        float radial = Mth.cos(elevation * Mth.DEG_TO_RAD);
        float u = 0.5F - 0.28F * radial * Mth.sin(angle);
        float v = 0.25F + 0.32F * radial * Mth.cos(angle);
        int alpha = Math.round(255 * smooth(Mth.clamp((elevation - CAP_START) / 18.0F, 0, 1)));
        texturedVertex(buffer, view, angle, elevation, u, v, alpha);
    }

    /** 没有收件人的信越飘越高。全部绘在天球上，不生成实体或遮挡战斗预警。 */
    private static void drawInvitations(Matrix4f view, long ticks, float partial) {
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float cycle = ((ticks % 1800L) + partial) / 1800F;
        for (int i = 0; i < 52; i++) {
            float f = (cycle + i * .618034F) % 1;
            float sway = TURN * f + i;
            float yaw = TURN * i / 52 + .12F * Mth.sin(sway);
            float elevation = 6 + 72 * f;
            int alpha = (int)(195 * Mth.sin(f * TURN / 2));
            float size = .42F + (i % 4) * .23F;
            Matrix4f card = new Matrix4f(view).rotateY(-yaw).rotateX(-elevation * Mth.DEG_TO_RAD)
                    .translate(0, 0, RADIUS).rotateZ(.48F * Mth.cos(sway * 2)).scale(size);
            b.vertex(card,-1,-.6F,0).color(221,141,84,alpha).endVertex();
            b.vertex(card, 1,-.6F,0).color(247,180,116,alpha).endVertex();
            b.vertex(card, 1, .6F,0).color(255,224,168,alpha).endVertex();
            b.vertex(card,-1, .6F,0).color(255,224,168,alpha).endVertex();
            b.vertex(card,-1,.6F,0).color(255,249,220,alpha).endVertex();
            b.vertex(card, 1,.6F,0).color(255,249,220,alpha).endVertex();
            b.vertex(card,.05F,-.12F,0).color(255,238,187,alpha).endVertex();
            b.vertex(card,-.05F,-.12F,0).color(255,238,187,alpha).endVertex();
            b.vertex(card,-.18F,-.08F,0).color(148,38,36,alpha).endVertex();
            b.vertex(card,0,.1F,0).color(205,61,43,alpha).endVertex();
            b.vertex(card,.18F,-.08F,0).color(148,38,36,alpha).endVertex();
            b.vertex(card,0,-.26F,0).color(108,24,35,alpha).endVertex();
        }
        BufferUploader.drawWithShader(b.end());
    }

    /** 暗色云带在尖拱背后逆向流动，天顶留空。 */
    private static void drawVeils(Matrix4f view, long ticks, float partial) {
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float time = ((ticks % 14400) + partial) * TURN / 14400;
        for (int layer = 0; layer < 6; layer++) {
            float drift = time * (layer % 2 == 0 ? 2 : -1) + layer;
            for (int i = 0; i < 128; i++) {
                for (int j = 0; j < 4; j++) {
                    float a = (i + (j == 1 || j == 2 ? 1 : 0)) * TURN / 128;
                    float u = a + drift;
                    float edge = 28 - 7 * layer + 4 * Mth.sin(u * 4) + 2 * Mth.cos(u * 9) + Mth.sin(u * 21);
                    skyVertex(b, view, a, j < 2 ? edge - 19 : edge)
                            .color(25 + layer * 4, 8, 23, j < 2 ? 0 : 155).endVertex();
                }
            }
        }
        BufferUploader.drawWithShader(b.end());
    }

    /** 风暴只在天幕上移动，闪光局限在远处云层，不改变世界天气，也不产生雷击实体。 */
    private static void drawSquall(Matrix4f view, long ticks, float partial) {
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float t = (ticks % 2400 + partial) / 2400.0F;
        float bolt = TURN * ((ticks / 193 % 7) / 7.0F + 0.025F);
        float flare = Math.max(0, 1 - (ticks % 193 + partial) / 12.0F);
        for (int layer = 0; layer < 5; layer++) {
            for (int i = 0; i < 96; i++) {
                float a = i * TURN / 96, next = (i+1) * TURN / 96;
                for (int j = 0; j < 4; j++) {
                    float angle = j == 0 || j == 3 ? a : next;
                    float offset = angle + t * TURN * (layer % 2 == 0 ? 1 : -1);
                    float base = 9 + layer * 10 + 5 * Mth.sin(offset*3 + layer) + 2 * Mth.cos(offset*8);
                    int glint = (int)(135 * flare * Math.pow(Math.max(0, Mth.cos(angle-bolt)), 14));
                    skyVertex(b, view, angle, j < 2 ? base : base+17)
                            .color(13+glint, 28+glint, 48+glint, j < 2 ? 184 : 0).endVertex();
                }
            }
        }
        if (flare > 0) {
            float x = bolt;
            for (int i = 0; i < 11; i++) {
                float nx = x + (i % 3 == 1 ? 0.054F : -0.019F);
                int y = 47 - 4*i, alpha = (int)(flare*235);
                skyVertex(b, view, x, y).color(190,235,255,alpha).endVertex();
                skyVertex(b, view, x+0.009F, y).color(190,235,255,alpha).endVertex();
                skyVertex(b, view, nx+0.007F, y-4).color(178,215,255,alpha).endVertex();
                skyVertex(b, view, nx, y-4).color(178,215,255,alpha).endVertex();
                x = nx;
            }
        }
        BufferUploader.drawWithShader(b.end());
    }

    /** 正南火山上方的撞击瞬间。余烬、碎星和脉冲光环只在天球上绘制。 */
    private static void drawLastImpact(Matrix4f view, long ticks, float partial) {
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float time = ((ticks % 1200L) + partial) / 1200F;
        for (int i=0; i<192; i++) {
            boolean falling = i%6==0;
            float f = (time*(falling ? 6 : 2) + i*.618034F)%1;
            float a = i*TURN/192 + (falling ? f*.21F : .07F*Mth.sin(time*TURN+i));
            float y = falling ? 74-66*f : 3+56*f;
            float h = falling ? 5 : .6F;
            float w = (falling ? .004F : .003F)/Mth.cos(y*Mth.DEG_TO_RAD);
            int alpha = (int)(207*Mth.sin(f*TURN/2));
            float tail = falling ? a-.018F : a;
            skyVertex(b,view,a-w,y).color(255,136,58,alpha).endVertex();
            skyVertex(b,view,a,y-.25F).color(255,240,165,alpha).endVertex();
            skyVertex(b,view,a+w,y).color(255,187,90,alpha).endVertex();
            skyVertex(b,view,tail,y+h).color(240,58,24,0).endVertex();
        }
        Matrix4f rock = new Matrix4f(view).rotateX(-33*Mth.DEG_TO_RAD).translate(0,0,RADIUS);
        for (int i=0; i<96; i++) {
            float a = i*TURN/96, next = (i+1)*TURN/96;
            float glow = 14+Mth.sin(time*TURN*10);
            for (int j=0; j<4; j++) {
                float angle = j==0 || j==3 ? a : next;
                float r = j<2 ? 6 : glow;
                b.vertex(rock,r*Mth.sin(angle),r*Mth.cos(angle),0).color(255,98,21,j<2 ? 202 : 0).endVertex();
            }
        }
        BufferUploader.drawWithShader(b.end());
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0,METEOR);
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (int j=0; j<4; j++) {
            int u = j==1 || j==2 ? 1 : 0, v = j<2 ? 0 : 1;
            b.vertex(rock,8-16*u,8-16*v,0).uv(u,v).color(255,255,255,255).endVertex();
        }
        BufferUploader.drawWithShader(b.end());
    }

    /** 糖珠帷幔和倒走的饼干钟。正南看去为屏幕右方的是世界 -X。 */
    private static void drawTeaTime(Matrix4f view, long ticks, float partial) {
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float t = TURN * ((ticks % 2400L + partial) / 2400.0F);
        for (int i = 0; i < 240; i++) {
            float a = TURN * i / 240;
            float drape = 23 - 9 * Mth.cos(a * 12);
            pearl(b, view, a, drape, i % 20 == 0 ? 1.2F : .45F, 195);
            pearl(b, view, a, drape + 3, .23F, 156);
            // 零散糖星缓慢上浮，只画在天幕上，不往视线前叠粒子。
            float f = (i * .618034F + t / TURN) % 1;
            pearl(b, view, a + .08F * Mth.sin(t + i), 6 + 67*f,
                    .18F + .23F * (i % 3), (int)(185 * Mth.sin(f * (float)Math.PI)));
        }
        BufferUploader.drawWithShader(b.end());

        Matrix4f dial = new Matrix4f(view).rotateX(-39 * Mth.DEG_TO_RAD).translate(0, 0, RADIUS);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, TEA_DIAL);
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (int j = 0; j < 4; j++) {
            int u = j == 1 || j == 2 ? 1 : 0, v = j < 2 ? 0 : 1;
            b.vertex(dial, 8-16*u, 8-16*v, 0).uv(u,v).color(255,255,255,255).endVertex();
        }
        BufferUploader.drawWithShader(b.end());
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float hour = TURN * ((ticks % 14400L + partial) / 14400.0F);
        hand(b, dial, hour - TURN/3, 3.3F, .29F);
        hand(b, dial, 12 * hour, 4.9F, .14F);
        BufferUploader.drawWithShader(b.end());
    }

    private static void pearl(BufferBuilder b, Matrix4f view, float a, float y, float r, int alpha) {
        float w = r * Mth.DEG_TO_RAD / Mth.cos(y * Mth.DEG_TO_RAD);
        skyVertex(b, view, a-w, y).color(255,211,178,alpha).endVertex();
        skyVertex(b, view, a, y+r).color(255,255,230,alpha).endVertex();
        skyVertex(b, view, a+w, y).color(255,233,203,alpha).endVertex();
        skyVertex(b, view, a, y-r).color(255,184,167,alpha).endVertex();
    }

    private static void hand(BufferBuilder b, Matrix4f dial, float angle, float length, float width) {
        Matrix4f m = new Matrix4f(dial).rotateZ(-angle);
        b.vertex(m, -width, -.55F, 0).color(88,20,51,255).endVertex();
        b.vertex(m, width, -.55F, 0).color(88,20,51,255).endVertex();
        b.vertex(m, width*.5F, length, 0).color(122,33,53,255).endVertex();
        b.vertex(m, -width*.5F, length, 0).color(122,33,53,255).endVertex();
    }

    private static void drawStaves(Matrix4f view, double time) {
        RenderSystem.setShaderTexture(0, STAFF);
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        int strips = 3;
        int segments = 16;
        float width = 62.0F * Mth.DEG_TO_RAD;
        for (int strip = 0; strip < strips; strip++) {
            float center = (float) (TURN * (strip / (double) strips + time / 180.0));
            float elevation = 23.0F + 3.5F * Mth.sin((float) (time * TURN / 30.0) + strip * 2.1F);
            for (int segment = 0; segment < segments; segment++) {
                float left = segment / (float) segments;
                float right = (segment + 1) / (float) segments;
                float start = center + width * (left - 0.5F);
                float end = center + width * (right - 0.5F);
                texturedVertex(buffer, view, start, elevation - 6, left, 1, 145);
                texturedVertex(buffer, view, end, elevation - 6, right, 1, 145);
                texturedVertex(buffer, view, end, elevation + 6, right, 0, 145);
                texturedVertex(buffer, view, start, elevation + 6, left, 0, 145);
            }
        }
        BufferUploader.drawWithShader(buffer.end());
    }

    private static void gradientVertex(BufferBuilder buffer, Matrix4f view, float angle, float elevation, int color) {
        skyVertex(buffer, view, angle, elevation).color(color >> 16 & 255, color >> 8 & 255, color & 255, 255).endVertex();
    }

    private static void texturedVertex(BufferBuilder buffer, Matrix4f view, float angle, float elevation,
                                       float u, float v, int alpha) {
        skyVertex(buffer, view, angle, elevation).uv(u, v).color(255, 255, 255, alpha).endVertex();
    }

    private static VertexConsumer skyVertex(BufferBuilder buffer, Matrix4f view, float angle, float elevation) {
        float radians = elevation * Mth.DEG_TO_RAD;
        float horizontal = RADIUS * Mth.cos(radians);
        return buffer.vertex(view, -horizontal * Mth.sin(angle), RADIUS * Mth.sin(radians), horizontal * Mth.cos(angle));
    }

    private record Sky(ResourceLocation panorama, int horizon, int mid, int zenith) {}
}
