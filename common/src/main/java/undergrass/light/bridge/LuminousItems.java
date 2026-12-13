package undergrass.light.bridge;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 手持发光物品的亮度等级。口径与主流动态光模组 / 数据包一致：
 * 优先取「放置成方块时的原版亮度」，所以海泡菜、蜡烛、铜灯这类随状态
 * 变化的物品不会被写死成错的等级；表里只补两类例外——
 * 不放置方块的物品，以及默认状态不亮但手持该发光的方块物品。
 * 多个光源取最亮（光照本来不叠加）。只碰 MC 公开 API，零依赖。
 *
 * 按 Item 缓存结果：等级只由物品种类决定，不该每 tick 每玩家反查注册表、
 * 切字符串和读默认方块状态。注册表物品数量有界，缓存不会无限增长。
 */
public final class LuminousItems {
    private LuminousItems() {
    }

    /** 非 BlockItem 或默认状态不亮的方块物品，按注册表路径补等级。 */
    private static final Map<String, Integer> ITEM_LIGHT = Map.ofEntries(
            Map.entry("lava_bucket", 15),
            Map.entry("redstone_lamp", 15),
            Map.entry("respawn_anchor", 15),
            Map.entry("glow_berries", 14),
            Map.entry("nether_star", 12),
            Map.entry("blaze_rod", 10),
            Map.entry("fire_charge", 10),
            Map.entry("glowstone_dust", 8),
            Map.entry("blaze_powder", 8),
            Map.entry("glow_ink_sac", 8),
            Map.entry("spectral_arrow", 8),
            Map.entry("prismarine_crystals", 6),
            Map.entry("magma_cream", 6),
            Map.entry("eye_of_ender", 1)
    );

    private static final Map<Item, Integer> CACHE = new ConcurrentHashMap<>();

    /** 蜡烛系默认 lit=false，原版亮度为 0，但手持按点燃状态算 3。 */
    private static int candleLevel(String path) {
        if (path.equals("candle") || path.endsWith("_candle")
                || path.endsWith("_candle_cake")) {
            return 3;
        }
        return 0;
    }

    /** 0 表示不发光。 */
    public static int levelOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return 0;
        }
        Item item = stack.getItem();
        Integer cached = CACHE.get(item);
        if (cached != null) {
            return cached;
        }
        int level = compute(item);
        CACHE.put(item, level);
        return level;
    }

    private static int compute(Item item) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
        // 非方块物品例外：瓶装花粉精灵，发光 10（不照亮环境的全身自发光是另一层）
        if ("undergrass".equals(id.getNamespace())
                && "pollen_sprite_bottle".equals(id.getPath())) {
            return 10;
        }
        if ("minecraft".equals(id.getNamespace())) {
            String path = id.getPath();
            Integer special = ITEM_LIGHT.get(path);
            if (special != null) {
                return special;
            }
            int candle = candleLevel(path);
            if (candle > 0) {
                return candle;
            }
        }
        if (item instanceof BlockItem blockItem) {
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
