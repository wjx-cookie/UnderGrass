package undergrass.entity;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.entity.player.Player;
import undergrass.config.SpriteSettings;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 玩家级声誉：破坏巢 / 伤害精灵扣分、缓慢恢复，随玩家存档持久化。
 * 用 SavedData 挂在服务端 overworld 上，重启不清零（问卷口径）。
 */
public final class SpriteReputation extends SavedData {
    private static final String KEY = "undergrass_sprite_reputation";
    private static final String TAG_VALUES = "values";
    private static final String TAG_TICKS = "ticks";
    private static final SavedData.Factory<SpriteReputation> FACTORY =
            new SavedData.Factory<>(SpriteReputation::new, SpriteReputation::load, null);

    private final Map<UUID, Integer> values = new HashMap<>();
    private int ticks;

    private SpriteReputation() {
    }

    public static SpriteReputation get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY, KEY);
    }

    public static SpriteReputation load(CompoundTag tag, HolderLookup.Provider registries) {
        SpriteReputation data = new SpriteReputation();
        CompoundTag values = tag.getCompound(TAG_VALUES);
        for (String key : values.getAllKeys()) {
            try {
                data.values.put(UUID.fromString(key), values.getInt(key));
            } catch (IllegalArgumentException ignored) {
                // 坏条目跳过
            }
        }
        data.ticks = tag.getInt(TAG_TICKS);
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag values = new CompoundTag();
        for (Map.Entry<UUID, Integer> entry : this.values.entrySet()) {
            values.putInt(entry.getKey().toString(), entry.getValue());
        }
        tag.put(TAG_VALUES, values);
        tag.putInt(TAG_TICKS, ticks);
        return tag;
    }

    public int value(UUID uuid) {
        return values.getOrDefault(uuid, 0);
    }

    public boolean tooLow(UUID uuid) {
        return value(uuid) <= SpriteSettings.get().reputationThreshold;
    }

    public void penalize(UUID uuid, int amount) {
        if (amount == 0) {
            return;
        }
        values.merge(uuid, amount, Integer::sum);
        setDirty();
    }

    /** 缓慢恢复：每 reputation_recovery_ticks 往 0 方向 +1。 */
    public void tick() {
        if (values.isEmpty()) {
            return;
        }
        if (++ticks < SpriteSettings.get().reputationRecoveryTicks) {
            return;
        }
        ticks = 0;
        boolean changed = false;
        for (Map.Entry<UUID, Integer> entry : values.entrySet()) {
            int v = entry.getValue();
            if (v < 0) {
                entry.setValue(v + 1);
                changed = true;
            } else if (v > 0) {
                entry.setValue(v - 1);
                changed = true;
            }
        }
        if (changed) {
            setDirty();
        }
    }

    public static void onServerTick(MinecraftServer server) {
        get(server.overworld()).tick();
    }

    /** 玩家攻击精灵 / 玩家倒水淹死精灵，都算「伤害精灵」。 */
    public static void hurt(Player player) {
        if (player != null && player.level() instanceof ServerLevel server) {
            get(server).penalize(player.getUUID(), SpriteSettings.get().reputationHurtSprite);
        }
    }

    public static void brokeNest(Player player) {
        if (player != null && player.level() instanceof ServerLevel server) {
            get(server).penalize(player.getUUID(), SpriteSettings.get().reputationBreakNest);
        }
    }
}
