package undergrass.light.bridge;

import dev.architectury.event.events.common.TickEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import undergrass.light.CellChange;
import undergrass.light.LightSources;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 桥接层：只碰 MC 公开 API，负责把纯逻辑的脏格走唯一正门提交，
 * 以及按玩家手持的发光物品登记移动光源（附赠的「移动光源」）。
 * 不引用任何光照引擎内部类，不改 nibble，不写同步包。
 */
public final class MinecraftLightBridge {
    /** 远处只降频、不停更：花粉精灵实体可按与最近玩家距离选 1 或此值。 */
    public static final int FAR_TICK_INTERVAL = 4;

    private record Placement(String levelKey, long packed, int level) {
    }

    private static final Map<UUID, Placement> ACTIVE = new HashMap<>();
    /** 只在服务端主线程使用，每 tick clear 复用，避免每 tick 新建集合。 */
    private static final Set<UUID> SEEN = new HashSet<>();
    /** 维度键字符串缓存：level.dimension().toString() 不必每 tick 每玩家重算。 */
    private static final Map<ResourceKey<Level>, String> KEY_CACHE = new ConcurrentHashMap<>();
    /** 关链路时只收一次；模式在启动期定死，不会运行中来回切。 */
    private static boolean drained;

    private MinecraftLightBridge() {
    }

    public static void init() {
        TickEvent.SERVER_POST.register(MinecraftLightBridge::onServerTick);
    }

    private static void onServerTick(MinecraftServer server) {
        if (!LightCompat.lightingEnabled()) {
            // 不兼容模组：整条自己的光照链路一次性收干净，并走正门发撤销包。
            if (!drained) {
                drainActive();
                commit(server, LightSources.shutdown());
                drained = true;
            }
            return;
        }
        // DELEGATED：只把「玩家手持光源」交给库，虚拟光表继续服务花粉精灵。
        if (LightCompat.movingLightActive() && LightCompat.settings().heldItemLight) {
            reconcilePlayers(server);
        } else {
            drainActive();
        }
        if (!LightSources.tick()) {
            return; // 批处理窗口未到
        }
        commit(server, LightSources.flush());
    }

    private static void commit(MinecraftServer server, Map<String, List<CellChange>> flushed) {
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
    public static void onChunkPropagate(String levelKey, ChunkPos pos) {
        LightSources.markChunkReplay(levelKey, pos.x, pos.z);
    }

    /**
     * 每 tick 比对活跃集合：只有「手持发光物品」的玩家才是光源，等级由物品决定；
     * 换物品（等级变）、换手、跨格、收起物品都会更新；不发光时撤销。静止零开销。
     */
    private static void reconcilePlayers(MinecraftServer server) {
        SEEN.clear();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            UUID uuid = player.getUUID();
            SEEN.add(uuid);
            int light = Math.min(
                    LuminousItems.heldLevel(player.getMainHandItem(), player.getOffhandItem()),
                    LightCompat.settings().heldItemLevelCap);
            if (light <= 0) {
                Placement before = ACTIVE.remove(uuid);
                if (before != null) {
                    LightSources.remove(before.levelKey(), sourceId(uuid));
                }
                continue;
            }
            String key = levelKeyOf(player.level());
            BlockPos pos = player.blockPosition();
            long packed = pos.asLong();
            Placement before = ACTIVE.get(uuid);
            if (before != null && before.level() == light && before.packed() == packed
                    && before.levelKey().equals(key)) {
                continue; // 静止：不分配 Placement，也不写 ledger
            }
            if (before != null) {
                LightSources.remove(before.levelKey(), sourceId(uuid)); // 跨维度：先撤旧 level
            }
            ACTIVE.put(uuid, new Placement(key, packed, light));
            LightSources.register(key, sourceId(uuid), packed,
                    pos.getX(), pos.getY(), pos.getZ(), light);
        }
        ACTIVE.entrySet().removeIf(entry -> {
            if (SEEN.contains(entry.getKey())) {
                return false;
            }
            LightSources.remove(entry.getValue().levelKey(), sourceId(entry.getKey()));
            return true;
        });
    }

    /** 回退时清掉手持发光物品留下的活动光源，静止时不分配任何对象。 */
    private static void drainActive() {
        if (ACTIVE.isEmpty()) {
            return;
        }
        // 遍历 entry 拿 uuid，走和 reconcilePlayers 相同的 remove 正门，
        // 不按格子撤，免得误伤同格其它源。
        ACTIVE.entrySet().removeIf(entry -> {
            LightSources.remove(entry.getValue().levelKey(), sourceId(entry.getKey()));
            return true;
        });
        SEEN.clear();
    }

    /** 远处光源降频用：interval 由实体按距离选 1（近）或 FAR_TICK_INTERVAL（远），永不为 0。 */
    public static boolean shouldTickSource(long tickCounter, int interval) {
        return tickCounter % Math.max(1, interval) == 0;
    }

    /**
     * 预留给花粉精灵的水下熄灭入口：返回当前有效等级，0 表示应调 LightSources.remove。
     * 配合 levelKeyOf / shouldTickSource 即可直接使用这套光照链路，无需改链路本身。
     */
    public static int waterSensitiveLevel(Level level, BlockPos pos, int baseLevel) {
        return LightConditions.effectiveLevel(level, pos, baseLevel,
                LightCompat.settings().waterExtinction);
    }

    public static String levelKeyOf(Level level) {
        return KEY_CACHE.computeIfAbsent(level.dimension(), ResourceKey::toString);
    }

    private static long sourceId(UUID uuid) {
        return uuid.getMostSignificantBits() ^ uuid.getLeastSignificantBits();
    }
}
