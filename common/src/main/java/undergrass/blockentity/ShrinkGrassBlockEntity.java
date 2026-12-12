package undergrass.blockentity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import undergrass.config.DoorRules;
import undergrass.registry.UGRegistries;

/**
 * 按"这一株草"绑定：下半格坐标即身份，计数与最后点击时间随区块存档落盘。
 */
public final class ShrinkGrassBlockEntity extends BlockEntity {
    private static final String KEY_CLICKS = "Clicks";
    private static final String KEY_LAST_CLICK = "LastClickMillis";

    private int clicks;
    private long lastClickMillis;

    public ShrinkGrassBlockEntity(BlockPos pos, BlockState state) {
        super(UGRegistries.SHRINK_GRASS_BE.get(), pos, state);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt(KEY_CLICKS, this.clicks);
        tag.putLong(KEY_LAST_CLICK, this.lastClickMillis);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.clicks = tag.getInt(KEY_CLICKS);
        this.lastClickMillis = tag.getLong(KEY_LAST_CLICK);
    }

    public int getClicks() {
        return this.clicks;
    }

    /** 记一次有效点击，并把衰减计时重新起算。 */
    public void noteClick() {
        this.clicks++;
        this.lastClickMillis = System.currentTimeMillis();
        this.setChanged();
    }

    /**
     * 按真实时间一次性补算离线期间的衰减：每满 5 分钟 -1，减到 0 为止，
     * 并把基准往前推相应格数（保留余数），实现"重新起算"。
     */
    public boolean advanceDecay() {
        if (this.clicks <= 0 || this.lastClickMillis <= 0) {
            return false;
        }
        long steps = (System.currentTimeMillis() - this.lastClickMillis) / DoorRules.DECAY_PERIOD_MILLIS;
        if (steps <= 0) {
            return false;
        }
        int before = this.clicks;
        this.clicks = (int) Math.max(0L, this.clicks - steps);
        this.lastClickMillis = this.clicks == 0 ? 0L : this.lastClickMillis + steps * DoorRules.DECAY_PERIOD_MILLIS;
        this.setChanged();
        return this.clicks != before;
    }

    public void tick(Level level, BlockPos pos, BlockState state) {
        if (level.isClientSide) {
            return;
        }
        // 在方块实体 tick 内不直接改方块，交给计划 tick 执行，避免遍历中移除。
        if (this.advanceDecay() && this.clicks == 0) {
            level.scheduleTick(pos, state.getBlock(), 1);
        }
    }
}
