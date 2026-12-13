package undergrass.mixin;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.BlockLightEngine;
import net.minecraft.world.level.lighting.BlockLightSectionStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import undergrass.light.LightSources;
import undergrass.light.bridge.MinecraftLightBridge;

/**
 * 只改一处：BlockLightEngine 读发射值那一步，RETURN 处返回 max(原值, 表值)。
 * 之后的传播、写 DataLayer、发 light_update 包全交给原版引擎。
 * Level 身份由构造时的 LightChunkGetter.getLevel() 捕获，避免碰父类私有字段。
 */
@Mixin(BlockLightEngine.class)
public abstract class BlockLightEngineMixin implements LevelKeyDuck {
    private volatile String undergrass$levelKey;

    @Override
    public String undergrass$levelKey() {
        return undergrass$levelKey;
    }

    @Inject(method = "<init>(Lnet/minecraft/world/level/chunk/LightChunkGetter;)V",
            at = @At("TAIL"), require = 0)
    private void undergrass$captureKey(LightChunkGetter getter, CallbackInfo ci) {
        if (getter.getLevel() instanceof Level level) {
            undergrass$levelKey = MinecraftLightBridge.levelKeyOf(level);
        }
    }

    @Inject(method = "<init>(Lnet/minecraft/world/level/chunk/LightChunkGetter;"
            + "Lnet/minecraft/world/level/lighting/BlockLightSectionStorage;)V",
            at = @At("TAIL"), require = 0)
    private void undergrass$captureKeyWithStorage(LightChunkGetter getter,
                                                   BlockLightSectionStorage storage,
                                                   CallbackInfo ci) {
        if (getter.getLevel() instanceof Level level) {
            undergrass$levelKey = MinecraftLightBridge.levelKeyOf(level);
        }
    }

    @Inject(method = "getEmission(JLnet/minecraft/world/level/block/state/BlockState;)I",
            at = @At("RETURN"), cancellable = true)
    private void undergrass$maxEmission(long packed, BlockState state,
                                        CallbackInfoReturnable<Integer> cir) {
        String key = undergrass$levelKey;
        if (key == null) {
            return;
        }
        int virtual = LightSources.levelAt(key, packed);
        if (virtual > cir.getReturnValueI()) {
            cir.setReturnValue(virtual);
        }
    }
}
