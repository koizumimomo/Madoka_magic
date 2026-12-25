package io.madoka.magic.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import io.madoka.magic.MadokaMagic;
import io.madoka.magic.entity.OvationCallerEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public final class OvationCallerRenderer extends MobRenderer<OvationCallerEntity, HumanoidModel<OvationCallerEntity>> {
    static final ResourceLocation ICONS = ResourceLocation.fromNamespaceAndPath(
            MadokaMagic.MODID,"textures/gui/ovation_fans.png");
    private static final ResourceLocation SKIN = ResourceLocation.fromNamespaceAndPath(
            MadokaMagic.MODID,"textures/entity/ovation_caller.png");
    private static final RenderType FAN = RenderType.entityCutoutNoCull(ICONS);

    public OvationCallerRenderer(EntityRendererProvider.Context context) {
        super(context,new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER)) {
            @Override
            public void setupAnim(OvationCallerEntity caller, float swing, float amount, float age, float yaw, float pitch) {
                super.setupAnim(caller,swing,amount,age,yaw,pitch);
                boolean up = caller.fan() != OvationCallerEntity.CLOSED;
                rightArm.xRot = leftArm.xRot = up ? -2.98F : -.35F;
                rightArm.zRot = up ? -.19F : -.3F;
                leftArm.zRot = -rightArm.zRot;
                head.xRot = up ? -.12F : .38F;
                hat.copyFrom(head);
            }
        },.3F);
    }

    @Override public ResourceLocation getTextureLocation(OvationCallerEntity caller) {
        return SKIN;
    }

    @Override
    public void render(OvationCallerEntity caller,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        super.render(caller,yaw,partial,pose,buffers,light);
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        var sprites = new RitualSprites(pose,buffers,camera,FAN);
        boolean up = caller.fan() != OvationCallerEntity.CLOSED;
        double bob = Math.sin((caller.tickCount+partial)*.12);
        double toward = Math.toRadians(camera.getYRot());
        double offset = up ? .08 : .35;
        sprites.drawTile(caller.fan(),6,1,Math.sin(toward)*offset,up ? 2.69+.045*bob : 1.02,
                -Math.cos(toward)*offset,up ? .72 : .57, up ? bob*.09 : .4,0xffffff,1);
    }
}
