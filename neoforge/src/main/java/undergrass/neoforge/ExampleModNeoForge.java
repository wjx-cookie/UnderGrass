package undergrass.neoforge;

import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.neoforge.network.PacketDistributor;

import undergrass.ExampleMod;
import undergrass.neoforge.client.NeoForgeConfigHook;
import undergrass.portal.bridge.PortalNet;

@Mod(ExampleMod.MOD_ID)
public final class ExampleModNeoForge {
    public ExampleModNeoForge(ModContainer container) {
        // Run our common setup.
        ExampleMod.init();
        PortalNet.install((player, payload) -> PacketDistributor.sendToPlayer(player, payload));
        if (FMLLoader.getDist().isClient()) {
            NeoForgeConfigHook.register(container);
        }
    }
}
