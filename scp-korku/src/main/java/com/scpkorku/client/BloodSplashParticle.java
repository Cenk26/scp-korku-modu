package com.scpkorku.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;

/** Kanlı yağmurun yere çarpıp sıçrayan damlası. */
public class BloodSplashParticle extends TextureSheetParticle {
    private BloodSplashParticle(ClientLevel level, double x, double y, double z, double xd, double yd, double zd) {
        super(level, x, y, z, 0.0, 0.0, 0.0);
        this.xd = this.xd * 0.3 + xd * 0.3;
        this.yd = Math.random() * 0.2 + 0.1 + yd * 0.3;
        this.zd = this.zd * 0.3 + zd * 0.3;
        setSize(0.01F, 0.01F);
        gravity = 1.5F;
        lifetime = (int) (8.0 / (Math.random() * 0.8 + 0.2));
        quadSize *= 0.6F;
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_OPAQUE;
    }

    @Override
    public void tick() {
        super.tick();
        if (onGround && Math.random() < 0.5) remove();
    }

    public record Provider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double xd, double yd, double zd) {
            BloodSplashParticle p = new BloodSplashParticle(level, x, y, z, xd, yd, zd);
            p.pickSprite(sprites);
            return p;
        }
    }
}
