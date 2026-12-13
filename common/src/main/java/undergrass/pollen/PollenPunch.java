package undergrass.pollen;

import dev.architectury.event.EventResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import undergrass.blockentity.PollenBlockEntity;
import undergrass.entity.PollenSprite;
import undergrass.entity.SpriteReputation;
import undergrass.registry.UGRegistries;

import java.util.List;

/**
 * 空手左键花粉方块＝破坏巢：不算常规破坏、不掉落。
 * 巢内精灵被放出后围原址、伴 BREAK 尘埃，在**原位同朝向**变出一个**空巢**；
 * 空巢（本来就没有精灵）左键才直接消失。装瓶是另一条路，不算破坏扣声誉、
 * 把精灵全带走，所以自然不触发重放。
 */
public final class PollenPunch {
    private PollenPunch() {
    }

    public static EventResult onLeftClickBlock(Player player, InteractionHand hand,
                                               BlockPos pos, Direction face) {
        if (hand != InteractionHand.MAIN_HAND) {
            return EventResult.pass();
        }
        Level level = player.level();
        if (level.isClientSide) {
            return EventResult.pass();
        }
        ItemStack stack = player.getItemInHand(hand);
        if (!stack.isEmpty() || !level.getBlockState(pos).is(UGRegistries.POLLEN.get())) {
            return EventResult.pass();
        }

        SpriteReputation.brokeNest(player);
        List<Entity> released = List.of();
        if (level.getBlockEntity(pos) instanceof PollenBlockEntity pollen) {
            released = PollenRelease.releaseAll(level, pos, pollen);
        }
        PollenDustFx.burst(level, pos, PollenDustFx.Mode.BREAK);

        if (released.isEmpty()) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        } else {
            // 精灵围原址：把它们的新巢坐标指向这里，随后低频归巢/入住逻辑自然收编
            for (Entity entity : released) {
                if (entity instanceof PollenSprite sprite) {
                    sprite.setNest(pos.immutable());
                }
            }
            // 原位新空巢；花粉方块无水平 facing，朝向不变
            level.setBlock(pos, UGRegistries.POLLEN.get().defaultBlockState(), 3);
        }
        return EventResult.interruptTrue();
    }
}
