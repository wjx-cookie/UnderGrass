package undergrass.pollen.client;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import undergrass.entity.PollenSprite;

/** 贴图走自己的路径，不引用原版悦灵资源。 */
public final class PollenSpriteRenderer extends MobRenderer<PollenSprite, PollenSpriteModel> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            "undergrass", "textures/entity/pollen_sprite.png");

    public PollenSpriteRenderer(EntityRendererProvider.Context context) {
        super(context, new PollenSpriteModel(context.bakeLayer(PollenSpriteModel.LAYER)), 0.3F);
        addLayer(new PollenSpriteEmissiveLayer(this));
    }

    @Override
    public ResourceLocation getTextureLocation(PollenSprite entity) {
        return TEXTURE;
    }
}
