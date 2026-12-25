package io.madoka.magic.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import io.madoka.magic.entity.SilverGirlEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

public final class SilverGirlRenderer extends GeoEntityRenderer<SilverGirlEntity> {
    private static ResourceLocation resource(String path){return ResourceLocation.fromNamespaceAndPath("madoka_magic",path);}
    public SilverGirlRenderer(EntityRendererProvider.Context context) {
        super(context,new GeoModel<>() {
            @Override public ResourceLocation getModelResource(SilverGirlEntity girl){return resource("geo/silver_girl.geo.json");}
            @Override public ResourceLocation getTextureResource(SilverGirlEntity girl){return resource("textures/entity/silver_girl.png");}
            @Override public ResourceLocation getAnimationResource(SilverGirlEntity girl){return resource("animations/silver_girl.animation.json");}
        });
        shadowRadius=0.3F;
    }
    @Override public void render(SilverGirlEntity girl,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        super.render(girl,yaw,partial,pose,buffers,light);
        DenialFormRenderer.render(girl,partial,pose,buffers);
    }
}
