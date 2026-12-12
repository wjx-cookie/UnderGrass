package undergrass.block;

import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockSetType;

/**
 * 缩小之门的方块。这一版就是一扇普通门：可手动开关、不传送。
 * 贴图先用原版橡木门占位，之后替换 assets/undergrass/textures/block/shrink_door_*.png 即可。
 */
public final class ShrinkDoorBlock extends DoorBlock {
    public ShrinkDoorBlock(BlockBehaviour.Properties properties, BlockSetType type) {
        super(properties, type);
    }
}
