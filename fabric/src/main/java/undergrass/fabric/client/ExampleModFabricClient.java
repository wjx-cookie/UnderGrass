package undergrass.fabric.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.MultiBufferSource;
import com.mojang.blaze3d.vertex.PoseStack;

import undergrass.pollen.PollenDustFx;
import undergrass.pollen.client.PollenSpriteModel;
import undergrass.pollen.client.PollenSpriteRenderer;
import undergrass.portal.client.PortalClientState;
import undergrass.portal.client.PortalRenderer;
import undergrass.portal.net.PortalSyncPayload;
import undergrass.registry.UGRegistries;

public final class ExampleModFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        // This entrypoint is suitable for setting up client-specific logic, such as rendering.
        EntityModelLayerRegistry.registerModelLayer(PollenSpriteModel.LAYER,
                PollenSpriteModel::createBodyLayer);
        EntityRendererRegistry.register(UGRegistries.POLLEN_SPRITE.get(),
                PollenSpriteRenderer::new);
        ClientPlayNetworking.registerGlobalReceiver(PortalSyncPayload.TYPE,
                (payload, context) -> PortalClientState.accept(payload));
        WorldRenderEvents.AFTER_ENTITIES.register(context -> {
            PoseStack pose = context.matrixStack();
            MultiBufferSource buffers = context.consumers();
            Frustum frustum = context.frustum();
            if (pose == null || buffers == null) {
                return;
            }
            var camera = context.camera();
            PortalRenderer.render(Minecraft.getInstance(), pose, buffers,
                    new PortalRenderer.CameraView(camera.getPosition(),
                            camera.getYRot(), camera.getXRot()), frustum);
        });
        ParticleFactoryRegistry.getInstance().register(
                UGRegistries.SHRINK_SPORE.get(), ShrinkSporeParticle.Provider::new);
        for (PollenDustFx.Mode mode : PollenDustFx.Mode.values()) {
            ParticleFactoryRegistry.getInstance().register(mode.type().get(),
                    sprites -> new PollenDustParticle.Provider(sprites, mode));
        }
    }
}
