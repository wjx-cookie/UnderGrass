package undergrass.light.bridge;

import dev.architectury.event.events.common.TickEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import undergrass.light.CellChange;
import undergrass.light.LightSources;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 桥接层：只碰 MC 公开 API，负责把纯逻辑的脏格走唯一正门提交，
 * 以及给每名玩家挂一个随身静态光源（附赠的「移动光源」）。
 * 不引用任何光照引擎内部类，不改 nibble，不写同步包。
 */
public final class MinecraftLightBridge {
    public static final int PLAYER_LIGHT_LEVEL = 12;
    /** 远处只降频、不停更：花粉精灵实体可按与最近玩家距离选 1 或此值。 */
    public static final int FAR_TICK_INTERVAL = 4;

    private record Placement(String levelKey, long packed) {
    }

    private static final Map<UUID, Placement> ACTIVE = new HashMap<>();

    private MinecraftLightBridge() {
    }

    public static void init() {
        TickEvent.SERVER_POST.register(MinecraftLightBridge::onServerTick);
    }

    private static void onServerTick(MinecraftServer server) {
        reconcilePlayers(server);
        if (!LightSources.tick()) {
            return; // 批处理窗口未到
        }
        Map<String, List<CellChange>> flushed = LightSources.flush();
        if (flushed.isEmpty()) {
            return;
        }
        Map<String, Level> levels = new HashMap<>();
        for (Level level : server.getAllLevels()) {
            levels.put(levelKeyOf(level), level);
        }
        for (Map.Entry<String, List<CellChange>> entry : flushed.entrySet()) {
            Level level = levels.get(entry.getKey());
            if (level == null) {
                continue;
            }
            for (CellChange change : entry.getValue()) {
                // 唯一正门：ThreadedLevelLightEngine 排队 → checkNode 重读发射值 → propagate → 发包
                level.getLightEngine().checkBlock(new BlockPos(change.x(), change.y(), change.z()));
            }
        }
    }

    /** 区块加载 / 光源传播：只标脏，重 check 并入同一批处理窗口，绝不在光照线程内 addTask。 */
    public static void onChunkPropagate(ChunkPos pos) {
        LightSources.markChunkReplay(pos.x, pos.z);
    }

    /** 每 tick 比对活跃集合：跨格才登记，源消失自动撤销；静止零开销。 */
    private static void reconcilePlayers(MinecraftServer server) {
        Set<UUID> seen = new HashSet<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            UUID uuid = player.getUUID();
            seen.add(uuid);
            Level level = player.level();
            String key = levelKeyOf(level);
            BlockPos pos = player.blockPosition();
            long packed = pos.asLong();
            Placement now = new Placement(key, packed);
            if (now.equals(ACTIVE.get(uuid))) {
                continue;
            }
            Placement before = ACTIVE.put(uuid, now);
            if (before != null) {
                LightSources.remove(before.levelKey(), sourceId(uuid)); // 跨维度：先撤旧 level
            }
            LightSources.register(key, sourceId(uuid), packed,
                    pos.getX(), pos.getY(), pos.getZ(), PLAYER_LIGHT_LEVEL);
        }
        Iterator<Map.Entry<UUID, Placement>> it = ACTIVE.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Placement> entry = it.next();
            if (!seen.contains(entry.getKey())) {
                LightSources.remove(entry.getValue().levelKey(), sourceId(entry.getKey()));
                it.remove();
            }
        }
    }

    /** 远处光源降频用：interval 由实体按距离选 1（近）或 FAR_TICK_INTERVAL（远），永不为 0。 */
    public static boolean shouldTickSource(long tickCounter, int interval) {
        return tickCounter % Math.max(1, interval) == 0;
    }

    public static String levelKeyOf(Level level) {
        return level.dimension().toString();
    }

    private static long sourceId(UUID uuid) {
        return uuid.getMostSignificantBits() ^ uuid.getLeastSignificantBits();
    }
}
