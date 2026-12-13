package undergrass.light.bridge;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

import java.util.Map;

/**
 * 手持发光物品的亮度等级。口径与主流动态光模组 / 数据包一致：
 * 基本取「放置成方块时的原版亮度」，不同物品等级不同；非方块物品或
 * 默认状态不亮的物品用一张小表补齐。多个光源取最亮（光照本来不叠加）。
 * 只碰 MC 公开 API，零依赖。
 */
public final class LuminousItems {
    private LuminousItems() {
    }

    /** 按注册表路径补的等级；其余交给 BlockItem 的原版发光值。 */
    private static final Map<String, Integer> ITEM_LIGHT = Map.ofEntries(
            // 15：最亮
            Map.entry("lava_bucket", 15),
            Map.entry("redstone_lamp", 15),
            Map.entry("conduit", 15),
            Map.entry("beacon", 15),
            Map.entry("respawn_anchor", 15),
            // 14
            Map.entry("glow_berries", 14),
            // 12 / 10 / 8：非方块物品与灵魂系
            Map.entry("nether_star", 12),
            Map.entry("soul_torch", 10),
            Map.entry("soul_lantern", 10),
            Map.entry("soul_campfire", 10),
            Map.entry("crying_obsidian", 10),
            Map.entry("blaze_rod", 10),
            Map.entry("fire_charge", 10),
            Map.entry("glowstone_dust", 8),
            Map.entry("blaze_powder", 8),
            Map.entry("glow_ink_sac", 8),
            Map.entry("spectral_arrow", 8),
            // 7
            Map.entry("redstone_torch", 7),
            Map.entry("glow_lichen", 7),
            Map.entry("enchanting_table", 7),
            Map.entry("ender_chest", 7),
            // 6 / 5 / 4 / 3 / 1
            Map.entry("sea_pickle", 6),
            Map.entry("sculk_catalyst", 6),
            Map.entry("prismarine_crystals", 6),
            Map.entry("magma_cream", 6),
            Map.entry("amethyst_cluster", 5),
            Map.entry("large_amethyst_bud", 4),
            Map.entry("magma_block", 3),
            Map.entry("medium_amethyst_bud", 2),
            Map.entry("brewing_stand", 1),
            Map.entry("dragon_egg", 1),
            Map.entry("brown_mushroom", 1),
            Map.entry("sculk_sensor", 1),
            Map.entry("calibrated_sculk_sensor", 1),
            Map.entry("small_amethyst_bud", 1),
            Map.entry("eye_of_ender", 1)
    );

    /** 0 表示不发光。 */
    public static int levelOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return 0;
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if ("minecraft".equals(id.getNamespace())) {
            Integer special = ITEM_LIGHT.get(id.getPath());
            if (special != null) {
                return special;
            }
        }
        if (stack.getItem() instanceof BlockItem blockItem) {
            return Math.max(0, Math.min(15,
                    blockItem.getBlock().defaultBlockState().getLightEmission()));
        }
        return 0;
    }

    /** 主手 / 副手取最亮。 */
    public static int heldLevel(ItemStack mainHand, ItemStack offhand) {
        return Math.max(levelOf(mainHand), levelOf(offhand));
    }
}
