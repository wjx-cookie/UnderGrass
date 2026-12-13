package undergrass.neoforge.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import undergrass.ExampleMod;
import undergrass.portal.client.PortalRenderer;

/** NeoForge 侧只负责把世界渲染事件转给 common 的门面渲染器。 */
@EventBusSubscriber(modid = ExampleMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class PortalRenderHook {
    private PortalRenderHook() {
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        MultiBufferSource.BufferSource buffers = client.renderBuffers().bufferSource();
        var camera = event.getCamera();
        PortalRenderer.render(client, event.getPoseStack(), buffers,
                new PortalRenderer.CameraView(camera.getPosition(),
                        camera.getYRot(), camera.getXRot()), event.getFrustum());
        buffers.endBatch();
    }
}
