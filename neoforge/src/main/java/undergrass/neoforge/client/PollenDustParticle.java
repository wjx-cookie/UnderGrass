package undergrass.neoforge.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.RandomSource;
import undergrass.pollen.PollenDustFx;

/** 花粉尘埃：运动参数按 PollenDustFx.Mode（破坏/装走/放下/踩跳）逐场合取。 */
public final class PollenDustParticle extends TextureSheetParticle {
    private final PollenDustFx.Mode mode;
    private final double phase;
    private final float baseSize;

    private PollenDustParticle(ClientLevel level, double x, double y, double z,
                               double xSpeed, double ySpeed, double zSpeed,
                               SpriteSet sprites, PollenDustFx.Mode mode) {
        super(level, x, y, z, xSpeed, ySpeed, zSpeed);
        RandomSource random = level.random;
        this.mode = mode;
        this.lifetime = mode.lifetime + random.nextInt(mode.lifetime / 2);
        this.gravity = mode.gravity;
        this.baseSize = 0.055F + random.nextFloat() * 0.03F;
        this.quadSize = this.baseSize;
        this.phase = random.nextDouble() * Math.PI * 2D;
        // 自带随机 + 叠加 sendParticles 给的速度；lift 可为负（倒出时向下沉降）
        this.xd = (random.nextDouble() - 0.5D) * 0.02D + xSpeed * 0.5D;
        this.yd = mode.lift + random.nextDouble() * 0.008D + ySpeed * 0.3D;
        this.zd = (random.nextDouble() - 0.5D) * 0.02D + zSpeed * 0.5D;
        this.pickSprite(sprites);
    }

    @Override
    public void tick() {
        super.tick();
        // 低频气流摆动 + 阻尼，越漂越慢；横漂强度按场合
        this.xd += Math.sin(this.age * 0.08D + this.phase) * this.mode.drift;
        this.zd += Math.cos(this.age * 0.07D + this.phase) * this.mode.drift;
        this.xd *= 0.99D;
        this.zd *= 0.99D;
        this.yd -= 0.0001D;
        float t = (float) this.age / (float) this.lifetime;
        if (t > this.mode.shrinkStart) {
            this.quadSize = this.baseSize
                    * (1.0F - 0.75F * (t - this.mode.shrinkStart) / (1.0F - this.mode.shrinkStart));
        }
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    public static final class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;
        private final PollenDustFx.Mode mode;

        public Provider(SpriteSet sprites, PollenDustFx.Mode mode) {
            this.sprites = sprites;
            this.mode = mode;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level,
                                       double x, double y, double z,
                                       double xSpeed, double ySpeed, double zSpeed) {
            return new PollenDustParticle(level, x, y, z, xSpeed, ySpeed, zSpeed,
                    this.sprites, this.mode);
        }
    }
}
