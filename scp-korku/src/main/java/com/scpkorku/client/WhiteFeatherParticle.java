package com.scpkorku.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;

/** Havada sağa sola salınarak inen beyaz tüy; yere değince biraz durup kaybolur. */
public class WhiteFeatherParticle extends TextureSheetParticle {
    private final float phase = random.nextFloat() * Mth.TWO_PI, swing = 0.02F + random.nextFloat() * 0.02F;

    WhiteFeatherParticle(ClientLevel level, double x, double y, double z, double xd, double yd, double zd) {
        super(level, x, y, z, xd, yd, zd);
        this.xd = xd;
        this.yd = yd;
        this.zd = zd;
        gravity = 0;
        friction = 0.93F;
        lifetime = 150 + random.nextInt(120);
        quadSize = 0.11F + random.nextFloat() * 0.09F;
        roll = oRoll = random.nextFloat() * Mth.TWO_PI;
        float k = 0.92F + random.nextFloat() * 0.08F;
        setColor(k, k, k * 0.98F);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    @Override
    public void tick() {
        oRoll = roll;
        if (!onGround) {
            float s = age * 0.09F + phase;
            xd += Mth.cos(s) * swing * 0.25;
            zd += Mth.sin(s * 0.8F) * swing * 0.25;
            yd = Math.max(yd - 0.004, -0.045);
            roll += Mth.cos(s) * 0.05F;
        }
        super.tick();
        if (onGround) xd = zd = 0;
        alpha = Mth.clamp((lifetime - age) / 24.0F, 0, 1);
    }

    public record Provider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double xd, double yd, double zd) {
            WhiteFeatherParticle p = new WhiteFeatherParticle(level, x, y, z, xd, yd, zd);
            p.pickSprite(sprites);
            return p;
        }
    }
}
