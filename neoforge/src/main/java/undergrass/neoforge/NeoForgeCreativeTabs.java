package undergrass.neoforge;

import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;

import undergrass.ExampleMod;
import undergrass.registry.UGRegistries;

@EventBusSubscriber(modid = ExampleMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class NeoForgeCreativeTabs {
    private NeoForgeCreativeTabs() {
    }

    @SubscribeEvent
    public static void onBuildCreativeTabContents(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.BUILDING_BLOCKS) {
            event.accept(UGRegistries.SHRINK_DOOR_ITEM.get());
            event.accept(UGRegistries.POLLEN_BOTTLE.get());
            event.accept(UGRegistries.POLLEN_SPRITE_BOTTLE.get());
        }
    }
}
