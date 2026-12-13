package undergrass.neoforge.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.RandomSource;

/** 花粉尘埃：鹅黄半透明细点，几乎悬浮、缓慢横漂与下落。 */
public final class PollenDustParticle extends TextureSheetParticle {
    private PollenDustParticle(ClientLevel level, double x, double y, double z,
                               double xSpeed, double ySpeed, double zSpeed, SpriteSet sprites) {
        super(level, x, y, z, xSpeed, ySpeed, zSpeed);
        RandomSource random = level.random;
        this.lifetime = 60 + random.nextInt(60);
        this.gravity = 0.002F;
        this.quadSize = 0.055F + random.nextFloat() * 0.03F;
        this.xd = (random.nextDouble() - 0.5D) * 0.015D;
        this.yd = -0.004D - random.nextDouble() * 0.006D;
        this.zd = (random.nextDouble() - 0.5D) * 0.015D;
        this.pickSprite(sprites);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    public static final class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;

        public Provider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level,
                                       double x, double y, double z,
                                       double xSpeed, double ySpeed, double zSpeed) {
            return new PollenDustParticle(level, x, y, z, xSpeed, ySpeed, zSpeed, this.sprites);
        }
    }
}
