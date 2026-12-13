package undergrass.pollen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import undergrass.entity.PollenSprite;

/**
 * 全体精灵的「全身自发光」：末影人眼睛式「看上去亮」，不照亮环境、
 * 不进光照表、纯材质渲染层。入水后**降一档**（切到调暗的贴图），
 * 和已驯服专属的「水下环境光熄灭」是两套独立的东西。
 */
public final class PollenSpriteEmissiveLayer extends RenderLayer<PollenSprite, PollenSpriteModel> {
    private static final ResourceLocation GLOW =
            ResourceLocation.fromNamespaceAndPath("undergrass",
                    "textures/entity/pollen_sprite_emissive.png");
    private static final ResourceLocation GLOW_DIM =
            ResourceLocation.fromNamespaceAndPath("undergrass",
                    "textures/entity/pollen_sprite_emissive_dim.png");

    public PollenSpriteEmissiveLayer(RenderLayerParent<PollenSprite, PollenSpriteModel> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffer, int packedLight,
                       PollenSprite entity, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        boolean inWater = entity.level().getFluidState(entity.blockPosition()).is(FluidTags.WATER);
        ResourceLocation texture = inWater ? GLOW_DIM : GLOW;
        // fullbright 光贴图坐标：不写 light packet、不进 checkBlock，只是这一层看着亮
        getParentModel().renderToBuffer(pose,
                buffer.getBuffer(RenderType.entityCutoutNoCull(texture)),
                15728640, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
    }
}
