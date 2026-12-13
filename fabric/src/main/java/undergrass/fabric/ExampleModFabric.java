package undergrass.fabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.world.item.CreativeModeTabs;

import undergrass.ExampleMod;
import undergrass.portal.bridge.PortalNet;
import undergrass.portal.net.PortalSyncPayload;
import undergrass.registry.UGRegistries;

public final class ExampleModFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        // This code runs as soon as Minecraft is in a mod-load-ready state.
        // However, some things (like resources) may still be uninitialized.
        // Proceed with mild caution.

        // Run our common setup.
        ExampleMod.init();

        PayloadTypeRegistry.playS2C().register(PortalSyncPayload.TYPE, PortalSyncPayload.CODEC);
        PortalNet.install(ServerPlayNetworking::send);

        // 按原版门惯例把门物品放进建筑方块标签；不提供合成配方。
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.BUILDING_BLOCKS)
                .register(entries -> {
                    entries.accept(UGRegistries.SHRINK_DOOR_ITEM.get());
                    entries.accept(UGRegistries.POLLEN_BOTTLE.get());
                    entries.accept(UGRegistries.POLLEN_SPRITE_BOTTLE.get());
                });
    }
}
