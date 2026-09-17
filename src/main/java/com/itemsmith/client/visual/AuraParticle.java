package com.itemsmith.client.visual;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.core.particles.ColorParticleOption;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * How our sprites behave once spawned.
 *
 * <p>The sprite alone was never going to be enough. What makes vanilla particles read as
 * vanilla is not their shapes but their behaviour: a flat quad at a fixed size, alpha-blended
 * over the world, holding still until it disappears. Three changes undo that, and none of
 * them is about the texture.</p>
 *
 * <p><b>They glow.</b> Drawn additively instead of blended, so overlapping points brighten
 * each other and the figure has a hot core. This is the single largest difference, and the
 * reason a dozen of these look like an enchantment rather than like dust.</p>
 *
 * <p><b>They breathe.</b> Size swells on appearance and collapses at the end rather than
 * staying constant, so a pattern pulses even when its points are stationary.</p>
 *
 * <p><b>They turn.</b> Each point carries its own spin, which is what stops a ring of
 * identical sprites from looking stamped.</p>
 */
@OnlyIn(Dist.CLIENT)
public class AuraParticle extends TextureSheetParticle {

    /**
     * Additive, depth-tested but not depth-writing.
     *
     * <p>Writing depth would make each point occlude the ones behind it, which is exactly the
     * flat, cut-out look worth avoiding: a glow has to accumulate through itself.</p>
     */
    public static final ParticleRenderType GLOW = new ParticleRenderType() {
        @Override
        public BufferBuilder begin(Tesselator tesselator, TextureManager textures) {
            RenderSystem.depthMask(false);
            RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_PARTICLES);
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA,
                    GlStateManager.DestFactor.ONE);

            return tesselator.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
        }

        @Override
        public String toString() {
            return "ITEMSMITH_GLOW";
        }
    };

    private final float baseSize;
    private final float spin;

    protected AuraParticle(ClientLevel level, double x, double y, double z,
                           double dx, double dy, double dz,
                           ColorParticleOption options, SpriteSet sprites) {
        super(level, x, y, z, 0, 0, 0);

        this.xd = dx;
        this.yd = dy;
        this.zd = dz;

        this.rCol = options.getRed();
        this.gCol = options.getGreen();
        this.bCol = options.getBlue();
        this.alpha = options.getAlpha();

        // Small. These are points making up a figure, and a figure whose points are each
        // the size of a fist is a blob.
        this.baseSize = 0.07F + this.random.nextFloat() * 0.035F;
        this.quadSize = 0.0F;
        this.lifetime = 16 + this.random.nextInt(10);

        // Each point turns at its own rate and in its own direction. Identical sprites all
        // facing the same way is what makes a ring look printed rather than alive.
        this.spin = (this.random.nextFloat() - 0.5F) * 0.35F;
        this.roll = this.random.nextFloat() * (float) Math.PI * 2;
        this.oRoll = this.roll;

        // Almost no drift and no fall: the pattern placed this point deliberately, and a
        // particle that wanders undoes the figure it was part of.
        this.friction = 0.99F;
        this.gravity = 0.0F;
        this.hasPhysics = false;

        this.pickSprite(sprites);
    }

    @Override
    public void tick() {
        super.tick();

        float life = (float) this.age / this.lifetime;

        // In fast, out slow. A symmetrical curve reads as a blink; this reads as a spark
        // catching and then dying down.
        float swell = life < 0.25F ? life / 0.25F : 1.0F - (life - 0.25F) / 0.75F;
        this.quadSize = this.baseSize * swell;

        this.alpha = swell * swell;

        this.oRoll = this.roll;
        this.roll += this.spin;
    }

    /**
     * Lit by nothing but itself.
     *
     * <p>World lighting is the last thing that gives a particle away as ordinary: vanilla
     * smoke goes dark in a cave, because it is smoke. A glyph burning on a weapon should not,
     * and an effect that only reads in daylight is an effect nobody sees at an evening
     * event.</p>
     */
    @Override
    protected int getLightColor(float partialTick) {
        return 0xF000F0;
    }

    @Override
    public ParticleRenderType getRenderType() {
        return GLOW;
    }

    /** Registered once per type; the sprite set is whatever that type's json listed. */
    @OnlyIn(Dist.CLIENT)
    public record Provider(SpriteSet sprites) implements ParticleProvider<ColorParticleOption> {

        @Override
        public Particle createParticle(ColorParticleOption options, ClientLevel level,
                                       double x, double y, double z,
                                       double dx, double dy, double dz) {
            return new AuraParticle(level, x, y, z, dx, dy, dz, options, sprites);
        }
    }
}
