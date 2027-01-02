package com.itemsmith.ability;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Runs one ability: rolls it, pays for it, resolves its shape, applies its actions.
 *
 * <p>This class is the whole reason the grammar is worth having. Nineteen hard-coded effects
 * needed nineteen handlers; a trigger, a shape and a catalogue of actions need one
 * interpreter, and every combination that has never been written down works anyway.</p>
 */
public final class AbilityRunner {

    private AbilityRunner() {}

    /** Hard ceilings, applied regardless of configuration -- a runaway ability lags a server. */
    private static final int MAX_BLOCKS = 512;
    private static final int MAX_ENTITIES = 64;
    private static final int MAX_CHAIN_HOPS = 10;
    private static final int MAX_SUMMONS = 12;

    /** Each hop of a chain keeps this share of the previous hop's force. */
    private static final double CHAIN_FALLOFF = 0.75D;

    /** An ability may set off another, which answers it: two thorn armours would never stop. */
    private static final int MAX_DEPTH = 4;
    private static int depth;

    private static boolean shattering;

    /** On a held entity: when it ends and what to give back. Saved with it. */
    private static final String KEY_STASIS = "itemsmith_stasis";

    /** What the trigger handed over, before the shape has widened it. */
    public record Origin(Entity entity, BlockPos pos, BlockState state) {

        public static Origin of(Entity entity) {
            return new Origin(entity, entity == null ? null : entity.blockPosition(), null);
        }

        public static Origin of(BlockPos pos, BlockState state) {
            return new Origin(null, pos, state);
        }

        public static Origin none() {
            return new Origin(null, null, null);
        }
    }

    /**
     * Fires an ability if it can.
     *
     * @param slot index of the ability on the item, used to key its own cooldown
     * @return true when the ability actually ran
     */
    public static boolean run(ServerLevel level, Player holder, ItemStack item,
                              Ability ability, Origin origin, int slot) {
        if (!com.itemsmith.config.ItemsmithConfig.INSTANCE.abilitiesEnabled.get()) return false;
        if (depth >= MAX_DEPTH) return false;

        long now = System.currentTimeMillis();
        String cooldownKey = "ability_" + slot;

        if (level.random.nextDouble() > ability.tuning(Tuning.CHANCE)) return false;
        if (!ItemRuntime.isReady(item, cooldownKey, now)) return false;
        if (!payCosts(holder, item, ability)) return false;

        double force = ability.tuning(Tuning.FORCE) + growthBonus(item, ability);
        double linger = ability.tuning(Tuning.LINGER);
        double radius = ability.tuning(Tuning.RADIUS);

        // Before the steps: what they do to others may come back and ask for this ability.
        int cooldown = (int) ability.tuning(Tuning.COOLDOWN);
        if (cooldown > 0) ItemRuntime.startCooldown(item, cooldownKey, cooldown);
        ItemRuntime.incrementCounter(item);

        int windup = (int) ability.tuning(Tuning.WINDUP);
        if (windup > 0) {
            // Targets are found when the ability lands, not when it was started: a wind-up
            // that locked onto whoever stood there a second ago would feel broken rather
            // than deliberate. The cost is already paid -- the swing is committed.
            AbilitySchedule.in(level, windup, () -> {
                if (isGone(level, holder)) return;
                Resolved late = resolve(level, holder, ability, origin, radius);
                runSteps(level, holder, item, ability, late, force, linger, 0, false);
            });
        } else {
            Resolved resolved = resolve(level, holder, ability, origin, radius);
            runSteps(level, holder, item, ability, resolved, force, linger, 0, false);
        }

        return true;
    }

    /**
     * Fires an ability once for a preview, ignoring everything that would stop it.
     *
     * <p>Chance, cooldown and costs are what make an ability feel right in play and what make
     * it useless to test: a staff member pressing the button wants to see the effect, not to
     * find out that this roll missed. It runs against a scratch copy of the item, so the
     * cooldowns and counters an action writes never reach the real one.</p>
     */
    public static void preview(ServerLevel level, Player holder, ItemStack item,
                               Ability ability, Origin origin) {
        ItemStack scratch = item.copy();

        double force = ability.tuning(Tuning.FORCE);
        double linger = ability.tuning(Tuning.LINGER);
        double radius = ability.tuning(Tuning.RADIUS);

        Resolved resolved = resolve(level, holder, ability, origin, radius);
        runSteps(level, holder, scratch, ability, resolved, force, linger, 0, false);
    }

    /**
     * Walks an ability's action list from one point onward.
     *
     * <p>Split out from {@code run} because two of the actions are about the list itself
     * rather than about the world: {@code DELAY} stops here and asks to be resumed further
     * down, and {@code ECHO} asks for the whole thing again. Both need to name a position in
     * the list, which a plain for-each cannot.</p>
     *
     * <p>The targets are the ones resolved when the ability was cast, not re-found on each
     * replay. An echo is the same strike happening again, not a new strike hunting for
     * whoever has since wandered into range.</p>
     *
     * @param echoing true inside a replay, where a further echo is ignored -- which is what
     *                stops an ability that echoes itself from running forever
     */
    private static void runSteps(ServerLevel level, Player holder, ItemStack item,
                                 Ability ability, Resolved resolved,
                                 double force, double linger, int from, boolean echoing) {
        if (isGone(level, holder)) return;

        depth++;
        try {
            walkSteps(level, holder, item, ability, resolved, force, linger, from, echoing);
        } finally {
            depth--;
        }
    }

    /** True once the holder left, or went to another dimension, before a later step came. */
    private static boolean isGone(ServerLevel level, Player holder) {
        return holder.isRemoved() || holder.level() != level;
    }

    private static void walkSteps(ServerLevel level, Player holder, ItemStack item,
                                  Ability ability, Resolved resolved,
                                  double force, double linger, int from, boolean echoing) {
        List<ActionStep> steps = ability.actions();

        for (int i = from; i < steps.size(); i++) {
            ActionStep step = steps.get(i);

            if (step.action() == Action.DELAY) {
                int wait = Math.max(1, step.duration() * 20);
                int resume = i + 1;
                AbilitySchedule.in(level, wait, () -> runSteps(level, holder, item, ability,
                        resolved, force, linger, resume, echoing));
                return;
            }

            if (step.action() == Action.ECHO) {
                if (!echoing) {
                    int repeats = (int) Math.max(1, Math.min(4, step.power()));
                    int gap = Math.max(10, step.duration() * 20);

                    for (int replay = 1; replay <= repeats; replay++) {
                        AbilitySchedule.in(level, gap * replay,
                                () -> runSteps(level, holder, item, ability,
                                        resolved, force, linger, 0, true));
                    }
                }
                continue;
            }

            apply(level, holder, item, step, resolved, force, linger, ability.shape());
        }
    }

    /** Force earned through use, when the ability is tuned to grow. */
    private static double growthBonus(ItemStack item, Ability ability) {
        double growth = ability.tuning(Tuning.GROWTH);
        return growth <= 0 ? 0 : ItemRuntime.counter(item) / 10 * growth;
    }

    /**
     * Charges the ability's price.
     *
     * <p>An ability that cannot be paid for is skipped entirely rather than half-applied: a
     * partial cast would leave the holder poorer with nothing to show for it.</p>
     */
    private static boolean payCosts(Player holder, ItemStack item, Ability ability) {
        int wear = (int) ability.tuning(Tuning.WEAR);
        int toll = (int) ability.tuning(Tuning.TOLL);

        if (toll > 0 && holder.experienceLevel < toll && !holder.isCreative()) return false;

        if (wear > 0 && item.isDamageableItem()) {
            if (item.getMaxDamage() - item.getDamageValue() <= wear) return false;
            item.setDamageValue(item.getDamageValue() + wear);
        }

        if (toll > 0 && !holder.isCreative()) holder.giveExperienceLevels(-toll);
        return true;
    }

    // -- shape resolution ----------------------------------------------------

    /** What the shape found: entities to act on, positions to act on. */
    private record Resolved(List<Entity> entities, List<BlockPos> blocks, Vec3 point) {}

    private static Resolved resolve(ServerLevel level, Player holder, Ability ability,
                                    Origin origin, double radius) {
        boolean blocks = ability.actions().stream()
                .anyMatch(step -> step.action().applies() == Action.Applies.POSITION);

        return switch (ability.shape()) {
            case HOLDER -> new Resolved(List.of(holder), List.of(), holder.position());

            case TARGET -> new Resolved(
                    origin.entity() == null ? List.of() : List.of(origin.entity()),
                    origin.pos() == null ? List.of() : List.of(origin.pos()),
                    origin.entity() != null ? origin.entity().position()
                            : origin.pos() != null ? Vec3.atCenterOf(origin.pos())
                            : holder.position());

            case AURA -> sphere(level, holder, holder.position(), radius, blocks);

            case BLAST -> {
                Vec3 centre = origin.entity() != null ? origin.entity().position()
                        : origin.pos() != null ? Vec3.atCenterOf(origin.pos())
                        : holder.position();
                yield sphere(level, holder, centre, radius, blocks);
            }

            case BEAM -> beam(level, holder, radius);

            case ORB -> {
                // Where a beam would have stopped, made into a sphere. The two used to be the
                // same call, so choosing between them changed nothing.
                Resolved landing = beam(level, holder, radius);
                yield sphere(level, holder, landing.point(), Math.max(1.0D, radius / 2), blocks);
            }

            case VEIN -> new Resolved(List.of(),
                    origin.pos() == null || origin.state() == null
                            ? List.of() : vein(level, origin.pos(), origin.state(), (int) (radius * 8)),
                    origin.pos() == null ? holder.position() : Vec3.atCenterOf(origin.pos()));

            case CHAIN -> chain(level, holder, origin.entity(), radius);
        };
    }

    private static Resolved sphere(ServerLevel level, Player holder, Vec3 centre,
                                   double radius, boolean blocks) {
        AABB box = new AABB(centre, centre).inflate(radius);
        List<Entity> found = new ArrayList<>();

        for (Entity entity : level.getEntities(holder, box, e -> e.isAlive())) {
            if (found.size() >= MAX_ENTITIES) break;
            found.add(entity);
        }
        return new Resolved(found, blocks ? blocksIn(centre, radius) : List.of(), centre);
    }

    /**
     * The blocks inside a sphere, nearest first.
     *
     * <p>A sphere used to report its centre and nothing else, which quietly broke every
     * action that acts on blocks: an area shatter broke one block, an area bloom fertilised
     * one crop. Nearest first so that a budget smaller than the sphere still spends itself
     * where the effect was aimed.</p>
     */
    private static List<BlockPos> blocksIn(Vec3 centre, double radius) {
        BlockPos origin = BlockPos.containing(centre);
        int reach = (int) Math.ceil(Math.min(radius, 12));
        double squared = radius * radius;

        List<BlockPos> found = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(
                origin.offset(-reach, -reach, -reach), origin.offset(reach, reach, reach))) {
            if (pos.distToCenterSqr(centre) <= squared) found.add(pos.immutable());
        }

        found.sort(java.util.Comparator.comparingDouble(pos -> pos.distToCenterSqr(centre)));
        return found.size() > MAX_BLOCKS ? List.copyOf(found.subList(0, MAX_BLOCKS)) : found;
    }

    /**
     * A line from the holder's eyes.
     *
     * <p>Entities are checked along the ray so a beam hits the first thing in the way rather
     * than passing through it into the wall behind.</p>
     */
    private static Resolved beam(ServerLevel level, Player holder, double distance) {
        Vec3 start = holder.getEyePosition();
        Vec3 end = start.add(holder.getLookAngle().scale(distance));

        BlockHitResult blockHit = level.clip(new ClipContext(
                start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, holder));
        Vec3 stop = blockHit.getType() == HitResult.Type.MISS ? end
                // Just short of the surface, so that the point belongs to the free block.
                : blockHit.getLocation().subtract(holder.getLookAngle().scale(0.01D));
        Vec3 wall = stop;

        // The nearest entity actually on the line, not everything in a box around it. The
        // box version hit things standing beside the beam and behind whatever blocked it.
        List<Entity> found = new ArrayList<>();
        AABB path = new AABB(start, stop).inflate(1.0D);
        Entity nearest = null;
        double best = Double.MAX_VALUE;

        for (Entity entity : level.getEntities(holder, path, e -> e.isAlive())) {
            java.util.Optional<Vec3> hit =
                    entity.getBoundingBox().inflate(0.3D).clip(start, stop);
            if (hit.isEmpty()) continue;

            double reach = start.distanceToSqr(hit.get());
            if (reach < best) {
                best = reach;
                nearest = entity;
            }
        }

        if (nearest != null) {
            found.add(nearest);
            stop = nearest.getBoundingBox().getCenter();
        }

        // The trail is what makes a beam legible; without it the effect just happens.
        if (best < Double.MAX_VALUE && start.distanceToSqr(wall) < best) stop = wall;
        int steps = Math.max(4, (int) start.distanceTo(stop) * 2);
        for (int i = 0; i <= steps; i++) {
            Vec3 point = start.lerp(stop, i / (double) steps);
            level.sendParticles(ParticleTypes.END_ROD, point.x, point.y, point.z, 1, 0, 0, 0, 0);
        }

        // The block struck, then the free one in front of it: one to break, one to build in.
        List<BlockPos> blocks = found.isEmpty() && blockHit.getType() != HitResult.Type.MISS
                ? List.of(blockHit.getBlockPos(), blockHit.getBlockPos().relative(blockHit.getDirection()))
                : List.of(BlockPos.containing(stop));
        return new Resolved(found, blocks, stop);
    }

    /** Breadth-first fill over the connected mass of the same block. */
    private static List<BlockPos> vein(ServerLevel level, BlockPos origin, BlockState target, int budget) {
        List<BlockPos> found = new ArrayList<>();
        int limit = Math.min(Math.max(1, budget), MAX_BLOCKS);

        Set<BlockPos> seen = new HashSet<>();
        Deque<BlockPos> queue = new ArrayDeque<>();
        seen.add(origin);
        queue.add(origin);

        // The block the vein started from is part of the vein. Leaving it out meant a build
        // or a bloom over a vein skipped the one block that was actually pointed at.
        found.add(origin);

        while (!queue.isEmpty() && found.size() < limit) {
            BlockPos current = queue.poll();

            for (BlockPos neighbour : BlockPos.betweenClosed(
                    current.offset(-1, -1, -1), current.offset(1, 1, 1))) {
                if (found.size() >= limit) break;

                BlockPos pos = neighbour.immutable();
                if (!seen.add(pos)) continue;
                if (!level.getBlockState(pos).is(target.getBlock())) continue;

                found.add(pos);
                queue.add(pos);
            }
        }
        return found;
    }

    /** Hops from the first target to the nearest unhit entity, needing line of sight each time. */
    private static Resolved chain(ServerLevel level, Player holder, Entity first, double reach) {
        List<Entity> found = new ArrayList<>();
        if (!(first instanceof LivingEntity start)) return new Resolved(found, List.of(), holder.position());

        found.add(start);
        Set<Entity> struck = new HashSet<>(found);
        struck.add(holder);

        LivingEntity current = start;
        for (int hop = 0; hop < MAX_CHAIN_HOPS; hop++) {
            LivingEntity next = null;
            double bestDistance = Double.MAX_VALUE;

            for (LivingEntity candidate : level.getEntitiesOfClass(
                    LivingEntity.class, current.getBoundingBox().inflate(reach))) {
                if (struck.contains(candidate) || !candidate.isAlive()) continue;
                if (!current.hasLineOfSight(candidate)) continue;

                double distance = current.distanceToSqr(candidate);
                if (distance < bestDistance) {
                    bestDistance = distance;
                    next = candidate;
                }
            }
            if (next == null) break;

            arc(level, current, next);
            found.add(next);
            struck.add(next);
            current = next;
        }
        return new Resolved(found, List.of(), start.position());
    }

    private static void arc(ServerLevel level, Entity from, Entity to) {
        Vec3 start = from.getEyePosition();
        Vec3 end = to.getEyePosition();
        int steps = Math.max(4, (int) start.distanceTo(end) * 3);

        for (int i = 0; i <= steps; i++) {
            Vec3 point = start.lerp(end, i / (double) steps);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, point.x, point.y, point.z, 1, 0, 0, 0, 0);
        }
    }

    // -- action application --------------------------------------------------

    private static void apply(ServerLevel level, Player holder, ItemStack item,
                              ActionStep step, Resolved resolved, double force, double linger,
                              Shape shape) {
        double power = step.power() * force;
        int ticks = (int) Math.round(step.duration() * linger * 20);

        switch (step.action().applies()) {
            case ENTITY -> {
                // Only a chain weakens along its length. Applying the falloff to every shape
                // -- which is what this used to do -- meant the tenth target of an area heal
                // got seven per cent of it, and the comment saying otherwise was simply wrong.
                boolean chained = shape == Shape.CHAIN;
                int index = 0;

                for (Entity entity : resolved.entities()) {
                    double falloff = chained ? Math.pow(CHAIN_FALLOFF, index++) : 1.0D;
                    applyToEntity(level, holder, step, entity, power * falloff, ticks);
                }
            }
            case POSITION -> applyToWorld(level, holder, item, step, resolved, power);
            case ITEM -> applyToItem(item, step, power);
            case HOLDER -> applyToHolder(level, holder, step, power);
        }
    }

    private static void applyToEntity(ServerLevel level, Player holder, ActionStep step,
                                      Entity entity, double power, int ticks) {
        LivingEntity living = entity instanceof LivingEntity value ? value : null;

        switch (step.action()) {
            case DAMAGE -> strike(entity, level.damageSources().indirectMagic(holder, holder), (float) power);

            case HEAL -> {
                if (living != null) living.heal((float) power);
            }

            case IGNITE -> entity.setRemainingFireTicks(ticks);

            case FREEZE -> {
                entity.setTicksFrozen(entity.getTicksFrozen() + ticks);
                if (living != null) {
                    living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, 1));
                }
            }

            case SMITE -> {
                var bolt = EntityType.LIGHTNING_BOLT.create(level);
                if (bolt != null) {
                    bolt.moveTo(entity.getX(), entity.getY(), entity.getZ());
                    level.addFreshEntity(bolt);
                }
            }

            case LAUNCH -> {
                entity.setDeltaMovement(entity.getDeltaMovement().add(0, power * 0.5D, 0));
                entity.hurtMarked = true;
            }

            case YANK -> {
                Vec3 pull = holder.position().add(0, 0.4D, 0).subtract(entity.position());
                if (pull.lengthSqr() > 0.4D) {
                    entity.setDeltaMovement(entity.getDeltaMovement()
                            .add(pull.normalize().scale(power * 0.2D)));
                    entity.hurtMarked = true;
                }
            }

            case ROOT -> {
                if (living != null) {
                    living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, 6));
                    temporaryModifier(level, living, Attributes.JUMP_STRENGTH, "root", -1.0D,
                            AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, ticks);
                }
            }

            case MARK -> {
                if (living != null) living.addEffect(new MobEffectInstance(MobEffects.GLOWING, ticks, 0));
            }

            case CLEANSE -> {
                if (living != null) living.removeAllEffects();
            }

            case NOURISH -> {
                if (entity instanceof Player player) {
                    player.getFoodData().eat((int) power, 0.4F);
                }
            }

            case DOUSE -> entity.clearFire();

            case TRADE_PLACES -> {
                Vec3 mine = holder.position();
                holder.teleportTo(entity.getX(), entity.getY(), entity.getZ());
                entity.teleportTo(mine.x, mine.y, mine.z);
            }

            case BREW -> {
                if (living != null) applyBrew(living, step, power, ticks);
            }

            case CHEAT_DEATH -> {
                if (living != null) living.setHealth(Math.max(1.0F, (float) power));
            }

            case DISARM -> {
                if (living != null) {
                    ItemStack held = living.getMainHandItem();
                    if (!held.isEmpty()) {
                        living.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                                ItemStack.EMPTY);
                        // Dropped rather than deleted: disarming must never destroy someone's
                        // gear, only separate them from it.
                        ItemEntity dropped = new ItemEntity(level,
                                living.getX(), living.getY() + 1, living.getZ(), held);
                        dropped.setPickUpDelay(40);
                        level.addFreshEntity(dropped);
                    }
                }
            }

            case HAUL -> entity.teleportTo(holder.getX(), holder.getY(), holder.getZ());

            case SIPHON -> {
                if (living != null) {
                    float before = living.getHealth();
                    strike(living, level.damageSources().indirectMagic(holder, holder), (float) power);

                    // Only what was actually taken comes back. Hitting something already at
                    // one heart should not heal a full strike worth of health.
                    holder.heal(Math.max(0, before - living.getHealth()));
                }
            }

            case RUIN -> {
                if (living != null) {
                    // A share of what the target can take, so it means the same thing against
                    // a chicken and against a boss. Magic bypasses armour in vanilla, which is
                    // the whole point: this is not simply a bigger sword.
                    float share = (float) (living.getMaxHealth() * Math.min(100.0D, power) / 100.0D);
                    strike(living, level.damageSources().magic(), share);
                }
            }

            case EXECUTE -> {
                if (living != null) {
                    float threshold = (float) (living.getMaxHealth() * Math.min(100.0D, power) / 100.0D);
                    if (living.getHealth() <= threshold) {
                        strike(living, level.damageSources().indirectMagic(holder, holder),
                                living.getMaxHealth() * 2);
                    }
                }
            }

            case STASIS -> stasis(level, entity, ticks);

            case RESIZE -> {
                if (living != null) {
                    temporaryModifier(level, living, Attributes.SCALE, "resize",
                            Math.max(-0.9D, Math.min(4.0D, power)),
                            AttributeModifier.Operation.ADD_MULTIPLIED_BASE, ticks);
                }
            }

            case SUNDER -> {
                if (living != null) {
                    temporaryModifier(level, living, Attributes.ARMOR, "sunder",
                            -Math.abs(power), AttributeModifier.Operation.ADD_VALUE, ticks);
                }
            }

            case WARD -> {
                if (living != null) {
                    // The game keeps no more absorption than this attribute allows, zero as a
                    // rule. What is left of the shield goes when the allowance does.
                    temporaryModifier(level, living, Attributes.MAX_ABSORPTION, "ward", power,
                            AttributeModifier.Operation.ADD_VALUE, ticks);
                    living.setAbsorptionAmount(living.getAbsorptionAmount() + (float) power);
                }
            }

            case TETHER -> tether(level, entity, entity.position(), Math.max(1.0D, power), ticks);

            case PLUNDER -> {
                if (living != null) {
                    ItemStack taken = living.getMainHandItem();
                    if (!taken.isEmpty()) {
                        living.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                                ItemStack.EMPTY);
                        if (!holder.getInventory().add(taken)) holder.drop(taken, false);
                    }
                }
            }

            default -> { }
        }
    }

    /**
     * Holds an entity in place and lets it go again.
     *
     * <p>Three separate things have to stop -- movement, gravity and, for a mob, its own
     * intentions -- because leaving any one of them running turns being frozen into sliding
     * or falling. The release is scheduled at the same moment as the hold, so an effect that
     * fails halfway cannot leave something paralysed for good.</p>
     */
    private static void stasis(ServerLevel level, Entity entity, int ticks) {
        CompoundTag held = entity.getPersistentData().getCompound(KEY_STASIS);
        if (held.isEmpty()) {
            held.putBoolean("gravity", !entity.isNoGravity());
            held.putBoolean("ai", entity instanceof Mob mob && !mob.isNoAi());
        }
        held.putLong("until", Math.max(held.getLong("until"), endOf(level, ticks)));
        entity.getPersistentData().put(KEY_STASIS, held);

        entity.setDeltaMovement(Vec3.ZERO);
        entity.setNoGravity(true);
        entity.hurtMarked = true;
        if (entity instanceof Mob mob) mob.setNoAi(true);

        AbilitySchedule.always(level, ticks, () -> release(level, entity));
    }

    private static void release(ServerLevel level, Entity entity) {
        CompoundTag held = entity.getPersistentData().getCompound(KEY_STASIS);
        // Removed: unloaded with its marks, it is released when it comes back.
        if (held.isEmpty() || entity.isRemoved()) return;
        if (level.getGameTime() < held.getLong("until")) return;

        entity.getPersistentData().remove(KEY_STASIS);
        if (held.getBoolean("gravity")) entity.setNoGravity(false);
        if (held.getBoolean("ai") && entity instanceof Mob mob) mob.setNoAi(false);
    }

    /** What was held when its chunk or the server stopped has nobody left to release it. */
    static void onEntityJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;

        Entity entity = event.getEntity();
        if (!entity.getPersistentData().contains(KEY_STASIS)) return;

        long left = entity.getPersistentData().getCompound(KEY_STASIS).getLong("until")
                - level.getGameTime();
        AbilitySchedule.always(level, (int) Math.max(1, left), () -> release(level, entity));
    }

    private static long endOf(ServerLevel level, int ticks) {
        return level.getGameTime() + Math.max(1, Math.min(AbilitySchedule.MAX_DELAY_TICKS, ticks));
    }

    /**
     * Hurts without spending the target's moment of invulnerability: the blow that set the
     * ability off comes right after, and would otherwise be swallowed by it.
     */
    private static void strike(Entity entity, DamageSource source, float amount) {
        int before = entity.invulnerableTime;
        entity.invulnerableTime = 0;
        entity.hurt(source, amount);
        entity.invulnerableTime = before;
    }

    /** An attribute change that undoes itself, so nothing is left on the entity for good. */
    private static void temporaryModifier(
            ServerLevel level, LivingEntity living,
            net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute,
            String name, double amount, AttributeModifier.Operation operation, int ticks) {

        var instance = living.getAttribute(attribute);
        if (instance == null) return;

        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("itemsmith", name);
        instance.removeModifier(id);
        instance.addTransientModifier(new AttributeModifier(id, amount, operation));

        // A second cast while the first still runs pushes the end back.
        String key = id.toString();
        living.getPersistentData().putLong(key, endOf(level, ticks));

        AbilitySchedule.always(level, ticks, () -> {
            if (level.getGameTime() < living.getPersistentData().getLong(key)) return;

            living.getPersistentData().remove(key);
            var live = living.getAttribute(attribute);
            if (live != null) live.removeModifier(id);
        });
    }

    /**
     * Keeps an entity near a point for a while.
     *
     * <p>Pulled back on a beat rather than every tick: a tether that corrects continuously
     * reads as paralysis, and one that corrects occasionally reads as a leash, which is the
     * thing being described.</p>
     */
    private static void tether(ServerLevel level, Entity entity, Vec3 anchor,
                               double range, int ticks) {
        int period = 5;
        if (ticks < period) return;

        AbilitySchedule.in(level, period, () -> {
            if (!entity.isAlive() || entity.level() != level) return;

            Vec3 away = entity.position().subtract(anchor);
            if (away.length() > range) {
                entity.setDeltaMovement(away.normalize().scale(-0.35D));
                entity.hurtMarked = true;
            }
            tether(level, entity, anchor, range, ticks - period);
        });
    }

    /** Any registered status effect, named by the step argument. */
    private static void applyBrew(LivingEntity living, ActionStep step, double power, int ticks) {
        ResourceLocation id = ResourceLocation.tryParse(step.argument());
        if (id == null) return;

        living.level().registryAccess().registry(Registries.MOB_EFFECT)
                .flatMap(registry -> registry.getHolder(net.minecraft.resources.ResourceKey.create(
                        Registries.MOB_EFFECT, id)))
                .ifPresent(holder -> living.addEffect(new MobEffectInstance(
                        (net.minecraft.core.Holder<MobEffect>) holder,
                        Math.max(20, ticks), Math.max(0, (int) power - 1))));
    }

    private static void applyToWorld(ServerLevel level, Player holder, ItemStack item, ActionStep step,
                                     Resolved resolved, double power) {
        switch (step.action()) {
            case BURST -> level.explode(holder, resolved.point().x, resolved.point().y,
                    resolved.point().z, (float) power, Level.ExplosionInteraction.NONE);

            case RECALL -> land(level, holder, resolved.point());

            case SHATTER -> {
                int budget = Math.min(MAX_BLOCKS, Math.max(1, (int) (power * 32)));
                shatter(level, holder, item, resolved.blocks(), budget);
            }

            case BLOOM -> {
                for (BlockPos pos : resolved.blocks()) {
                    net.minecraft.world.item.BoneMealItem.growCrop(
                            new ItemStack(net.minecraft.world.item.Items.BONE_MEAL), level, pos);
                }
                level.sendParticles(ParticleTypes.HAPPY_VILLAGER, resolved.point().x,
                        resolved.point().y + 0.5D, resolved.point().z, 12, 0.5, 0.5, 0.5, 0.0);
            }

            case SUMMON -> summon(level, holder, step, resolved, power);

            case VORTEX -> {
                // Two beats: everything is dragged in, and a moment later thrown up. One beat
                // alone is a knockback; the pause is what makes it read as a vortex.
                Vec3 centre = resolved.point();
                for (Entity caught : resolved.entities()) {
                    if (caught == holder) continue;

                    Vec3 inward = centre.subtract(caught.position());
                    if (inward.lengthSqr() < 0.01D) continue;

                    caught.setDeltaMovement(inward.normalize().scale(power * 0.25D));
                    caught.hurtMarked = true;
                }

                List<Entity> swept = List.copyOf(resolved.entities());
                AbilitySchedule.in(level, 12, () -> {
                    for (Entity thrown : swept) {
                        if (thrown == holder || !thrown.isAlive()) continue;
                        thrown.setDeltaMovement(thrown.getDeltaMovement().add(0, power * 0.5D, 0));
                        thrown.hurtMarked = true;
                    }
                });
            }

            case SHOCKWAVE -> ParticleFx.shockwave(level, resolved.point(),
                    ParticleFx.resolve(step.argument()), power, step.duration());

            case IMPLODE -> ParticleFx.implode(level, resolved.point(),
                    ParticleFx.resolve(step.argument()), power, step.duration());

            case PILLAR -> ParticleFx.pillar(level, resolved.point(),
                    ParticleFx.resolve(step.argument()), power, step.duration());

            case DOME -> ParticleFx.dome(level, resolved.point(),
                    ParticleFx.resolve(step.argument()), power, step.duration());

            case RUNE -> ParticleFx.rune(level, resolved.point(),
                    ParticleFx.resolve(step.argument()), power, step.duration());

            case TRACE -> ParticleFx.trace(level, holder.getEyePosition(), resolved.point(),
                    ParticleFx.resolve(step.argument()), step.duration());

            case UPHEAVAL -> {
                int budget = Math.min(MAX_BLOCKS / 8, Math.max(1, (int) (power * 12)));
                int lifted = 0;

                for (BlockPos pos : resolved.blocks()) {
                    if (lifted >= budget) break;

                    var state = level.getBlockState(pos);
                    // Only loose ground goes up. Lifting whatever happens to be underfoot
                    // would let an event effect quietly dismantle somebody build.
                    if (state.isAir() || state.getDestroySpeed(level, pos) < 0
                            || !state.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_SHOVEL)) {
                        continue;
                    }

                    var falling = net.minecraft.world.entity.item.FallingBlockEntity.fall(
                            level, pos, state);
                    falling.setDeltaMovement(
                            (level.random.nextDouble() - 0.5D) * 0.2D,
                            0.3D + power * 0.2D,
                            (level.random.nextDouble() - 0.5D) * 0.2D);
                    lifted++;
                }
            }

            case BUILD -> {
                var blockId = net.minecraft.resources.ResourceLocation.tryParse(step.argument());
                if (blockId != null) {
                    // An unknown name used to mean air, which wiped the grass and the water.
                    var block = net.minecraft.core.registries.BuiltInRegistries.BLOCK
                            .getOptional(blockId).orElse(null);
                    if (block == null) return;
                    for (BlockPos pos : resolved.blocks()) {
                        if (level.getBlockState(pos).canBeReplaced()) {
                            level.setBlockAndUpdate(pos, block.defaultBlockState());
                        }
                    }
                }
            }

            case LIGHT -> {
                BlockPos pos = BlockPos.containing(resolved.point());
                if (level.getBlockState(pos).canBeReplaced()) {
                    level.setBlockAndUpdate(pos, Blocks.TORCH.defaultBlockState());
                }
            }

            case BLINK -> {
                // Landing spot picked at random and only accepted if it is clear, so a blink
                // never buries the holder inside a wall.
                for (int attempt = 0; attempt < 12; attempt++) {
                    double angle = level.random.nextDouble() * Math.PI * 2;
                    double distance = level.random.nextDouble() * power;
                    double x = holder.getX() + Math.cos(angle) * distance;
                    double z = holder.getZ() + Math.sin(angle) * distance;

                    if (fits(level, holder, new Vec3(x, holder.getY(), z))) {
                        holder.teleportTo(x, holder.getY(), z);
                        break;
                    }
                }
            }

            case SPARK -> {
                // Through the same resolver the drawn effects use, so our own particles work
                // here too. Requiring a SimpleParticleType silently ignored every one of them,
                // which is a confusing way to be told a name was not accepted.
                level.sendParticles(ParticleFx.resolve(step.argument()),
                        resolved.point().x, resolved.point().y + 0.5D, resolved.point().z,
                        Math.min(200, (int) power), 0.6, 0.6, 0.6, 0.02);
            }

            case CHIME -> {
                var soundId = net.minecraft.resources.ResourceLocation.tryParse(step.argument());
                if (soundId != null) {
                    net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT
                            .getOptional(soundId)
                            .ifPresent(sound -> level.playSound(null,
                                    BlockPos.containing(resolved.point()), sound,
                                    SoundSource.PLAYERS, 1.0F, 1.0F));
                }
            }

            case FIREWORK -> {
                var rocket = new net.minecraft.world.entity.projectile.FireworkRocketEntity(
                        level, resolved.point().x, resolved.point().y + 0.5D, resolved.point().z,
                        new ItemStack(net.minecraft.world.item.Items.FIREWORK_ROCKET));
                level.addFreshEntity(rocket);
            }

            case WEATHER -> {
                switch (step.argument().toLowerCase(java.util.Locale.ROOT)) {
                    case "rain" -> level.setWeatherParameters(0, 6000, true, false);
                    case "thunder" -> level.setWeatherParameters(0, 6000, true, true);
                    default -> level.setWeatherParameters(6000, 0, false, false);
                }
            }

            case DAYBREAK -> {
                long time = switch (step.argument().toLowerCase(java.util.Locale.ROOT)) {
                    case "noon" -> 6000L;
                    case "night" -> 13000L;
                    case "midnight" -> 18000L;
                    default -> 1000L;
                };
                level.setDayTime(time);
            }

            default -> { }
        }
    }

    /** Spawns mobs, capped hard: a summon action must not be a lag switch. */
    private static void summon(ServerLevel level, Player holder, ActionStep step,
                               Resolved resolved, double power) {
        var typeId = net.minecraft.resources.ResourceLocation.tryParse(step.argument());
        if (typeId == null) return;

        net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(typeId)
                .ifPresent(type -> {
                    int count = Math.min(MAX_SUMMONS, Math.max(1, (int) power));
                    for (int i = 0; i < count; i++) {
                        Entity spawned = type.create(level);
                        if (spawned == null) continue;

                        spawned.moveTo(resolved.point().x + level.random.nextDouble() * 2 - 1,
                                resolved.point().y,
                                resolved.point().z + level.random.nextDouble() * 2 - 1);
                        // Gives a skeleton its bow, and the rest of what a spawn rolls.
                        if (spawned instanceof Mob mob) {
                            EventHooks.finalizeMobSpawn(mob, level,
                                    level.getCurrentDifficultyAt(mob.blockPosition()),
                                    MobSpawnType.MOB_SUMMONED, null);
                        }
                        level.addFreshEntity(spawned);
                    }
                });
    }

    /** Breaks up to {@code budget} blocks with the item, where the holder could do it by hand. */
    private static void shatter(ServerLevel level, Player holder, ItemStack item,
                                List<BlockPos> blocks, int budget) {
        boolean outer = shattering;
        shattering = true;
        try {
            int broken = 0;
            for (BlockPos pos : blocks) {
                if (broken >= budget) break;

                BlockState state = level.getBlockState(pos);
                if (state.isAir() || state.getDestroySpeed(level, pos) < 0) continue;
                // Asked as for any block broken by hand, so that a protected area holds.
                if (NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, state, holder))
                        .isCanceled()) continue;

                Block.dropResources(state, level, pos,
                        state.hasBlockEntity() ? level.getBlockEntity(pos) : null, holder, item);
                level.destroyBlock(pos, false, holder);
                broken++;
            }
        } finally {
            shattering = outer;
        }
    }

    /** True while an ability breaks blocks: each of them must not set off a mining ability. */
    static boolean isShattering() {
        return shattering;
    }

    /** Takes the holder to a point, or to the nearest place on the way where they fit. */
    private static void land(ServerLevel level, Player holder, Vec3 point) {
        Vec3 back = holder.position().subtract(point);
        int steps = Math.max(1, (int) Math.ceil(back.length() * 4));

        for (int i = 0; i < steps; i++) {
            Vec3 spot = point.add(back.scale(i / (double) steps));
            if (fits(level, holder, spot)) {
                holder.teleportTo(spot.x, spot.y, spot.z);
                holder.resetFallDistance();
                return;
            }
        }
    }

    private static boolean fits(ServerLevel level, Player holder, Vec3 spot) {
        return level.noCollision(holder, holder.getDimensions(holder.getPose()).makeBoundingBox(spot));
    }

    /** Actions that concern whoever is holding the item, whatever the shape found. */
    private static void applyToHolder(ServerLevel level, Player holder, ActionStep step,
                                      double power) {
        switch (step.action()) {
            case BESTOW -> {
                var itemId = net.minecraft.resources.ResourceLocation.tryParse(step.argument());
                if (itemId == null) return;

                net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(itemId)
                        .ifPresent(given -> {
                            ItemStack stack = new ItemStack(given,
                                    Math.min(64, Math.max(1, (int) power)));
                            // Dropped at the feet when the inventory is full, never voided.
                            if (!holder.getInventory().add(stack)) holder.drop(stack, false);
                        });
            }

            case ENDOW -> holder.giveExperiencePoints(Math.max(0, (int) power));

            case PROCLAIM -> {
                if (step.argument().isBlank()) return;
                level.getServer().getPlayerList().broadcastSystemMessage(
                        net.minecraft.network.chat.Component.literal(step.argument()), false);
            }

            default -> { }
        }
    }

    private static void applyToItem(ItemStack item, ActionStep step, double power) {
        switch (step.action()) {
            case MEND -> {
                if (item.isDamageableItem()) {
                    item.setDamageValue(Math.max(0, item.getDamageValue() - (int) power));
                }
            }
            // A single-use event item: the stack pays for what it just did.
            case CONSUME -> item.shrink(Math.max(1, (int) power));
            default -> { }
        }
    }

    /** A short sound cue so a fired ability is never silent. */
    public static void cue(ServerLevel level, Player holder) {
        level.playSound(null, holder.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                SoundSource.PLAYERS, 0.5F, 1.2F);
    }
}
