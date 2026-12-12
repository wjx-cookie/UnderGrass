package undergrass.fabric.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;

import undergrass.registry.UGRegistries;

public final class ExampleModFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        // This entrypoint is suitable for setting up client-specific logic, such as rendering.
        ParticleFactoryRegistry.getInstance().register(
                UGRegistries.SHRINK_SPORE.get(), ShrinkSporeParticle.Provider::new);
        ParticleFactoryRegistry.getInstance().register(
                UGRegistries.POLLEN_DUST.get(), PollenDustParticle.Provider::new);
    }
}
