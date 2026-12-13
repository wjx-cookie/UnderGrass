package undergrass.mixin;

import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import undergrass.light.bridge.MinecraftLightBridge;

/**
 * 区块加载 / 光源传播的排队入口：只把表内格标脏，重 check 并入同一批处理窗口。
 * 不打 BlockLightEngine.propagateLightSources（那在光照线程内，尾部再调 checkBlock 会 addTask 重入）。
 */
@Mixin(ThreadedLevelLightEngine.class)
public abstract class ThreadedLevelLightEngineMixin {
    @Inject(method = "propagateLightSources(Lnet/minecraft/world/level/ChunkPos;)V",
            at = @At("HEAD"), require = 0)
    private void undergrass$replayChunk(ChunkPos pos, CallbackInfo ci) {
        MinecraftLightBridge.onChunkPropagate(pos);
    }
}
