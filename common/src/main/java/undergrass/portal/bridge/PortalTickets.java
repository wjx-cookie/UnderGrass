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
 * 「半走时」把票升到半径 1（BLOCK_TICKING_LEVEL 32）：方块实体与计划刻能跑，
 * 实体仍不 tick。配合滞留窗口，票只在集合真正变化时才增删。
 *
 * 不用原版 PORTAL 票：那个半径 3、会推进时刻表。也不在光照线程里直接碰
 * ChunkMap，全部走 ServerChunkCache 的正门 add/removeRegionTicket。
 */
public final class PortalTickets {
    /** 300 tick 超时，与原版传送门票同级；由 sync() 每周期续期。 */
    private static final TicketType<ChunkPos> TYPE =
            TicketType.create("undergrass_portal", Comparator.comparingLong(ChunkPos::toLong), 300);

    private record Active(Set<Long> chunks, int radius) {
    }

    private static final Map<String, Active> ACTIVE = new HashMap<>();

    private PortalTickets() {
    }

    /** 只保留漏斗覆盖的区块票；差量增删，静止时零调用。 */
    public static void sync(ServerLevel level, String levelKey, Set<Long> wanted,
                            boolean halfTick) {
        int radius = halfTick ? 1 : 0;
        Active old = ACTIVE.get(levelKey);
        Set<Long> current = old == null ? Set.of() : old.chunks();
        if (old != null && old.radius() != radius) {
            // 配置切换：整批按旧半径撤干净，再按新半径加，避免撤错票。
            for (Long key : current) {
                ChunkPos pos = pos(key);
                level.getChunkSource().removeRegionTicket(TYPE, pos, old.radius(), pos);
            }
            current = Set.of();
            old = null;
        }
        if (current.equals(wanted) && old != null) {
            return;
        }
        for (Long key : current) {
            if (!wanted.contains(key)) {
                ChunkPos pos = pos(key);
                level.getChunkSource().removeRegionTicket(TYPE, pos, radius, pos);
            }
        }
        for (Long key : wanted) {
            if (!current.contains(key)) {
                ChunkPos pos = pos(key);
                level.getChunkSource().addRegionTicket(TYPE, pos, radius, pos);
            }
        }
        ACTIVE.put(levelKey, new Active(new HashSet<>(wanted), radius));
    }

    /** 维度卸载 / 解绑时把该维度所有票真的撤掉，不只是忘掉记录。 */
    public static void dropLevel(ServerLevel level, String levelKey) {
        Active old = ACTIVE.remove(levelKey);
        if (old == null) {
            return;
        }
        for (Long key : old.chunks()) {
            ChunkPos pos = pos(key);
            level.getChunkSource().removeRegionTicket(TYPE, pos, old.radius(), pos);
        }
    }

    private static ChunkPos pos(long key) {
        return new ChunkPos(PortalCulling.chunkX(key), PortalCulling.chunkZ(key));
    }
}
