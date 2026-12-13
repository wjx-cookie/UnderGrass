package undergrass.neoforge;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import undergrass.ExampleMod;
import undergrass.portal.client.PortalClientState;
import undergrass.portal.net.PortalSyncPayload;

/** NeoForge 侧只负责注册通道与接包；数据本身在 common，两个加载器共用一份。 */
@EventBusSubscriber(modid = ExampleMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class PortalNetwork {
    private PortalNetwork() {
    }

    @SubscribeEvent
    public static void register(final RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(PortalSyncPayload.TYPE, PortalSyncPayload.CODEC,
                (payload, context) -> PortalClientState.accept(payload));
    }
}
