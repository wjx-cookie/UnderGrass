package undergrass.portal.bridge;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import undergrass.portal.PortalCulling;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * 对面那片区域「只加载、不走时刻表」：逐区块打半径 0 的票，
 * 原版 ChunkMap 给半径 0 的票落在 FULL_CHUNK_LEVEL(33)，方块实体与实体都
 * 不 tick —— 怪不动、草不长、天不黑，但光照和区块数据齐全。
 *
 * 不用原版 PORTAL 票：那个半径 3、会推进时刻表。也不在光照线程里直接碰
 * ChunkMap，全部走 ServerChunkCache 的正门 add/removeRegionTicket。
 */
public final class PortalTickets {
    /** 300 tick 超时，与原版传送门票同级；由 sync() 每周期续期。 */
    private static final TicketType<ChunkPos> TYPE =
            TicketType.create("undergrass_portal", Comparator.comparingLong(ChunkPos::toLong), 300);

    private static final Map<String, Set<Long>> ACTIVE = new HashMap<>();

    private PortalTickets() {
    }

    /** 只保留漏斗覆盖的区块票；差量增删，静止时零调用。 */
    public static void sync(ServerLevel level, String levelKey, Set<Long> wanted) {
        Set<Long> current = ACTIVE.computeIfAbsent(levelKey, k -> new HashSet<>());
        if (current.equals(wanted)) {
            return;
        }
        for (Long key : current) {
            if (!wanted.contains(key)) {
                ChunkPos pos = new ChunkPos(PortalCulling.chunkX(key), PortalCulling.chunkZ(key));
                level.getChunkSource().removeRegionTicket(TYPE, pos, 0, pos);
            }
        }
        for (Long key : wanted) {
            if (!current.contains(key)) {
                ChunkPos pos = new ChunkPos(PortalCulling.chunkX(key), PortalCulling.chunkZ(key));
                level.getChunkSource().addRegionTicket(TYPE, pos, 0, pos);
            }
        }
        ACTIVE.put(levelKey, new HashSet<>(wanted));
    }

    /** 维度卸载 / 解绑时撤掉该维度所有票。 */
    public static void dropLevel(String levelKey) {
        ACTIVE.remove(levelKey);
    }
}
