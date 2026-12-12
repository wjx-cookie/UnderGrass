package undergrass.neoforge.client;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

import undergrass.ExampleMod;
import undergrass.registry.UGRegistries;

@EventBusSubscriber(modid = ExampleMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class NeoForgeParticleProviders {
    private NeoForgeParticleProviders() {
    }

    @SubscribeEvent
    public static void onRegisterParticleProviders(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(UGRegistries.SHRINK_SPORE.get(), ShrinkSporeParticle.Provider::new);
        event.registerSpriteSet(UGRegistries.POLLEN_DUST.get(), PollenDustParticle.Provider::new);
    }
}
