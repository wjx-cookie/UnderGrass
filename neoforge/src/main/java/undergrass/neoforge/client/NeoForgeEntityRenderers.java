package undergrass.neoforge.client;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import undergrass.ExampleMod;
import undergrass.pollen.client.PollenSpriteModel;
import undergrass.pollen.client.PollenSpriteRenderer;
import undergrass.registry.UGRegistries;

/** NeoForge 侧只负责注册；模型、贴图与渲染层都在 common。 */
@EventBusSubscriber(modid = ExampleMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class NeoForgeEntityRenderers {
    private NeoForgeEntityRenderers() {
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(UGRegistries.POLLEN_SPRITE.get(), PollenSpriteRenderer::new);
    }

    @SubscribeEvent
    public static void onRegisterLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(PollenSpriteModel.LAYER, PollenSpriteModel::createBodyLayer);
    }
}
