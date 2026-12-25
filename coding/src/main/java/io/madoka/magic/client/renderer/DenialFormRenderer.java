package io.madoka.magic.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.madoka.magic.entity.SilverGirlEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/** Entity-local seals: bounded geometry, no persistent emitter or detached orbiting particles. */
final class DenialFormRenderer {
    private static final ResourceLocation CIRCLE=resource("denial_circle");
    private static final ResourceLocation GLOW=resource("denial_circle_glow");
    private static final ResourceLocation[] MOTES={resource("denial_sigil_0"),resource("denial_sigil_1"),resource("denial_sigil_2")};
    private static final double TAU=Math.PI*2;
    private static final float[][] CORNERS={{-1,-1,0,0},{-1,1,0,1},{1,1,1,1},{1,-1,1,0}};

    private DenialFormRenderer() {}

    private static ResourceLocation resource(String name) {
        return ResourceLocation.fromNamespaceAndPath("madoka_magic","textures/particle/"+name+".png");
    }

    static void render(SilverGirlEntity girl,float partial,PoseStack pose,MultiBufferSource buffers) {
        if(!girl.isAlive()||!girl.isMagical()||girl.isInvisible())return;
        var client=Minecraft.getInstance();
        double distance=client.gameRenderer.getMainCamera().getPosition().distanceToSqr(girl.position());
        if(distance>48*48)return;
        double time=girl.tickCount+partial;
        float angle=(float)((time%1200)*TAU/1200);
        pose.pushPose();pose.translate(0,.045,0);
        circle(pose,buffers,1.05F,angle,215);pose.popPose();
        pose.pushPose();pose.translate(0,girl.isCrying()?1.7:2.2,0);
        circle(pose,buffers,.29F,-angle,225);pose.popPose();

        int count=distance>24*24?3:6;
        ParticleStatus setting=client.options.particles().get();
        if(setting==ParticleStatus.DECREASED)count=Math.min(count,3);
        if(setting==ParticleStatus.MINIMAL)count=Math.min(count,2);
        for(int i=0;i<count;i++) {
            double phase=(time%240)*TAU/240+i*TAU/count+girl.getId()*.618;
            double radius=.76+.07*Math.sin(time*TAU/100+i);
            double height=(girl.isCrying()?.35:.55)+(i%3)*.4+.12*Math.sin(phase*2);
            pose.pushPose();
            pose.translate(Math.cos(phase)*radius,height,Math.sin(phase)*radius);
            pose.mulPose(client.getEntityRenderDispatcher().cameraOrientation());
            pose.mulPose(Axis.ZP.rotation((float)(.14*Math.sin(phase+i))));
            billboard(pose,buffers.getBuffer(RenderType.entityTranslucentEmissive(MOTES[i%MOTES.length])),
                    .14F,(int)(195+40*Math.sin(phase+i)));
            pose.popPose();
        }
    }

    private static void circle(PoseStack pose,MultiBufferSource buffers,float radius,float angle,int alpha) {
        pose.pushPose();pose.mulPose(Axis.YP.rotation(-angle));
        var matrix=pose.last();
        float gain=(alpha/255F)*(.75F+.08F*(float)Math.sin(angle*3));
        var glow=buffers.getBuffer(RenderType.eyes(GLOW));
        // Additive glow is culled, so emit both windings for an overhead ring seen from below.
        horizontal(matrix,glow,radius,Math.round(255*gain),255,false);
        horizontal(matrix,glow,radius,Math.round(255*gain),255,true);
        horizontal(matrix,buffers.getBuffer(RenderType.entityTranslucentEmissive(CIRCLE)),radius,255,alpha,false);
        pose.popPose();
    }

    private static void horizontal(PoseStack.Pose pose,VertexConsumer out,float r,int rgb,int alpha,boolean reverse) {
        for(int i=0;i<4;i++) {
            var v=CORNERS[reverse?3-i:i];vertex(pose,out,v[0]*r,0,v[1]*r,v[2],v[3],rgb,alpha,0,1,0);
        }
    }

    private static void billboard(PoseStack pose,VertexConsumer out,float r,int alpha) {
        var matrix=pose.last();
        vertex(matrix,out,-r,-r,0,0,1,255,alpha,0,0,1);
        vertex(matrix,out,r,-r,0,1,1,255,alpha,0,0,1);
        vertex(matrix,out,r,r,0,1,0,255,alpha,0,0,1);
        vertex(matrix,out,-r,r,0,0,0,255,alpha,0,0,1);
    }

    private static void vertex(PoseStack.Pose pose,VertexConsumer out,float x,float y,float z,float u,float v,
                               int rgb,int alpha,float nx,float ny,float nz) {
        out.vertex(pose.pose(),x,y,z).color(rgb,rgb,rgb,alpha).uv(u,v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT)
                .normal(pose.normal(),nx,ny,nz).endVertex();
    }
}
