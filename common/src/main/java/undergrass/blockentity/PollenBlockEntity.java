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
 * 按原版 BeehiveBlockEntity 的 Bees 列表口径记录「当前在巢内」的精灵：
 * 装瓶时这份数据跟着物品走，外面的实体不收编；倒出后由方块实体读回。
 * 精灵的释放 / 归巢 AI 等实体落地后再接，这里只负责存储与搬运。
 */
public final class PollenBlockEntity extends BlockEntity {
    private static final String KEY_OCCUPANTS = "pollen_occupants";
    private static final String KEY_ENTITY_DATA = "entity_data";
    private static final String KEY_TICKS = "ticks_in_pollen";

    private final List<Occupant> occupants = new ArrayList<>();

    public PollenBlockEntity(BlockPos pos, BlockState state) {
        super(UGRegistries.POLLEN_BE.get(), pos, state);
    }

    public static final class Occupant {
        private final CompoundTag entityData;
        private int ticksInPollen;

        public Occupant(CompoundTag entityData, int ticksInPollen) {
            this.entityData = entityData;
            this.ticksInPollen = ticksInPollen;
        }

        public CompoundTag entityData() {
            return entityData;
        }

        public int ticksInPollen() {
            return ticksInPollen;
        }
    }

    public List<Occupant> occupants() {
        return occupants;
    }

    public int occupantCount() {
        return occupants.size();
    }

    public void addOccupant(CompoundTag entityData, int ticksInPollen) {
        occupants.add(new Occupant(entityData.copy(), ticksInPollen));
        setChanged();
    }

    /** 只写巢内占用数据，供存档与花粉瓶共用。 */
    public void saveTo(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Occupant occupant : occupants) {
            CompoundTag entry = new CompoundTag();
            entry.put(KEY_ENTITY_DATA, occupant.entityData());
            entry.putInt(KEY_TICKS, occupant.ticksInPollen());
            list.add(entry);
        }
        tag.put(KEY_OCCUPANTS, list);
    }

    public void loadFrom(CompoundTag tag) {
        occupants.clear();
        ListTag list = tag.getList(KEY_OCCUPANTS, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            occupants.add(new Occupant(entry.getCompound(KEY_ENTITY_DATA), entry.getInt(KEY_TICKS)));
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
