package io.madoka.magic.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.madoka.magic.MadokaMagic;
import io.madoka.magic.entity.BarrierPropEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/** 结界共用近景道具渲染器：按 variant 解析模型与贴图。 */
public final class BarrierPropRenderer extends GeoEntityRenderer<BarrierPropEntity> {
    private static final ResourceLocation ANIMATION = ResourceLocation.fromNamespaceAndPath(
            MadokaMagic.MODID, "animations/barrier_prop.animation.json");

    public BarrierPropRenderer(EntityRendererProvider.Context context) {
        super(context, new GeoModel<>() {
            @Override
            public ResourceLocation getModelResource(BarrierPropEntity prop) {
                return ResourceLocation.fromNamespaceAndPath(
                        MadokaMagic.MODID, "geo/" + prop.getVariant() + ".geo.json");
            }

            @Override
            public ResourceLocation getTextureResource(BarrierPropEntity prop) {
                String texture = switch (prop.getVariant()) {
                    case "king_rib", "abyss_bell" -> "tide_sentinel";
                    case "caldera_drum", "caldera_standard" -> "caldera_maw";
                    case "tea_pawn", "tea_chalice" -> "tea_pour";
                    default -> prop.getVariant();
                };
                return ResourceLocation.fromNamespaceAndPath(
                        MadokaMagic.MODID, "textures/entity/" + texture + ".png");
            }

            @Override
            public ResourceLocation getAnimationResource(BarrierPropEntity prop) {
                return ANIMATION;
            }
        });
        shadowRadius = 0.0F;
    }

    @Override
    protected int getBlockLightLevel(BarrierPropEntity prop, BlockPos pos) {
        int floor = switch (prop.getVariant()) {
            case "buried_eclipse" -> 15;
            case "caldera_drum", "caldera_standard", "caldera_maw" -> 12;
            case "tea_pour", "tea_chalice", "tea_pawn" -> 13;
            case "tide_sentinel", "king_rib", "abyss_bell", "signpost" -> 9;
            default -> 3;
        };
        return Math.max(floor, super.getBlockLightLevel(prop, pos));
    }

    /** 静态装饰不是 LivingEntity，默认的身体偏航为零；遗址摆件使用建造时记录的朝向。 */
    @Override
    protected void applyRotations(BarrierPropEntity prop, PoseStack poseStack, float age, float yaw, float partialTick) {
        switch (prop.getVariant()) {
            case "king_rib", "buried_eclipse", "tide_sentinel", "abyss_bell",
                    "caldera_drum", "caldera_standard", "caldera_maw",
                    "tea_pour", "tea_chalice", "tea_pawn" ->
                    poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - prop.getYRot()));
            default -> super.applyRotations(prop, poseStack, age, yaw, partialTick);
        }
    }

    /** 在偏航之后叠加俯仰角：倾斜宴会桌等需要歪着放的道具。 */
    @Override
    public void render(BarrierPropEntity prop, float yaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffers, int light) {
        if (prop.getPitch() == 0.0F) {
            super.render(prop, yaw, partialTick, poseStack, buffers, light);
            return;
        }
        poseStack.pushPose();
        poseStack.mulPose(Axis.XP.rotationDegrees(prop.getPitch()));
        super.render(prop, yaw, partialTick, poseStack, buffers, light);
        poseStack.popPose();
    }
}
