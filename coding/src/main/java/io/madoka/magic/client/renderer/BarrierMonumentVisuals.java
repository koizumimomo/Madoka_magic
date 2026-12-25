package io.madoka.magic.client.renderer;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.logging.LogUtils;
import io.madoka.magic.MadokaMagic;
import io.madoka.magic.entity.BarrierPropEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Fixed world-facing paper scenery, drawn behind terrain without loading its distant destination chunks. */
@Mod.EventBusSubscriber(modid=MadokaMagic.MODID,value=Dist.CLIENT)
public final class BarrierMonumentVisuals {
    private static final ResourceLocation CONFIG=ResourceLocation.fromNamespaceAndPath(MadokaMagic.MODID,"visuals/barrier_monuments.json");
    private static volatile Map<String,Group> groups=Map.of();
    private record Piece(ResourceLocation texture,double x,double y,double z,double width,double height,double yaw,double opacity) {}
    private record Group(ResourceLocation dimension,double radius,int fog,List<Piece> pieces) {}

    private BarrierMonumentVisuals() {}

    public static void reload(ResourceManager resources) {
        try(var reader=resources.openAsReader(CONFIG)) {
            var loaded=new HashMap<String,Group>();
            for(var entry:GsonHelper.parse(reader).entrySet()) {
                var json=entry.getValue().getAsJsonObject();
                var dimension=new ResourceLocation(GsonHelper.getAsString(json,"dimension"));
                double radius=value(json,"view_radius",32,224);
                String fog=GsonHelper.getAsString(json,"fog_color");
                if(!fog.matches("#[0-9a-fA-F]{6}"))throw new IllegalArgumentException("Invalid monument fog color");
                var pieces=new ArrayList<Piece>();
                for(var element:GsonHelper.getAsJsonArray(json,"pieces")) {
                    var p=element.getAsJsonObject();
                    var texture=new ResourceLocation(GsonHelper.getAsString(p,"texture"));
                    if(!texture.getPath().startsWith("textures/")||!texture.getPath().endsWith(".png")
                            ||resources.getResource(texture).isEmpty())throw new IllegalArgumentException("Missing monument texture "+texture);
                    pieces.add(new Piece(texture,value(p,"x",-220,220),value(p,"y",-64,192),value(p,"z",-220,220),
                            value(p,"width",1,128),value(p,"height",1,160),value(p,"yaw",-360,360),value(p,"opacity",0,1)));
                }
                if(pieces.isEmpty()||pieces.size()>4)throw new IllegalArgumentException("Use one to four monument pieces per group");
                loaded.put(entry.getKey(),new Group(dimension,radius,Integer.parseInt(fog.substring(1),16),List.copyOf(pieces)));
            }
            groups=Map.copyOf(loaded);
        } catch(Exception error) {
            LogUtils.getLogger().error("Could not load barrier monuments; keeping last valid configuration",error);
        }
    }

    private static double value(com.google.gson.JsonObject json,String name,double min,double max) {
        double value=GsonHelper.getAsDouble(json,name);
        if(!Double.isFinite(value)||value<min||value>max)throw new IllegalArgumentException("Invalid monument "+name);
        return value;
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void render(RenderLevelStageEvent event) {
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_SKY||groups.isEmpty())return;
        var client=Minecraft.getInstance();var camera=event.getCamera();
        if(client.level==null||camera.getFluidInCamera()!=FogType.NONE
                ||camera.getEntity() instanceof LivingEntity viewer
                &&(viewer.hasEffect(MobEffects.BLINDNESS)||viewer.hasEffect(MobEffects.DARKNESS)))return;
        var eye=camera.getPosition();
        RenderSystem.depthMask(false);RenderSystem.disableDepthTest();RenderSystem.disableCull();
        RenderSystem.enableBlend();RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        try {
            for(var entity:client.level.entitiesForRendering()) {
                if(!(entity instanceof BarrierPropEntity marker))continue;
                var group=groups.get(marker.getVariant());
                if(group==null||!client.level.dimension().location().equals(group.dimension()))continue;
                double distance=Math.sqrt(eye.distanceToSqr(marker.position()));
                if(distance>=group.radius())continue;
                double groupAlpha=1-smooth(group.radius()-24,group.radius(),distance);
                for(var piece:group.pieces())draw(event.getPoseStack().last().pose(),eye,marker.position(),piece,group.fog(),groupAlpha,client.gameRenderer.getDepthFar());
            }
        } finally {
            RenderSystem.disableBlend();RenderSystem.enableCull();RenderSystem.enableDepthTest();RenderSystem.depthMask(true);
        }
    }

    private static void draw(Matrix4f matrix,Vec3 eye,Vec3 origin,Piece p,int fog,double groupAlpha,float farPlane) {
        Vec3 center=origin.add(p.x(),p.y()+p.height()/2,p.z()).subtract(eye);
        double distance=center.length();
        double alpha=p.opacity()*groupAlpha*smooth(22,42,distance);
        if(alpha<=.01)return;
        // Keep the sky cutout inside the projection's far plane; its angular size and world parallax stay unchanged.
        double farthest=distance+Math.hypot(p.width(),p.height())/2;
        double scale=Math.min(1,Math.max(16,farPlane*.72)/farthest);
        double radians=Math.toRadians(p.yaw()),rx=Math.cos(radians)*p.width()/2,rz=Math.sin(radians)*p.width()/2;
        float mist=(float)(.12+.38*smooth(75,240,distance));
        int r=(int)Mth.lerp(mist,255,(fog>>16)&255),g=(int)Mth.lerp(mist,255,(fog>>8)&255),b=(int)Mth.lerp(mist,255,fog&255);
        RenderSystem.setShaderTexture(0,p.texture());
        var buffer=Tesselator.getInstance().getBuilder();buffer.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
        vertex(buffer,matrix,center.x-rx,center.y-p.height()/2,center.z-rz,scale,0,1,r,g,b,alpha);
        vertex(buffer,matrix,center.x+rx,center.y-p.height()/2,center.z+rz,scale,1,1,r,g,b,alpha);
        vertex(buffer,matrix,center.x+rx,center.y+p.height()/2,center.z+rz,scale,1,0,r,g,b,alpha);
        vertex(buffer,matrix,center.x-rx,center.y+p.height()/2,center.z-rz,scale,0,0,r,g,b,alpha);
        BufferUploader.drawWithShader(buffer.end());
    }

    private static double smooth(double low,double high,double value) {
        double t=Mth.clamp((value-low)/(high-low),0,1);return t*t*(3-2*t);
    }

    private static void vertex(BufferBuilder buffer,Matrix4f matrix,double x,double y,double z,double scale,
                               float u,float v,int r,int g,int b,double alpha) {
        buffer.vertex(matrix,(float)(x*scale),(float)(y*scale),(float)(z*scale)).uv(u,v).color(r,g,b,(int)(255*alpha)).endVertex();
    }
}
