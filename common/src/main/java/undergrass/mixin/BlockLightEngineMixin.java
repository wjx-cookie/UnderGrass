package undergrass.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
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
 *
 * Level 身份由构造时的 LightChunkGetter.getLevel() 捕获，不碰父类私有字段；
 * 且只认 ServerLevel —— 单人游戏里客户端与服务端共用一个 JVM，若客户端
 * BlockLightEngine 也读这张表，会与服务端发来的 light_update 包抢同一份数据。
 * 客户端应完全依赖服务端同步包。
 */
@Mixin(BlockLightEngine.class)
public abstract class BlockLightEngineMixin implements LevelKeyDuck {
    private volatile String undergrass$levelKey;

    @Override
    public String undergrass$levelKey() {
        return undergrass$levelKey;
    }

    @Inject(method = "<init>(Lnet/minecraft/world/level/chunk/LightChunkGetter;)V",
            at = @At("TAIL"))
    private void undergrass$captureKey(LightChunkGetter getter, CallbackInfo ci) {
        undergrass$capture(getter);
    }

    @Inject(method = "<init>(Lnet/minecraft/world/level/chunk/LightChunkGetter;"
            + "Lnet/minecraft/world/level/lighting/BlockLightSectionStorage;)V",
            at = @At("TAIL"))
    private void undergrass$captureKeyWithStorage(LightChunkGetter getter,
                                                   BlockLightSectionStorage storage,
                                                   CallbackInfo ci) {
        undergrass$capture(getter);
    }

    private void undergrass$capture(LightChunkGetter getter) {
        if (getter.getLevel() instanceof ServerLevel level) {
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

    /**
     * 区块光源传播：只把该 Level 的表内格标脏，重 check 并入同一批处理窗口。
     * 这里绝不调 checkBlock —— 本方法跑在光照线程，尾部再 addTask 会重入。
     */
    @Inject(method = "propagateLightSources(Lnet/minecraft/world/level/ChunkPos;)V",
            at = @At("HEAD"))
    private void undergrass$replayChunk(ChunkPos pos, CallbackInfo ci) {
        String key = undergrass$levelKey;
        if (key != null) {
            MinecraftLightBridge.onChunkPropagate(key, pos);
        }
    }
}
