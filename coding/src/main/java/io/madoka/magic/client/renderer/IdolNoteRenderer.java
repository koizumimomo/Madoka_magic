package io.madoka.magic.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import io.madoka.magic.MadokaMagic;
import io.madoka.magic.entity.IdolNoteEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public final class IdolNoteRenderer extends EntityRenderer<IdolNoteEntity> {
    private static final int BURST_FRAMES = 8;
    private static final ResourceLocation QUAVER = texture("particle/idol_quaver");
    private static final ResourceLocation ENCORE = texture("particle/idol_encore");
    private static final ResourceLocation BURST_LIGHT = texture("entity/idol_note_burst_light");
    private static final ResourceLocation BURST_DARK = texture("entity/idol_note_burst_dark");
    private static final RenderType QUAVER_LAYER = RenderType.entityTranslucentEmissive(QUAVER);
    private static final RenderType ENCORE_LAYER = RenderType.entityTranslucentEmissive(ENCORE);
    private static final RenderType BURST_LIGHT_LAYER = RenderType.entityTranslucentEmissive(BURST_LIGHT);
    private static final RenderType BURST_DARK_LAYER = RenderType.entityTranslucentEmissive(BURST_DARK);

    public IdolNoteRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(IdolNoteEntity note, float yaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int light) {
        double time = note.tickCount + (double) partialTick;
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        boolean dark = note.dark();
        int phase = note.phase();
        if (phase <= 0) {
            // 飞行中的音符与星环两种形态共用新贴图；命中后的绽放波仍按原色/紫黑分色。
            var halo = new RitualSprites(pose, buffers, camera, ENCORE_LAYER);
            double haloSize = 0.46D + 0.035D * Math.sin(time * 0.30D);
            halo.drawTile(0, 1, 1, 64, 64, 0, 0.14D, 0, haloSize, haloSize,
                    time * 0.09D, 0xffffff, 0.95D);
            var sprites = new RitualSprites(pose, buffers, camera, QUAVER_LAYER);
            sprites.drawTile(0, 1, 1, 32, 32, 0, 0.14D, 0, 0.30D, 0.30D,
                    Math.sin(time * 0.22D + note.getId()) * 0.22D, 0xffffff, 1.0D);
        } else {
            var sprites = new RitualSprites(pose, buffers, camera, dark ? BURST_DARK_LAYER : BURST_LIGHT_LAYER);
            int age = Mth.clamp(phase - 1, 0, BURST_FRAMES - 1);
            double t = age / (double) (BURST_FRAMES - 1);
            double size = 0.75D + 2.35D * (1.0D - (1.0D - t) * (1.0D - t));
            sprites.drawTile(age, BURST_FRAMES, 1, 64, 64, 0, 0.05D, 0, size, size, 0.0D, 0xffffff, 1.0D);
        }
    }

    @Override
    public ResourceLocation getTextureLocation(IdolNoteEntity note) {
        return QUAVER;
    }

    private static ResourceLocation texture(String path) {
        return ResourceLocation.fromNamespaceAndPath(MadokaMagic.MODID, "textures/" + path + ".png");
    }
}
