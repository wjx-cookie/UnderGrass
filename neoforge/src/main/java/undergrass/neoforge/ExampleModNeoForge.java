package undergrass.neoforge;

import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.network.PacketDistributor;

import undergrass.ExampleMod;
import undergrass.portal.bridge.PortalNet;

@Mod(ExampleMod.MOD_ID)
public final class ExampleModNeoForge {
    public ExampleModNeoForge() {
        // Run our common setup.
        ExampleMod.init();
        PortalNet.install((player, payload) -> PacketDistributor.sendToPlayer(player, payload));
    }
}
