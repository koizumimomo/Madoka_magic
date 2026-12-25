package io.madoka.magic.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.madoka.magic.entity.SilverRainEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/** Independent rain entities allow several stationary clouds, including in multiplayer. */
public final class SilverRainRenderer extends EntityRenderer<SilverRainEntity> {
    static final ResourceLocation CIRCLE=ResourceLocation.fromNamespaceAndPath("madoka_magic","textures/particle/silver_rain_circle.png");
    private static final ResourceLocation GLOW=ResourceLocation.fromNamespaceAndPath("madoka_magic","textures/particle/silver_rain_circle_glow.png");
    public SilverRainRenderer(EntityRendererProvider.Context context){super(context);}
    @Override public ResourceLocation getTextureLocation(SilverRainEntity rain){return CIRCLE;}
    @Override public void render(SilverRainEntity rain,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        float angle=(rain.tickCount+partial)*0.012F;
        pose.pushPose();pose.translate(0,0.045,0);
        sigil(pose.last(),buffers,rain.radius(),-angle,rain.raining()?185:200);pose.popPose();
        pose.pushPose();pose.translate(0,rain.cloudHeight(),0);
        sigil(pose.last(),buffers,rain.radius(),angle,rain.raining()?245:150);pose.popPose();
        super.render(rain,yaw,partial,pose,buffers,light);
    }
    static void sigil(PoseStack.Pose pose,MultiBufferSource buffers,float radius,float angle,int alpha) {
        var glow=buffers.getBuffer(RenderType.eyes(GLOW));
        float gain=(alpha/255F)*(0.85F+0.1F*(float)Math.sin(angle*3));
        // Eyes uses additive blending and back-face culling: emit each face once so clouds also glow from below.
        glowCorner(pose,glow,-radius,-radius,angle,0,0,gain);glowCorner(pose,glow,-radius,radius,angle,0,1,gain);
        glowCorner(pose,glow,radius,radius,angle,1,1,gain);glowCorner(pose,glow,radius,-radius,angle,1,0,gain);
        glowCorner(pose,glow,radius,-radius,angle,1,0,gain);glowCorner(pose,glow,radius,radius,angle,1,1,gain);
        glowCorner(pose,glow,-radius,radius,angle,0,1,gain);glowCorner(pose,glow,-radius,-radius,angle,0,0,gain);
        circle(pose,buffers.getBuffer(RenderType.entityTranslucentEmissive(CIRCLE)),radius,angle,alpha);
    }
    private static void glowCorner(PoseStack.Pose pose,VertexConsumer out,double x,double z,float angle,float u,float v,float gain) {
        double cos=Math.cos(angle),sin=Math.sin(angle);
        out.vertex(pose.pose(),(float)(x*cos-z*sin),0,(float)(x*sin+z*cos))
                .color(Math.round(210*gain),Math.round(240*gain),Math.round(255*gain),255)
                .uv(u,v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT)
                .normal(pose.normal(),0,1,0).endVertex();
    }
    static void circle(PoseStack.Pose pose,VertexConsumer out,float radius,float angle,int alpha) {
        corner(pose,out,-radius,-radius,angle,0,0,alpha);corner(pose,out,-radius,radius,angle,0,1,alpha);
        corner(pose,out,radius,radius,angle,1,1,alpha);corner(pose,out,radius,-radius,angle,1,0,alpha);
    }
    private static void corner(PoseStack.Pose pose,VertexConsumer out,double x,double z,float angle,float u,float v,int alpha) {
        double cos=Math.cos(angle),sin=Math.sin(angle);
        out.vertex(pose.pose(),(float)(x*cos-z*sin),0,(float)(x*sin+z*cos)).color(205,229,255,alpha)
                .uv(u,v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT)
                .normal(pose.normal(),0,1,0).endVertex();
    }
}
