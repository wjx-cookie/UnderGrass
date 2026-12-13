package undergrass.item;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import undergrass.entity.PollenSprite;

/**
 * 瓶装花粉精灵：只有驯服的精灵才能直接装瓶，成为发光物品（手持光表例外档 10）。
 * 与「连巢一起装」的 pollen_bottle 是两条并存的路。右键方块可把精灵放回来，
 * 保持驯服态，并退回一个玻璃瓶。
 */
public final class PollenSpriteBottleItem extends Item {
    public PollenSpriteBottleItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(level instanceof ServerLevel server)) {
            return InteractionResult.PASS;
        }
        BlockPos pos = context.getClickedPos().relative(context.getClickedFace());
        Player player = context.getPlayer();
        ItemStack stack = context.getItemInHand();
        PollenSprite.spawnAt(server, Vec3.atCenterOf(pos), true, false, null);
        if (player != null) {
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
            ItemStack bottle = new ItemStack(Items.GLASS_BOTTLE);
            if (stack.isEmpty()) {
                player.setItemInHand(context.getHand(), bottle);
            } else if (!player.getInventory().add(bottle)) {
                player.drop(bottle, false);
            }
        }
        return InteractionResult.SUCCESS;
    }
}
