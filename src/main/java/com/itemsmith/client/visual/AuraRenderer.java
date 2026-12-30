package com.itemsmith.client.visual;

import com.itemsmith.visual.Aura;
import com.itemsmith.visual.AuraGeometry;
import com.itemsmith.visual.AuraStorage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Draws the auras of every item on screen.
 *
 * <p>Entirely client-side, and that is the whole design. The aura rides along inside the
 * item's own data, which the client already has; nothing is sent, nothing is ticked on the
 * server, and a hundred glowing swords at an event cost the server exactly as much as a
 * hundred ordinary ones. A server-spawned particle would have been a packet per particle per
 * player.</p>
 *
 * <p>Three ceilings keep it affordable on the client too: how often it runs, how many items
 * it will look at, and how many particles it will spawn in one pass. Past those it stops,
 * because a frame rate is not something a cosmetic feature gets to spend.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class AuraRenderer {

    private AuraRenderer() {}

    /** Ticks between emissions. Particles outlive this, so the gap does not show. */
    private static final int INTERVAL = 2;

    /** How many items one pass will consider, however many are in range. */
    private static final int MAX_SOURCES = 24;

    /** How many particles one pass will spawn across every source together. */
    private static final int MAX_PARTICLES = 160;

    // The numbers below are measured, not guessed. Chain, in model units where 16 = 1 block:
    //
    //   HumanoidModel      right arm pivots at PartPose.offset(-5, 2, 0)
    //   ItemInHandLayer    translateToHand, then translate(1/16, 0.125, -0.625)
    //   item/handheld      thirdperson rotation [0, -90, 55], translation [0, 4, 0.5]
    //
    // A player model is 1.5 blocks from feet to root with the arm pivot 2 units below that,
    // so the shoulder sits at 1.5 - 2/16 = 1.375 blocks. The layer then walks 0.625 blocks
    // down the arm to the grip, which lands the item at 0.75 -- and 0.75 / 1.8 is where the
    // constant below comes from. Every earlier value here was somebody eyeballing a
    // screenshot, which is how it ended up at the chest.

    /** Sideways offset of the grip from the centre line: the arm pivot, 5/16 of a block. */
    private static final double SHOULDER = 0.3125D;

    /** How far in front of the body the grip sits. The layer's own 0.125, near enough. */
    private static final double REACH = 0.12D;

    /** Height of the grip as a share of the player: 0.75 blocks of a 1.8 model. */
    private static final double HAND_HEIGHT = 0.417D;

    /**
     * How far down the item from the grip its middle sits.
     *
     * <p>A handheld model is one block tall in item space and scaled to 0.85, so it reaches
     * roughly half a block past the grip; half of that is the middle.</p>
     */
    private static final double ITEM_HALF_LENGTH = 0.21D;
    /** Beyond this, an aura is a couple of pixels and not worth a particle. */
    private static final double RANGE = 24.0D;
    private static final double RANGE_SQUARED = RANGE * RANGE;

    private static int sources;
    private static int particles;

    /**
     * The motion given to every point of the figure being drawn.
     *
     * <p>Without it a moving player leaves their aura behind: the points are spawned where the
     * item was and then sit there, so a walk turns a halo into a wake. Inheriting the anchor's
     * velocity is what makes the figure look attached rather than merely re-drawn.</p>
     *
     * <p>Held in a field rather than threaded through nine pattern methods, all of which funnel
     * into {@link #add} anyway.</p>
     */
    private static double driftX;
    private static double driftY;
    private static double driftZ;

    /**
     * The frame a figure is drawn in.
     *
     * <p>Every pattern is written against the world axes: a halo is a ring in the horizontal
     * plane, a spiral climbs straight up. Drawn that way around a held item they surround the
     * <em>hand</em> -- correct arithmetic, wrong subject. An item is a long thing pointing
     * somewhere, so the figure has to be turned to point the same way: the pattern's vertical
     * axis is mapped onto the item's, and its ring becomes a collar around the blade rather
     * than a puddle at the fist.</p>
     *
     * <p>Applied in {@link #add}, the single point every pattern funnels through, so none of
     * the seventeen has to know about any of this.</p>
     */
    private static boolean oriented;
    private static Vec3 frameOrigin = Vec3.ZERO;
    private static Vec3 frameRight = new Vec3(1, 0, 0);
    private static Vec3 frameUp = new Vec3(0, 1, 0);
    private static Vec3 frameOut = new Vec3(0, 0, 1);

    /** Grip to tip, when nothing has measured it. Only a fallback. */
    private static final double BLADE_LENGTH = 0.55D;

    /** The length actually in use for the figure being drawn. */
    private static double bladeLength = BLADE_LENGTH;

    public static void register() {
        NeoForge.EVENT_BUS.addListener(AuraRenderer::onClientTick);
    }

    @SubscribeEvent
    private static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;

        if (level == null || minecraft.player == null || minecraft.isPaused()) return;

        long tick = level.getGameTime();
        if (tick % INTERVAL != 0) return;

        sources = 0;
        particles = 0;
        HeldItemTracker.forget(tick);
        AuraSoundPlayer.begin();

        Vec3 eye = minecraft.player.getEyePosition();

        // Players first: the local one is what the person is actually looking at, and other
        // players are few. Loose items come last, since there can be any number of them and
        // they are the ones the budget should cut.
        for (Player player : level.players()) {
            if (budgetSpent()) return;
            if (player.getEyePosition().distanceToSqr(eye) > RANGE_SQUARED) continue;

            drawHeld(level, player, tick);
            drawWorn(level, player, tick);
        }

        for (Entity entity : level.entitiesForRendering()) {
            if (budgetSpent()) return;
            if (!(entity instanceof ItemEntity item)) continue;
            if (entity.position().distanceToSqr(eye) > RANGE_SQUARED) continue;

            Aura aura = auraOf(item.getItem());
            if (aura != null && aura.dropped()) {
                draw(level, aura.at(Aura.Place.DROPPED), entity, entity.position().add(0, 0.25D, 0), tick,
                        AuraGeometry.Context.DROPPED, null);
            }
        }
    }

    private static boolean budgetSpent() {
        return sources >= MAX_SOURCES || particles >= MAX_PARTICLES;
    }

    /**
      * Held items, placed by measurement where possible.
      *
      * <p>The layer reads the item's real transform out of the render pipeline, so the figure
      * lands on the weapon whatever the animation is doing with it. The geometric estimate is
      * kept only for the frames where no measurement exists -- the player is off screen, or
      * this is the first tick after they appeared -- and it is an estimate, which is why it is
      * not what runs when a real answer is available.</p>
      */
    private static void drawHeld(ClientLevel level, Player player, long tick) {
        boolean mainHand = true;

        for (ItemStack stack : new ItemStack[]{player.getMainHandItem(), player.getOffhandItem()}) {
            Aura aura = auraOf(stack);
            if (aura == null || !aura.held()) {
                mainHand = false;
                continue;
            }

            HeldItemTracker measured = HeldItemTracker.of(player.getUUID(), mainHand, tick);

            if (measured != null) {
                bladeLength = measured.length();
                draw(level, aura.at(Aura.Place.HELD), player, measured.origin(), tick,
                        AuraGeometry.Context.HELD, measured.axis());
            } else {
                Vec3 axis = itemAxis(player, stack);
                bladeLength = BLADE_LENGTH;
                draw(level, aura.at(Aura.Place.HELD), player, itemCentre(player, stack, axis), tick,
                        AuraGeometry.Context.HELD, axis);
            }

            mainHand = false;
            if (budgetSpent()) return;
        }
    }

    private static void drawWorn(ClientLevel level, Player player, long tick) {
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.getType() != EquipmentSlot.Type.HUMANOID_ARMOR) continue;

            Aura aura = auraOf(player.getItemBySlot(slot));
            if (aura == null || !aura.worn()) continue;

            draw(level, aura.at(Aura.Place.WORN), player, player.position().add(0, player.getBbHeight() / 2.0D, 0),
                    tick, AuraGeometry.Context.WORN, null);
            if (budgetSpent()) return;
        }
    }

    /**
      * Where the held item actually is.
      *
      * <p>Out at arm's length, on the main-hand side, not against the chest. Half a block of
      * difference decides whether the effect reads as belonging to the weapon or as a halo
      * around the person carrying it.</p>
      */
    private static Vec3 handPoint(Player player) {
        // The BODY's rotation, not the entity's. getYRot() on a player is where they are
        // looking, and the arms do not follow the head: using it made the effect swing around
        // the player every time they glanced sideways while the sword stayed put.
        double yaw = Math.toRadians(player.yBodyRot);

        // Forward is (-sin, cos). The player's right is NOT that turned the way it first
        // looks: at yaw 0 the player faces south, and their right hand points west, which is
        // negative X. So right is (-cos, -sin) -- the opposite of the obvious guess, and
        // getting it backwards puts every effect on the empty hand.
        double forwardX = -Math.sin(yaw);
        double forwardZ = Math.cos(yaw);
        double rightX = -Math.cos(yaw);
        double rightZ = -Math.sin(yaw);

        double side = player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT
                ? SHOULDER : -SHOULDER;

        // Down at the hand, barely in front of the body. The humanoid arm pivots at the
        // shoulder and hangs; the item is at the far end of it, about level with the belt --
        // not out at chest height, which is where the shoulder is.
        return new Vec3(
                player.getX() + forwardX * REACH + rightX * side,
                player.getY() + player.getBbHeight() * HAND_HEIGHT,
                player.getZ() + forwardZ * REACH + rightZ * side);
    }

    /**
     * Which way a held item lies.
     *
     * <p>The arm hangs, but the item does not hang with it. Vanilla's third-person transform
     * for a tool or weapon rotates it in the fist so the blade points up and away, at roughly
     * a right angle to the forearm -- which is why assuming it followed the arm put the whole
     * figure down the wearer's leg.</p>
     *
     * <p>Anything else -- a block, a potion, a piece of paper -- is held flat in the fist with
     * no direction worth speaking of, so it gets the forearm's own line instead.</p>
     */
    private static Vec3 itemAxis(Player player, ItemStack stack) {
        double yaw = Math.toRadians(player.yBodyRot);
        double forwardX = -Math.sin(yaw);
        double forwardZ = Math.cos(yaw);

        // Also measured. A generated item model lies in its own XY plane with the blade along
        // the (1,1,0) diagonal; handheld's [0, -90, 55] turns that to very nearly straight down
        // the arm -- about ten degrees off, not the forty-five a screenshot suggests. The arm
        // hangs when idle, so the blade does too, and the lean here is that small offset rather
        // than the guess it replaced.
        //
        // A flat item -- generated's own [0, 0, 0] -- has no blade to speak of and simply sits
        // in the fist, so it gets even less.
        double lean = brandished(stack) ? 0.22D : 0.10D;
        return new Vec3(forwardX * lean, -0.97D, forwardZ * lean).normalize();
    }

    /** Whether the item is one the game turns blade-up in the hand. */
    private static boolean brandished(ItemStack stack) {
        var item = stack.getItem();
        return item instanceof net.minecraft.world.item.TieredItem
                || item instanceof net.minecraft.world.item.TridentItem
                || item instanceof net.minecraft.world.item.BowItem
                || item instanceof net.minecraft.world.item.CrossbowItem
                || item instanceof net.minecraft.world.item.FishingRodItem;
    }

    /** The middle of the item: down its own axis from the grip, not the grip itself. */
    private static Vec3 itemCentre(Player player, ItemStack stack, Vec3 axis) {
        double reach = brandished(stack) ? ITEM_HALF_LENGTH : ITEM_HALF_LENGTH * 0.4D;
        return handPoint(player).add(axis.scale(reach));
    }

    /** Builds an orthonormal frame whose vertical axis is {@code axis}. Null resets it. */
    private static void orient(Vec3 axis, Vec3 centre) {
        if (axis == null) {
            oriented = false;
            return;
        }

        // Any vector not parallel to the axis will do to start from; the cross products take
        // care of the rest. Near-vertical axes need a different seed or the cross degenerates.
        Vec3 seed = Math.abs(axis.y) > 0.95D ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);

        frameUp = axis;
        frameRight = seed.cross(axis).normalize();
        frameOut = axis.cross(frameRight).normalize();
        frameOrigin = centre;
        oriented = true;
    }

    private static Aura auraOf(ItemStack stack) {
        // The cheap gate first: almost every stack in range was never touched by the editor,
        // and this rejects those without copying a tag.
        if (!AuraStorage.mayHaveAura(stack)) return null;
        return AuraStorage.read(stack);
    }

    // -- patterns ------------------------------------------------------------

    private static void draw(ClientLevel level, Aura aura, Entity anchor, Vec3 at, long tick,
                            AuraGeometry.Context where, Vec3 axis) {
        orient(null, Vec3.ZERO);
        ParticleOptions options = AuraParticles.resolve(aura);
        if (options == null) return;

        sources++;

        // Sound rides on the same pass and the same budget: a source close enough to be drawn
        // is a source close enough to be heard, and nothing else needs to be scanned.
        AuraSoundPlayer.play(level, aura, at, tick);

        // A figure about the person is drawn at their size whatever the context.
        AuraGeometry.Context context = aura.pattern().holderAnchored()
                ? AuraGeometry.Context.WORN : where;

        Vec3 point = aura.pattern().holderAnchored()
                ? anchor.position()
                : at;

        // A pattern about the person is already drawn the right way up; only a figure
        // wrapping an item has to be turned to lie along it.
        if (axis != null && !aura.pattern().holderAnchored()) orient(axis, point);

        // Horizontal only. A player standing on the ground still carries a small downward
        // velocity every tick, and inheriting it rained the whole figure off the item -- the
        // aura followed the walk, which is wanted, and also the fall, which is not.
        // A figure wrapping an item is sized against the item. The scale below is only for
        // the fallback path and for dropped stacks; a measured one already knows how long the
        // thing it wraps is.
        Vec3 motion = anchor.getDeltaMovement();
        driftX = motion.x;
        driftY = 0.0D;
        driftZ = motion.z;

        // Holder-anchored figures are written facing forward along -z, so they have to be
        // turned to face wherever the wearer is; the item-anchored ones are turned onto the
        // item instead, which orient() has already set up.
        double facing = aura.pattern().holderAnchored()
                ? Math.toRadians(anchor instanceof Player wearer ? wearer.yBodyRot : anchor.getYRot())
                : 0.0D;

        boolean moving = anchor.getDeltaMovement().lengthSqr() > 0.0015D;
        final Vec3 centre = point;

        AuraGeometry.emit(aura, context, tick, moving, bladeLength, level.random,
                (dx, dy, dz, mx, my, mz) -> {
            double x = dx;
            double z = dz;

            if (facing != 0.0D) {
                x = dx * Math.cos(facing) - dz * Math.sin(facing);
                z = dx * Math.sin(facing) + dz * Math.cos(facing);
            }
            add(level, options, centre.x + x, centre.y + dy, centre.z + z, mx, my, mz);
        });
    }

    private static void add(ClientLevel level, ParticleOptions options,
                            double x, double y, double z, double dx, double dy, double dz) {
        if (particles >= MAX_PARTICLES) return;

        particles++;

        if (oriented) {
            // Only the rotation is left here: the figure arrives already sized, stretched
            // and dealt out, because those are properties of the figure and not of drawing it.
            double ox = x - frameOrigin.x;
            double oy = y - frameOrigin.y;
            double oz = z - frameOrigin.z;

            x = frameOrigin.x + frameRight.x * ox + frameUp.x * oy + frameOut.x * oz;
            y = frameOrigin.y + frameRight.y * ox + frameUp.y * oy + frameOut.y * oz;
            z = frameOrigin.z + frameRight.z * ox + frameUp.z * oy + frameOut.z * oz;
        }

        level.addParticle(options, x, y, z, dx + driftX, dy + driftY, dz + driftZ);
    }
}
