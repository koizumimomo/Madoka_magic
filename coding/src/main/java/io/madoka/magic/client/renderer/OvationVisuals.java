package io.madoka.magic.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.madoka.magic.entity.MadokaWitchEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

import static io.madoka.magic.entity.OvationPattern.*;
import static java.lang.Math.*;

/** Depth-tested stage markings; rendered independently of the particle and music settings. */
final class OvationVisuals {
    private static final int PINK = 0xff738f, GOLD = 0xffdc83, PAPER = 0xfffaf0;
    private static final int TEAL = 0x63fff3, DANGER = 0xff315b, SHADOW = 0x481d43;
    private final PoseStack.Pose pose;
    private final VertexConsumer out;

    private OvationVisuals(PoseStack.Pose pose, VertexConsumer out) {
        this.pose = pose;
        this.out = out;
    }

    static void draw(MadokaWitchEntity witch, PoseStack stack, VertexConsumer out, Vec3 camera, double now) {
        var state = witch.getArenaVisual();
        if (!state.contains("Beat") || witch.isNoAi()) return;
        Vec3 center = Vec3.atBottomCenterOf(BlockPos.of(state.getLong("Center")));
        stack.pushPose();
        stack.translate(center.x-camera.x,center.y-camera.y+.035,center.z-camera.z);
        new OvationVisuals(stack.last(),out).paint(state,now,camera.subtract(center));
        stack.popPose();
    }

    private void paint(CompoundTag state, double now, Vec3 eye) {
        Beat beat = Beat.valueOf(state.getString("Beat"));
        boolean second = state.getBoolean("Second");
        boolean reflected = state.getBoolean("Reflected");
        int round = state.getInt("Round");
        double age = max(0,now-state.getLong("Since"));
        double x = state.getDouble("X"), z = state.getDouble("Z");
        boolean active = beat == Beat.CALL || beat == Beat.WAVES;
        if (active) {
            int fans = state.getInt("Fans"), diverted = state.getInt("Diverted");
            Vec3 end = new Vec3(x,second ? 1.13 : 2.35,z);
            for (int i=0; i<4; i++) {
                Vec3 handle = axis(i).scale(CALLER_RADIUS);
                int bit = 1 << i;
                boolean stolen = (diverted & bit) != 0;
                int color = stolen ? TEAL : PINK;
                circle(handle.x,handle.z,.92,.06,(fans & bit) == 0 ? SHADOW : color,202,false);
                if ((fans & bit) != 0) string(handle.add(0,2.19,0),end,eye,stolen);
            }
            if (beat == Beat.WAVES || age >= CALL-PREVIEW) gaps(round);
            if (beat == Beat.WAVES) wave(age,round);
        }
        if (beat == Beat.PHOTO && state.getInt("Cheer") >= 5) {
            for (int i=0;i<lights(state.getInt("Cheer"));i++) lane(round+i);
            disk(0,0,SPOT,DANGER);
        }
        if (beat == Beat.FOLLOW) {
            circle(x,z,SPOT,.14,GOLD,255,true);
            circle(x,z,SPOT-.2,.04,PAPER,240,true);
            star(x,z,.45,GOLD);
        }
        if (beat == Beat.LOCK) disk(x,z,SPOT,DANGER);
        double bossZ = second ? -ANCHOR : 0;
        if (second) {
            boolean lit = reflected || beat==Beat.FOLLOW && x*x+(z-bossZ)*(z-bossZ)<=SPOT*SPOT;
            star(0,bossZ,lit ? 2.05 : 1.4,lit ? TEAL : GOLD);
            circle(0,bossZ,1.18,.085,lit ? TEAL : PAPER,235,false);
        }
        if (beat == Beat.CHANGE || beat == Beat.BOW) {
            int color = reflected ? TEAL : GOLD;
            circle(0,bossZ,2.35,.10,color,255,false);
            circle(0,bossZ,2.03,.06,PAPER,235,true);
        }
        if (second || beat == Beat.BOW) {
            Vec3 p = CHEST.add(0,-.035,bossZ);
            double size = beat == Beat.CHANGE || beat == Beat.BOW ? .49 : .31;
            Vec3 side = new Vec3(eye.z-p.z,0,p.x-eye.x).normalize();
            Vec3 up = new Vec3(0,1,0);
            jewel(p,side,up,size,reflected ? TEAL : GOLD);
            jewel(p,side,up,size*.55,PAPER);
        }
    }

    private void jewel(Vec3 p,Vec3 side,Vec3 up,double r,int color) {
        for (int i=0;i<4;i++) {
            Vec3 a = axis(i), b = axis(i+1);
            Vec3 point = up.scale(a.z*r).add(side.scale(a.x*r*.78));
            Vec3 base = up.scale(b.z*r*.21).add(side.scale(b.x*r*.21));
            for (Vec3 v : new Vec3[]{p.add(base),p.add(point),p.subtract(base),p}) {
                dot(v.x,v.y,v.z,color,250);
            }
        }
    }

    private void gaps(int round) {
        for (int i=0;i<2;i++) {
            double angle = gap(round)+i*PI;
            for (double a : new double[]{angle-HALF_GAP,angle+HALF_GAP}) {
                double x=cos(a),z=sin(a);
                line(x*SPOT,z*SPOT,x*RADIUS,z*RADIUS,.105,PAPER,245);
            }
        }
        circle(0,0,SPOT,.07,GOLD,226,true);
    }

    private void wave(double age,int round) {
        int index=waveAt(age);
        if (returning(age)) {
            for (int i=0;i<16;i++) {
                double a=i*PI/8, x=cos(a), z=sin(a);
                if (inGap(x*RADIUS,z*RADIUS,round)) continue;
                for (int sign : new int[]{-1,1}) {
                    line(x*17.7 + z*sign*.48,z*17.7 - x*sign*.48,x*16.63,z*16.63,.15,GOLD,255);
                }
            }
        }
        if (index < 0) return;
        double r = radius(index,age);
        int color = index==LAST ? GOLD : index<2 ? PINK : DANGER;
        double inner = max(0,r-BAND), outer = min(EDGE,r+BAND);
        for (int i=0;i<144;i++) {
            double a = i*PI/72, b = (i+1)*PI/72;
            double stop = inGap(cos((a+b)*.5)*RADIUS,sin((a+b)*.5)*RADIUS,round) ? min(SPOT,outer) : outer;
            if (stop <= inner) continue;
            sector(0,0,a,b,inner,stop,color,124);
            if (r<=stop) sector(0,0,a,b,max(0,r-.115),min(stop,r+.115),PAPER,244);
        }
    }

    private void lane(int index) {
        Vec3 along = axis(index), side = axis(index+1);
        Vec3 a = side.scale(HALF_WIDTH), b = along.scale(RADIUS);
        strip(Vec3.ZERO,b,HALF_WIDTH*2,DANGER,91);
        strip(a,b.add(a),.13,PINK,254);
        strip(a.scale(-1),b.subtract(a),.13,PINK,254);
        strip(b.add(a),b.subtract(a),.13,PINK,254);
        for (double d=.1;d<RADIUS-2;d+=.8) {
            strip(along.scale(d).subtract(a),along.scale(d+2).add(a),.09,GOLD,201);
        }
    }

    private void disk(double x,double z,double r,int color) {
        circle(x,z,r,r,color,102,false);
        circle(x,z,r,.14,PINK,253,false);
        circle(x,z,r-.2,.05,PAPER,251,false);
        for (double t=-r+.25;t<r;t+=.48) {
            double length=sqrt(r*r-t*t), u=(t+length)/sqrt(2), v=(t-length)/sqrt(2);
            line(x+u,z+v,x+v,z+u,.085,GOLD,205);
        }
    }

    private void circle(double x,double z,double r,double width,int color,int alpha,boolean dashed) {
        for (int i=0;i<64;i++) {
            if (!dashed || (i/2)%2==0) sector(x,z,i*PI/32,(i+1)*PI/32,r-width,r,color,alpha);
        }
    }

    private void sector(double x,double z,double a,double b,double lo,double hi,int c,int alpha) {
        double ax=cos(a),az=sin(a),bx=cos(b),bz=sin(b);
        dot(x+lo*ax,0,z+lo*az,c,alpha); dot(x+lo*bx,0,z+lo*bz,c,alpha);
        dot(x+hi*bx,0,z+hi*bz,c,alpha); dot(x+hi*ax,0,z+hi*az,c,alpha);
    }

    private void star(double x,double z,double r,int c) {
        for(int i=0;i<4;i++) {
            Vec3 a=axis(i).scale(r), b=axis(i+1).scale(.23*r);
            dot(x+b.x,.01,z+b.z,c,245); dot(x+a.x,.01,z+a.z,c,245);
            dot(x-b.x,.01,z-b.z,c,245); dot(x,.01,z,c,245);
        }
    }

    private void strip(Vec3 a,Vec3 b,double width,int color,int alpha) {
        line(a.x,a.z,b.x,b.z,width,color,alpha);
    }

    private void line(double x,double z,double u,double v,double width,int c,int alpha) {
        double k = width*.5/max(.0001,hypot(u-x,v-z));
        double dx = k*(z-v), dz = k*(u-x);
        dot(x-dx,.008,z-dz,c,alpha); dot(x+dx,.008,z+dz,c,alpha);
        dot(u+dx,.008,v+dz,c,alpha); dot(u-dx,.008,v-dz,c,alpha);
    }

    private void string(Vec3 start,Vec3 end,Vec3 eye,boolean stolen) {
        if (stolen) {
            int count = min(32,1+(int)(start.distanceTo(end)*1.4));
            for(int i=0;i<count;i++) ribbon(start.lerp(end,(double)i/count),start.lerp(end,(i+.54)/count),eye,.036,TEAL,208);
        } else {
            ribbon(start,end,eye,.061,DANGER,191);
            ribbon(start,end,eye,.021,PAPER,249);
        }
    }

    private void ribbon(Vec3 a,Vec3 b,Vec3 eye,double width,int c,int alpha) {
        Vec3 delta = b.subtract(a);
        if (delta.lengthSqr()<1e-6) return;
        Vec3 side = delta.cross(eye.subtract(a));
        if (side.lengthSqr()<1e-6) side = delta.cross(abs(delta.normalize().y)<.9 ? new Vec3(0,1,0) : new Vec3(1,0,0));
        Vec3 s = side.normalize().scale(width);
        for (Vec3 v : new Vec3[]{a.subtract(s),b.subtract(s),b.add(s),a.add(s)}) dot(v.x,v.y,v.z,c,alpha);
    }

    private void dot(double x,double y,double z,int rgb,int alpha) {
        out.vertex(pose.pose(),(float)x,(float)y,(float)z).color(rgb>>16&255,rgb>>8&255,rgb&255,alpha)
                .uv(.5F,.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT)
                .normal(pose.normal(),0,1,0).endVertex();
    }
}
