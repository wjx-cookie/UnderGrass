package undergrass.fabric.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;

import undergrass.pollen.PollenDustFx;
import undergrass.portal.client.PortalClientState;
import undergrass.portal.net.PortalSyncPayload;
import undergrass.registry.UGRegistries;

public final class ExampleModFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        // This entrypoint is suitable for setting up client-specific logic, such as rendering.
        ClientPlayNetworking.registerGlobalReceiver(PortalSyncPayload.TYPE,
                (payload, context) -> PortalClientState.accept(payload));
        ParticleFactoryRegistry.getInstance().register(
                UGRegistries.SHRINK_SPORE.get(), ShrinkSporeParticle.Provider::new);
        for (PollenDustFx.Mode mode : PollenDustFx.Mode.values()) {
            ParticleFactoryRegistry.getInstance().register(mode.type().get(),
                    sprites -> new PollenDustParticle.Provider(sprites, mode));
        }
    }
}
