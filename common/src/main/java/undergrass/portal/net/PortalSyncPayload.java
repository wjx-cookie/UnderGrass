package undergrass.portal.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * 服务端 → 客户端的门同步包：配置开关值 + 所有绑定对 + 每扇门各自的
 * 「上次拍的图」。客户端只靠这一份数据决定门中门贴什么，不自己读存档。
 *
 * 手写编解码而不是拼复合 codec：字段顺序固定，任意平台只调 decode/encode，
 * 单人内存连接那种「不调用编解码、只调 handler」的路径也不会丢数据。
 */
public record PortalSyncPayload(boolean immersive, boolean doorInDoorSnapshots,
                                int width, int height, List<PairData> pairs)
        implements CustomPacketPayload {

    public static final ResourceLocation ID =
            ResourceLocation.fromNamespaceAndPath("undergrass", "portal_sync");
    public static final CustomPacketPayload.Type<PortalSyncPayload> TYPE =
            new CustomPacketPayload.Type<>(ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, PortalSyncPayload> CODEC =
            StreamCodec.of((buf, value) -> value.write(buf), PortalSyncPayload::read);

    /**
     * aSnapshot/bSnapshot 是「上次离开 / 穿越时拍的图」（门中门用，随存档落盘）；
     * aLive/bLive 是低频刷新的实时层帧（只在内存里，随包发，不落盘）。
     */
    public record PairData(String aKey, byte[] aSnapshot, long aTime, byte[] aLive,
                           String bKey, byte[] bSnapshot, long bTime, byte[] bLive) {
    }

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void write(RegistryFriendlyByteBuf buf) {
        buf.writeBoolean(immersive);
        buf.writeBoolean(doorInDoorSnapshots);
        buf.writeVarInt(width);
        buf.writeVarInt(height);
        buf.writeVarInt(pairs.size());
        for (PairData pair : pairs) {
            buf.writeUtf(pair.aKey());
            buf.writeByteArray(pair.aSnapshot());
            buf.writeLong(pair.aTime());
            buf.writeByteArray(pair.aLive());
            buf.writeUtf(pair.bKey());
            buf.writeByteArray(pair.bSnapshot());
            buf.writeLong(pair.bTime());
            buf.writeByteArray(pair.bLive());
        }
    }

    public static PortalSyncPayload read(RegistryFriendlyByteBuf buf) {
        boolean immersive = buf.readBoolean();
        boolean snapshots = buf.readBoolean();
        int width = buf.readVarInt();
        int height = buf.readVarInt();
        int count = Math.min(buf.readVarInt(), 1024);
        List<PairData> pairs = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            String aKey = buf.readUtf();
            byte[] aSnapshot = buf.readByteArray();
            long aTime = buf.readLong();
            byte[] aLive = buf.readByteArray();
            String bKey = buf.readUtf();
            byte[] bSnapshot = buf.readByteArray();
            long bTime = buf.readLong();
            byte[] bLive = buf.readByteArray();
            pairs.add(new PairData(aKey, aSnapshot, aTime, aLive,
                    bKey, bSnapshot, bTime, bLive));
        }
        return new PortalSyncPayload(immersive, snapshots, width, height, List.copyOf(pairs));
    }
}
