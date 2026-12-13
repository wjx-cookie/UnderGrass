package undergrass.portal.bridge;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

import java.util.function.BiConsumer;

/** 两端入口各注入一次自己的发包实现；common 不引用任何加载器网络类。 */
public final class PortalNet {
    private static volatile BiConsumer<ServerPlayer, CustomPacketPayload> SENDER;

    private PortalNet() {
    }

    public static void install(BiConsumer<ServerPlayer, CustomPacketPayload> sender) {
        SENDER = sender;
    }

    public static void send(ServerPlayer player, CustomPacketPayload payload) {
        BiConsumer<ServerPlayer, CustomPacketPayload> sender = SENDER;
        if (sender != null) {
            sender.accept(player, payload);
        }
    }
}
