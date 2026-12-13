package undergrass.portal.bridge;

import dev.architectury.event.events.common.TickEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import undergrass.config.PortalConfig;
import undergrass.portal.PortalCulling;
import undergrass.portal.PortalEnd;
import undergrass.portal.PortalPair;
import undergrass.portal.PortalState;
import undergrass.portal.client.PortalClientState;
import undergrass.portal.net.PortalSyncPayload;
import undergrass.registry.UGRegistries;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 门的服务端玩法闭环：首次开门在另一维度生成并绑定对应门、破坏联动掉落、
 * 进入门格即传送、每 tick 对账、强加载票与门级历史快照。
 *
 * 沿用光照链路那套「只走正门 + 每 tick 对账」的思路：门消失（玩家破坏、
 * 爆炸、命令、区块卸载）统一靠对账发现，不用为每种破坏路径各写一个注入点。
 */
public final class PortalLogic {
    private static final int UPDATE_FLAGS = 3;
    private static final int TICK_INTERVAL = 5;
    private static final long PLAYER_BREAK_WINDOW_MILLIS = 5000L;

    private static final PortalState STATE = new PortalState();
    private static final Map<String, Set<Long>> FUNNELS = new HashMap<>();
    private static final Map<UUID, String> LAST_CELL = new HashMap<>();
    /** 实时层帧：只在内存里、随同步包发，不写存档；与历史帧分开。 */
    private static final Map<String, byte[]> LIVE_FRAMES = new HashMap<>();
    private static volatile BreakRecord lastPlayerBreak;
    private static int tickCounter;
    private static boolean loaded;
    private static boolean liveDirty;

    private record BreakRecord(UUID uuid, long millis, String dim, long packed) {
    }

    private PortalLogic() {
    }

    public static void init() {
        TickEvent.SERVER_POST.register(PortalLogic::onServerTick);
    }

    public static PortalState state() {
        return STATE;
    }

    /** 覆写 useWithoutItem 时调用：closed→open 的那一刻才走首次绑定。 */
    public static void onFirstOpen(ServerLevel level, BlockPos lower, ServerPlayer player) {
        PortalEnd end = endOf(level, lower);
        if (STATE.isBound(end)) {
            return;
        }
        ServerLevel target = otherLevel(level.getServer(), level.dimension());
        if (target == null) {
            return;
        }
        BlockPos spot = findSpot(target, lower);
        if (spot == null) {
            return;
        }
        Direction facing = Direction.from3DDataValue(end.facing());
        placeDoor(target, spot, facing);
        PortalEnd other = new PortalEnd(target.dimension().toString(), spot.asLong(), end.facing());
        if (STATE.bind(end, other)) {
            captureBoth(level, target, end, other);
            syncAll(level.getServer());
            PortalSave.save(level.getServer(), STATE);
        }
    }

    /** 玩家主动破坏的记录：对账时用来决定「掉在脚边」还是「散在被破坏方周围」。 */
    public static void notePlayerBreak(PlayerRef ref, Level level, BlockPos lower) {
        lastPlayerBreak = new BreakRecord(ref.uuid(), System.currentTimeMillis(),
                level.dimension().toString(), lower.asLong());
    }

    /** 避免 common 直接依赖 Player 类型的一层薄壳，由方块覆写处传入。 */
    public record PlayerRef(UUID uuid) {
        public static PlayerRef of(net.minecraft.world.entity.player.Player player) {
            return new PlayerRef(player.getUUID());
        }
    }

    /** 供跨门交互等同一维度的逻辑复用：从已确认是门的方块状态取端点。 */
    public static PortalEnd endAt(ServerLevel level, BlockPos lower) {
        BlockState state = level.getBlockState(lower);
        return new PortalEnd(level.dimension().toString(), lower.asLong(),
                state.getValue(BlockStateProperties.HORIZONTAL_FACING).get3DDataValue());
    }

    private static PortalEnd endOf(ServerLevel level, BlockPos lower) {
        return endAt(level, lower);
    }

    private static ServerLevel otherLevel(MinecraftServer server, ResourceKey<Level> here) {
        ResourceKey<Level> undergrass = ResourceKey.create(Registries.DIMENSION,
                ResourceLocation.fromNamespaceAndPath("undergrass", "undergrass"));
        ResourceKey<Level> there = here.equals(Level.OVERWORLD) ? undergrass : Level.OVERWORLD;
        return server.getLevel(there);
    }

    /** 在对面维度找一个 2 格空、脚下有实地、周围不卡墙的落点。 */
    private static BlockPos findSpot(ServerLevel level, BlockPos origin) {
        for (int ring = 0; ring <= 8; ring++) {
            for (int dx = -ring; dx <= ring; dx++) {
                for (int dz = -ring; dz <= ring; dz++) {
                    if (ring > 0 && Math.abs(dx) != ring && Math.abs(dz) != ring) {
                        continue;
                    }
                    int x = origin.getX() + dx;
                    int z = origin.getZ() + dz;
                    for (int y = Math.max(level.getMinBuildHeight() + 2, origin.getY() - 8);
                         y <= Math.min(level.getMaxBuildHeight() - 3, origin.getY() + 16); y += 2) {
                        BlockPos lower = new BlockPos(x, y, z);
                        if (isFree(level, lower) && isFree(level, lower.above())
                                && !level.getBlockState(lower.below())
                                .getCollisionShape(level, lower.below()).isEmpty()) {
                            return lower;
                        }
                    }
                }
            }
        }
        return null;
    }

    private static boolean isFree(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    private static void placeDoor(ServerLevel level, BlockPos lower, Direction facing) {
        BlockState lowerDoor = UGRegistries.SHRINK_DOOR.get().defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, facing)
                .setValue(BlockStateProperties.OPEN, false)
                .setValue(BlockStateProperties.DOOR_HINGE, DoorHingeSide.RIGHT)
                .setValue(BlockStateProperties.POWERED, false)
                .setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER);
        level.setBlock(lower.above(), lowerDoor
                .setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER), UPDATE_FLAGS);
        level.setBlock(lower, lowerDoor, UPDATE_FLAGS);
    }

    /** 每扇门贴的是「从它看过去、对面那侧」的画面，所以交叉拍。 */
    private static void captureBoth(ServerLevel a, ServerLevel b, PortalEnd endA, PortalEnd endB) {
        long now = System.currentTimeMillis();
        STATE.putSnapshot(endA, PortalSnapshot.capture(b, endB), now);
        STATE.putSnapshot(endB, PortalSnapshot.capture(a, endA), now);
    }

    private static void onServerTick(MinecraftServer server) {
        if (!loaded) {
            STATE.load(PortalSave.load(server));
            loaded = true;
            syncAll(server);
        }
        if (++tickCounter % TICK_INTERVAL != 0) {
            return;
        }
        PortalConfig config = PortalConfig.get();
        reconcile(server);
        teleportCrossers(server);
        if (config.immersive) {
            refreshFunnels(server, config);
        }
        if (tickCounter % (TICK_INTERVAL * Math.max(1, config.snapshotRefreshTicks)) == 0) {
            refreshSnapshots(server, config);
        }
        boolean dirty = STATE.consumeDirty();
        if (dirty) {
            PortalSave.save(server, STATE);
        }
        if (dirty || liveDirty) {
            syncAll(server);
            liveDirty = false;
        }
    }

    /** 绑定的两端任一消失 → 解绑、移除另一端，并按破坏者分派掉落物。 */
    private static void reconcile(MinecraftServer server) {
        for (PortalPair pair : STATE.pairs()) {
            PortalEnd a = pair.a();
            PortalEnd b = pair.b();
            ServerLevel levelA = levelOf(server, a.dim());
            ServerLevel levelB = levelOf(server, b.dim());
            if (levelA == null || levelB == null) {
                continue;
            }
            boolean aliveA = intact(levelA, a);
            boolean aliveB = intact(levelB, b);
            if (aliveA && aliveB) {
                continue;
            }
            PortalEnd broken = aliveA ? b : a;
            PortalEnd survivor = aliveA ? a : b;
            ServerLevel brokenLevel = aliveA ? levelB : levelA;
            ServerLevel survivorLevel = aliveA ? levelA : levelB;
            STATE.unbind(broken);
            LIVE_FRAMES.remove(a.key());
            LIVE_FRAMES.remove(b.key());
            liveDirty = true;
            removeDoor(survivorLevel, survivor);
            dropDoorItem(server, brokenLevel, broken);
            PortalTickets.dropLevel(broken.dim());
            PortalTickets.dropLevel(survivor.dim());
        }
    }

    private static boolean intact(ServerLevel level, PortalEnd end) {
        BlockPos lower = BlockPos.of(end.packed());
        // 未加载区块的 getBlockState 返回空气，天然视作「门不在了」。
        return level.getBlockState(lower).is(UGRegistries.SHRINK_DOOR.get())
                && level.getBlockState(lower.above()).is(UGRegistries.SHRINK_DOOR.get());
    }

    private static void removeDoor(ServerLevel level, PortalEnd end) {
        BlockPos lower = BlockPos.of(end.packed());
        level.setBlock(lower.above(), Blocks.AIR.defaultBlockState(), UPDATE_FLAGS);
        level.setBlock(lower, Blocks.AIR.defaultBlockState(), UPDATE_FLAGS);
    }

    private static void dropDoorItem(MinecraftServer server, ServerLevel level, PortalEnd broken) {
        ItemStack stack = new ItemStack(UGRegistries.SHRINK_DOOR_ITEM.get());
        BreakRecord record = lastPlayerBreak;
        boolean byPlayer = record != null
                && System.currentTimeMillis() - record.millis() < PLAYER_BREAK_WINDOW_MILLIS
                && record.dim().equals(broken.dim()) && record.packed() == broken.packed();
        if (byPlayer) {
            ServerPlayer player = server.getPlayerList().getPlayer(record.uuid());
            if (player != null && player.level() == level) {
                // 玩家脚边：以玩家当前坐标生成物品实体，不走原版破坏掉落表。
                level.addFreshEntity(new ItemEntity(level, player.getX(), player.getY(),
                        player.getZ(), stack));
                lastPlayerBreak = null;
                return;
            }
        }
        BlockPos at = BlockPos.of(broken.packed());
        double x = at.getX() + 0.5D + (level.random.nextDouble() - 0.5D) * 0.8D;
        double y = at.getY() + 0.2D;
        double z = at.getZ() + 0.5D + (level.random.nextDouble() - 0.5D) * 0.8D;
        ItemEntity item = new ItemEntity(level, x, y, z, stack);
        level.addFreshEntity(item); // 爆炸 / 命令等无玩家破坏：散在被破坏方周围
    }

    /** 玩家进入已绑定的开门门格才传送，开门本身不传。 */
    private static void teleportCrossers(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            String dim = player.level().dimension().toString();
            BlockPos pos = player.blockPosition();
            String cell = dim + "|" + pos.asLong();
            String before = LAST_CELL.put(player.getUUID(), cell);
            if (cell.equals(before)) {
                continue;
            }
            for (PortalPair pair : STATE.pairs()) {
                PortalEnd here = pair.a().dim().equals(dim) ? pair.a() : pair.b();
                if (!pair.a().dim().equals(dim) && !pair.b().dim().equals(dim)) {
                    continue;
                }
                PortalEnd there = pair.other(here);
                BlockPos lower = BlockPos.of(here.packed());
                if (pos.equals(lower) || pos.equals(lower.above())) {
                    BlockState state = player.level().getBlockState(lower);
                    if (!state.is(UGRegistries.SHRINK_DOOR.get())
                            || !state.getValue(BlockStateProperties.OPEN)) {
                        continue;
                    }
                    ServerLevel target = levelOf(server, there.dim());
                    if (target == null) {
                        continue;
                    }
                    BlockPos dest = safeArrival(target, BlockPos.of(there.packed()));
                    float yaw = switch (Direction.from3DDataValue(there.facing())) {
                        case NORTH -> 180.0F;
                        case SOUTH -> 0.0F;
                        case WEST -> 90.0F;
                        case EAST -> -90.0F;
                        default -> 0.0F;
                    };
                    player.teleportTo(target, dest.getX() + 0.5D, dest.getY(), dest.getZ() + 0.5D,
                            Set.of(), yaw, 0.0F);
                    // 穿过 A 门后看到的是 B 侧画面，这张图绑在 A 门上，
                    // 于是门中门贴的永远是「上次离开 / 穿越它时」的那一帧。
                    captureDeparture(target, here, there);
                    break;
                }
            }
        }
    }

    private static void captureDeparture(ServerLevel farSide, PortalEnd here, PortalEnd there) {
        if (!PortalConfig.get().doorInDoorSnapshots) {
            return;
        }
        STATE.putSnapshot(here, PortalSnapshot.capture(farSide, there),
                System.currentTimeMillis());
    }

    private static BlockPos safeArrival(ServerLevel level, BlockPos lower) {
        BlockPos candidate = lower;
        if (isFree(level, candidate) && isFree(level, candidate.above())) {
            return candidate;
        }
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos out = lower.relative(d);
            if (isFree(level, out) && isFree(level, out.above())) {
                return out;
            }
        }
        return lower;
    }

    private static void refreshFunnels(MinecraftServer server, PortalConfig config) {
        Map<String, Set<Long>> wanted = new HashMap<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            String dim = player.level().dimension().toString();
            for (PortalPair pair : STATE.pairs()) {
                PortalEnd end = pair.a().dim().equals(dim) ? pair.a()
                        : (pair.b().dim().equals(dim) ? pair.b() : null);
                if (end == null) {
                    continue;
                }
                BlockPos door = BlockPos.of(end.packed());
                int radius = config.viewCulling ? config.loadRadius : config.loadRadius + 2;
                Set<Long> chunks = PortalCulling.funnel(player.blockPosition().getX(),
                        player.blockPosition().getZ(), door.getX(), door.getZ(),
                        end.facing(), radius, config.halo);
                wanted.computeIfAbsent(dim, k -> new HashSet<>()).addAll(chunks);
            }
        }
        FUNNELS.clear();
        FUNNELS.putAll(wanted);
        for (ServerLevel level : server.getAllLevels()) {
            String key = level.dimension().toString();
            PortalTickets.sync(level, key, wanted.getOrDefault(key, Set.of()));
        }
    }

    /**
     * 历史帧只兜底补拍没有图的门（跨门时由 captureDeparture 覆盖）；
     * 实时层帧按低频刷新，只对附近有玩家的门采样，不标 STATE 脏、不写盘。
     */
    private static void refreshSnapshots(MinecraftServer server, PortalConfig config) {
        for (PortalPair pair : STATE.pairs()) {
            for (PortalEnd end : new PortalEnd[]{pair.a(), pair.b()}) {
                if (pair.snapshot(end).length == 0) {
                    PortalEnd far = pair.other(end);
                    ServerLevel level = levelOf(server, far.dim());
                    if (level != null) {
                        STATE.putSnapshot(end, PortalSnapshot.capture(level, far),
                                System.currentTimeMillis());
                    }
                }
                if (!config.immersive || !nearPlayer(server, end)) {
                    continue;
                }
                PortalEnd far = pair.other(end);
                ServerLevel level = levelOf(server, far.dim());
                if (level != null) {
                    LIVE_FRAMES.put(end.key(), PortalSnapshot.capture(level, far));
                    liveDirty = true;
                }
            }
        }
    }

    private static boolean nearPlayer(MinecraftServer server, PortalEnd end) {
        BlockPos at = BlockPos.of(end.packed());
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!player.level().dimension().toString().equals(end.dim())) {
                continue;
            }
            double dx = player.getX() - (at.getX() + 0.5D);
            double dz = player.getZ() - (at.getZ() + 0.5D);
            if (dx * dx + dz * dz <= 64.0D * 64.0D) {
                return true;
            }
        }
        return false;
    }

    /** 供跨门交互按绑定端点的维度 id 取 ServerLevel。 */
    public static ServerLevel levelAt(MinecraftServer server, String dim) {
        return levelOf(server, dim);
    }

    private static ServerLevel levelOf(MinecraftServer server, String dim) {
        ResourceLocation id = ResourceLocation.tryParse(dim);
        return id == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
    }

    public static PortalSyncPayload buildSync() {
        PortalConfig config = PortalConfig.get();
        List<PortalSyncPayload.PairData> pairs = new ArrayList<>();
        for (PortalPair pair : STATE.pairs()) {
            pairs.add(new PortalSyncPayload.PairData(
                    pair.a().key(), pair.snapshot(pair.a()), pair.snapshotTime(pair.a()),
                    LIVE_FRAMES.getOrDefault(pair.a().key(), new byte[0]),
                    pair.b().key(), pair.snapshot(pair.b()), pair.snapshotTime(pair.b()),
                    LIVE_FRAMES.getOrDefault(pair.b().key(), new byte[0])));
        }
        return new PortalSyncPayload(config.immersive, config.doorInDoorSnapshots,
                config.snapshotWidth, config.snapshotHeight, pairs);
    }

    public static void syncAll(MinecraftServer server) {
        PortalSyncPayload payload = buildSync();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            PortalNet.send(player, payload);
        }
    }

    /** 客户端接包后由两端入口调用，写进纯逻辑缓存。 */
    public static void accept(PortalSyncPayload payload) {
        PortalClientState.accept(payload);
    }
}
