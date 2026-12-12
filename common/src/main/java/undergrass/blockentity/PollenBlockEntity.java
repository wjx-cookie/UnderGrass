package undergrass.blockentity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import undergrass.registry.UGRegistries;

import java.util.ArrayList;
import java.util.List;

/**
 * 严格照原版 BeehiveBlockEntity 的 Bees 列表口径：键名 Bees，每条为
 * entity_data / ticks_in_hive / min_ticks_in_hive。装瓶时这份数据随物品走，
 * 外面的实体不收编；倒出后由方块实体读回。精灵的释放 / 归巢 AI 等实体
 * 落地后再接，这里只负责存储与搬运。
 */
public final class PollenBlockEntity extends BlockEntity {
    private static final String KEY_BEES = "Bees";
    private static final String KEY_ENTITY_DATA = "entity_data";
    private static final String KEY_TICKS_IN_HIVE = "ticks_in_hive";
    private static final String KEY_MIN_TICKS_IN_HIVE = "min_ticks_in_hive";

    private final List<Occupant> occupants = new ArrayList<>();

    public PollenBlockEntity(BlockPos pos, BlockState state) {
        super(UGRegistries.POLLEN_BE.get(), pos, state);
    }

    /** 对应原版 BeehiveBlockEntity.BeeData 的三字段。 */
    public static final class Occupant {
        private final CompoundTag entityData;
        private int ticksInHive;
        private final int minTicksInHive;

        public Occupant(CompoundTag entityData, int ticksInHive, int minTicksInHive) {
            this.entityData = entityData;
            this.ticksInHive = ticksInHive;
            this.minTicksInHive = minTicksInHive;
        }

        public CompoundTag entityData() {
            return entityData;
        }

        public int ticksInHive() {
            return ticksInHive;
        }

        public int minTicksInHive() {
            return minTicksInHive;
        }

        public void setTicksInHive(int ticks) {
            this.ticksInHive = ticks;
        }
    }

    public List<Occupant> occupants() {
        return occupants;
    }

    public int occupantCount() {
        return occupants.size();
    }

    public void addOccupant(CompoundTag entityData, int ticksInHive, int minTicksInHive) {
        occupants.add(new Occupant(entityData.copy(), ticksInHive, minTicksInHive));
        setChanged();
    }

    /** 只写 Bees 列表，供存档与花粉瓶的 BLOCK_ENTITY_DATA 共用。 */
    public void saveTo(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Occupant occupant : occupants) {
            CompoundTag entry = new CompoundTag();
            entry.put(KEY_ENTITY_DATA, occupant.entityData());
            entry.putInt(KEY_TICKS_IN_HIVE, occupant.ticksInHive());
            entry.putInt(KEY_MIN_TICKS_IN_HIVE, occupant.minTicksInHive());
            list.add(entry);
        }
        tag.put(KEY_BEES, list);
    }

    public void loadFrom(CompoundTag tag) {
        occupants.clear();
        ListTag list = tag.getList(KEY_BEES, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            occupants.add(new Occupant(entry.getCompound(KEY_ENTITY_DATA),
                    entry.getInt(KEY_TICKS_IN_HIVE), entry.getInt(KEY_MIN_TICKS_IN_HIVE)));
        }
        setChanged();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        saveTo(tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        loadFrom(tag);
    }
}
