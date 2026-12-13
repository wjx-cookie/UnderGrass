package undergrass;

import dev.architectury.event.events.common.InteractionEvent;
import dev.architectury.event.events.common.TickEvent;
import undergrass.config.SpriteSettings;
import undergrass.entity.SpriteReputation;
import undergrass.light.bridge.LightCompat;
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
        LightCompat.init(); // 模组列表已就绪，先定光照回退状态再挂任何 tick / mixin 消费者
        SpriteSettings.reload();
        UGRegistries.init();
        MinecraftLightBridge.init();
        TickEvent.SERVER_POST.register(SpriteReputation::onServerTick);
        PortalLogic.init();
        InteractionEvent.RIGHT_CLICK_BLOCK.register(ShrinkDoorLogic::onRightClickBlock);
        InteractionEvent.RIGHT_CLICK_BLOCK.register(PortalInteraction::onRightClickBlock);
        InteractionEvent.RIGHT_CLICK_BLOCK.register(PollenBottling::onRightClickBlock);
        InteractionEvent.LEFT_CLICK_BLOCK.register(PollenPunch::onLeftClickBlock);
    }
}
