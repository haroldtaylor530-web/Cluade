package com.harold.corpsedecay.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.RandomSource;
import net.minecraft.core.particles.SimpleParticleType;

/** A fly zig-zagging over a rotting body. */
public class FlyParticle extends SingleQuadParticle {
    private final double homeX, homeY, homeZ;

    protected FlyParticle(ClientLevel level, double x, double y, double z, TextureAtlasSprite sprite) {
        super(level, x, y, z, sprite);
        this.homeX = x;
        this.homeY = y;
        this.homeZ = z;
        this.lifetime = 50 + random.nextInt(60);
        this.quadSize = 0.035F + random.nextFloat() * 0.015F;
        this.gravity = 0F;
        this.hasPhysics = false;
        this.xd = (random.nextDouble() - 0.5) * 0.1;
        this.yd = (random.nextDouble() - 0.5) * 0.04;
        this.zd = (random.nextDouble() - 0.5) * 0.1;
    }

    @Override
    public void tick() {
        xo = x;
        yo = y;
        zo = z;
        if (age++ >= lifetime) {
            remove();
            return;
        }
        // darting about, always pulled back towards the body
        xd = xd * 0.8 + (random.nextDouble() - 0.5) * 0.06 + (homeX - x) * 0.04;
        yd = yd * 0.8 + (random.nextDouble() - 0.5) * 0.03 + (homeY - y) * 0.05;
        zd = zd * 0.8 + (random.nextDouble() - 0.5) * 0.06 + (homeZ - z) * 0.04;
        move(xd, yd, zd);
    }

    @Override
    public SingleQuadParticle.Layer getLayer() {
        return SingleQuadParticle.Layer.OPAQUE;
    }

    public static class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;

        public Provider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double dx, double dy, double dz,
                                       RandomSource random) {
            return new FlyParticle(level, x, y, z, sprites.get(random));
        }
    }
}
