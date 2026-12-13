package undergrass;

import dev.architectury.event.events.common.InteractionEvent;
import undergrass.light.bridge.MinecraftLightBridge;
import undergrass.pollen.PollenBottling;
import undergrass.pollen.PollenPunch;
import undergrass.portal.ShrinkDoorLogic;
import undergrass.portal.bridge.PortalInteraction;
import undergrass.portal.bridge.PortalLogic;
import undergrass.registry.UGRegistries;

public final class UnderGrass {
    private UnderGrass() {
    }

    public static void init() {
        UGRegistries.init();
        MinecraftLightBridge.init();
        PortalLogic.init();
        InteractionEvent.RIGHT_CLICK_BLOCK.register(ShrinkDoorLogic::onRightClickBlock);
        InteractionEvent.RIGHT_CLICK_BLOCK.register(PortalInteraction::onRightClickBlock);
        InteractionEvent.RIGHT_CLICK_BLOCK.register(PollenBottling::onRightClickBlock);
        InteractionEvent.LEFT_CLICK_BLOCK.register(PollenPunch::onLeftClickBlock);
    }
}
