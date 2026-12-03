package com.jjkmod.server;

import com.jjkmod.content.CursedProjectile;
import com.jjkmod.core.ability.Ability;
import com.jjkmod.core.ability.Effect;
import com.jjkmod.registry.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Executes ability effects (the primitives listed in abilities.json). Everything here runs on the server after the
 * ability passed validation. Terrain is never destroyed (explosions use no block interaction; conjured blocks only fill
 * air, respect protection, and remove themselves).
 */
public final class AbilityEngine {
    private AbilityEngine() {}

    /** Set while technique damage is being dealt, so melee-only modifiers (empowered hits, weapon buffs) skip it. */
    static boolean dealingTechniqueDamage = false;

    public static final String SUMMON_TAG = "jjkmod_summon";

    /** Runs all effects of an ability. Returns false if nothing could happen (e.g. no target): then nothing is paid. */
    public static boolean run(ServerPlayer p, Ability a) {
        // Abilities that need a target fail early (before paying) when there is none.
        for (Effect e : a.effects()) {
            if (needsTarget(e) && lookTarget(p, e.num("range", 16)) == null) {
                p.displayClientMessage(Component.translatable("jjkmod.ability.no_target", a.name()), true);
                return false;
            }
        }
        boolean any = false;
        for (Effect e : a.effects()) any |= apply(p, a, e);
        if (any) p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.PLAYERS, 0.5f, 1.3f);
        return any;
    }

    private static boolean needsTarget(Effect e) {
        return switch (e.type()) {
            case "target", "swap" -> true;
            case "teleport" -> e.bool("toTarget");
            case "cleanse", "blocks" -> "target".equals(e.str("at", ""));
            default -> false;
        };
    }

    private static boolean apply(ServerPlayer p, Ability a, Effect e) {
        ServerLevel level = p.level();
        return switch (e.type()) {
            case "projectile" -> projectile(p, e);
            case "beam" -> beam(p, e);
            case "area" -> {
                Vec3 c = "look".equals(e.str("at", "self")) ? lookPoint(p, e.num("range", 8)) : p.position();
                area(level, p, e, c, true);
                selfDamage(p, e);
                yield true;
            }
            case "dash" -> dash(p, e);
            case "teleport" -> teleport(p, e);
            case "self" -> {
                for (Effect.Status s : e.statuses()) addStatus(p, p, s);
                if (e.has("absorption")) p.setAbsorptionAmount(Math.max(p.getAbsorptionAmount(), (float) e.num("absorption", 0)));
                selfDamage(p, e);
                burst(level, e, p.position().add(0, 1, 0), 16, 0.6);
                yield true;
            }
            case "target" -> {
                LivingEntity t = lookTarget(p, e.num("range", 16));
                if (t == null) yield false;
                impact(level, p, p, e, t, p.position());
                if (e.bool("cleanse")) ServerAbilities.cleanse(t);
                if (e.has("mark")) ServerAbilities.mark(p, t, (int) e.num("mark", 10));
                selfDamage(p, e);
                trailLine(level, e, p.getEyePosition(), t.position().add(0, t.getBbHeight() / 2, 0));
                yield true;
            }
            case "summon" -> summon(p, e);
            case "purple200" -> ServerPurple.trigger(p, false);
            case "domain" -> ServerDomains.cast(p, e.str("domain", ""));
            case "swap" -> swap(p, e);
            case "blocks" -> conjure(p, e);
            case "explosion" -> {
                Vec3 c = lookPoint(p, e.num("range", 16));
                level.explode(p, c.x, c.y, c.z, (float) e.num("power", 2), Level.ExplosionInteraction.NONE);
                yield true;
            }
            case "lightning" -> {
                Vec3 c = lookPoint(p, e.num("range", 24));
                for (int i = 0; i < (int) e.num("count", 1); i++) lightning(level, p, c, 8f);
                yield true;
            }
            case "state" -> ServerAbilities.applyState(p, e);
            case "transform" -> ServerAbilities.toggleForm(p, e.str("form", "none"));
            case "cleanse" -> {
                if ("area".equals(e.str("at", "target"))) {
                    for (LivingEntity t : enemiesNear(level, p, p.position(), e.num("radius", 6))) ServerAbilities.cleanse(t);
                    burst(level, e, p.position().add(0, 1, 0), 40, e.num("radius", 6) / 2);
                } else {
                    LivingEntity t = lookTarget(p, e.num("range", 16));
                    if (t == null) yield false;
                    ServerAbilities.cleanse(t);
                    burst(level, e, t.position().add(0, 1, 0), 20, 0.5);
                }
                yield true;
            }
            case "reveal" -> {
                ServerAbilities.reveal(p, e.num("radius", 32), (int) (e.num("seconds", 10) * 20));
                yield true;
            }
            case "copy" -> ServerAbilities.castCopy(p);
            default -> false;
        };
    }

    // ------------------------------------------------------------------ primitives

    private static boolean projectile(ServerPlayer p, Effect e) {
        int count = Math.max(1, (int) e.num("count", 1));
        double spread = e.num("spread", 0);
        float speed = (float) e.num("speed", 1.5);
        Vec3 look = p.getLookAngle();
        for (int i = 0; i < count; i++) {
            double off = count == 1 ? 0 : -spread / 2 + spread * i / (count - 1);
            Vec3 dir = look.yRot((float) Math.toRadians(off));
            CursedProjectile proj = ModContent.CURSED_PROJECTILE.get().create(p.level(), EntitySpawnReason.TRIGGERED);
            if (proj == null) return false;
            proj.configure(e, (int) e.num("life", 60));
            proj.setOwner(p);
            Vec3 start = p.getEyePosition().add(dir.scale(0.6)).add(0, -0.2, 0);
            proj.setPos(start.x, start.y, start.z);
            proj.shoot(dir.x, dir.y, dir.z, speed, 0f);
            p.level().addFreshEntity(proj);
        }
        return true;
    }

    private static boolean beam(ServerPlayer p, Effect e) {
        ServerLevel level = p.level();
        double range = e.num("range", 16), width = e.num("width", 0.5);
        Vec3 from = p.getEyePosition();
        Vec3 to = blockClip(p, from, from.add(p.getLookAngle().scale(range)));
        List<LivingEntity> hits = new ArrayList<>();
        AABB box = new AABB(from, to).inflate(width + 1);
        for (LivingEntity t : level.getEntitiesOfClass(LivingEntity.class, box, t -> t != p && t.isAlive() && !isAlly(p, t))) {
            if (t.getBoundingBox().inflate(width).clip(from, to).isPresent()) hits.add(t);
        }
        hits.sort(Comparator.comparingDouble(t -> t.distanceToSqr(from)));
        if (!e.bool("pierce") && hits.size() > 1) hits = hits.subList(0, 1);
        for (LivingEntity t : hits) impact(level, p, p, e, t, from);
        trailLine(level, e, from, to);
        return true;
    }

    /** Applies area effects around {@code center}. */
    static void area(ServerLevel level, Entity owner, Effect e, Vec3 center, boolean particles) {
        double radius = e.num("radius", 3);
        for (LivingEntity t : enemiesNear(level, owner, center, radius)) impact(level, owner, null, e, t, center);
        if (particles) {
            burst(level, e, center.add(0, 0.5, 0), (int) (radius * 12), radius / 2);
            ParticleOptions extra = extraParticle(e);
            if (extra != null) com.jjkmod.server.Fx.send(level, extra, center.x, center.y + 0.5, center.z, (int) (radius * 6), radius / 2, 0.5, radius / 2, 0.05);
        }
    }

    private static boolean dash(ServerPlayer p, Effect e) {
        Vec3 look = p.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0, look.z).normalize();
        double dist = e.num("distance", 6);
        Vec3 from = p.position();
        p.setDeltaMovement(flat.scale(dist * 0.32).add(0, e.num("up", 0.1), 0));
        p.hurtMarked = true;
        p.resetFallDistance();
        if (e.has("damage")) {
            Vec3 to = from.add(flat.scale(dist));
            AABB box = new AABB(from, to).inflate(1.0);
            for (LivingEntity t : p.level().getEntitiesOfClass(LivingEntity.class, box, t -> t != p && t.isAlive() && !isAlly(p, t))) {
                impact(p.level(), p, p, e, t, from);
            }
        }
        trailLine(p.level(), e, from.add(0, 0.5, 0), from.add(flat.scale(dist)).add(0, 0.5, 0));
        return true;
    }

    private static boolean teleport(ServerPlayer p, Effect e) {
        Vec3 dest;
        if (e.bool("toTarget")) {
            LivingEntity t = lookTarget(p, e.num("range", 20));
            if (t == null) return false;
            Vec3 back = t.position().subtract(p.position()).normalize();
            dest = t.position().subtract(back.scale(1.5));
        } else {
            Vec3 eye = p.getEyePosition();
            Vec3 hit = blockClip(p, eye, eye.add(p.getLookAngle().scale(e.num("distance", 6))));
            dest = hit.subtract(p.getLookAngle().scale(0.8)).subtract(0, p.getEyeHeight(), 0);
        }
        com.jjkmod.server.Fx.send(p.level(), ParticleTypes.PORTAL, p.getX(), p.getY() + 1, p.getZ(), 30, 0.3, 0.6, 0.3, 0.2);
        p.teleportTo(dest.x, dest.y, dest.z);
        p.resetFallDistance();
        return true;
    }

    private static boolean summon(ServerPlayer p, Effect e) {
        ServerLevel level = p.level();
        int count = Math.max(1, (int) e.num("count", 1));
        int ticks = (int) (e.num("seconds", 20) * 20);
        String mob = e.str("mob", "wolf");
        LivingEntity aggressor = p.getLastHurtMob() != null && p.getLastHurtMob().isAlive() ? p.getLastHurtMob() : p.getLastHurtByMob();
        for (int i = 0; i < count; i++) {
            Mob m = "golem".equals(mob) ? EntityType.IRON_GOLEM.create(level, EntitySpawnReason.MOB_SUMMONED)
                    : EntityType.WOLF.create(level, EntitySpawnReason.MOB_SUMMONED);
            if (m == null) return false;
            double ang = i * Math.PI * 2 / count;
            m.snapTo(p.getX() + Math.cos(ang) * 1.5, p.getY(), p.getZ() + Math.sin(ang) * 1.5, p.getYRot(), 0f);
            if (m instanceof Wolf w) w.tame(p);
            if (m instanceof IronGolem g) g.setPlayerCreated(true);
            m.setCustomName(Component.literal(e.str("name", "Summon")));
            m.addTag(SUMMON_TAG);
            m.addTag(ownerTag(p));
            if (aggressor != null && aggressor != p && !isAlly(p, aggressor)) m.setTarget(aggressor);
            // Track BEFORE adding: the join-level guard removes untracked summons (stale ones after a restart).
            ServerAbilities.trackSummon(m, level, level.getGameTime() + ticks);
            level.addFreshEntity(m);
            com.jjkmod.server.Fx.send(level, ParticleTypes.LARGE_SMOKE, m.getX(), m.getY() + 0.5, m.getZ(), 15, 0.4, 0.5, 0.4, 0.02);
        }
        return true;
    }

    private static boolean swap(ServerPlayer p, Effect e) {
        LivingEntity t = lookTarget(p, e.num("range", 32));
        if (t == null) return false;
        Vec3 a = p.position(), b = t.position();
        float ya = p.getYRot();
        p.teleportTo(b.x, b.y, b.z);
        t.teleportTo(a.x, a.y, a.z);
        p.setYRot(ya);
        com.jjkmod.server.Fx.send(p.level(), ParticleTypes.CLOUD, a.x, a.y + 1, a.z, 10, 0.3, 0.5, 0.3, 0.02);
        com.jjkmod.server.Fx.send(p.level(), ParticleTypes.CLOUD, b.x, b.y + 1, b.z, 10, 0.3, 0.5, 0.3, 0.02);
        p.level().playSound(null, b.x, b.y, b.z, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.8f, 1.6f);
        return true;
    }

    private static boolean conjure(ServerPlayer p, Effect e) {
        ServerLevel level = p.level();
        BlockState state = switch (e.str("block", "stone")) {
            case "ice" -> ModContent.CONJURED_ICE.get().defaultBlockState();
            case "roots" -> ModContent.CONJURED_ROOTS.get().defaultBlockState();
            case "veil" -> ModContent.BARRIER_VEIL.get().defaultBlockState();
            default -> ModContent.CONJURED_STONE.get().defaultBlockState();
        };
        int ticks = (int) (e.num("seconds", 10) * 20);
        List<BlockPos> positions = new ArrayList<>();
        String shape = e.str("shape", "wall");
        if ("cage".equals(shape)) {
            LivingEntity t = lookTarget(p, e.num("range", 16));
            if (t == null) return false;
            BlockPos c = t.blockPosition();
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) for (int dy = 0; dy <= 2; dy++) {
                boolean inner = dx == 0 && dz == 0 && dy < 2;
                if (!inner) positions.add(c.offset(dx, dy, dz));
            }
        } else {
            Vec3 at = "look".equals(e.str("at", "look")) ? lookPoint(p, e.num("range", 4)) : p.position();
            Direction facing = p.getDirection();
            Direction side = facing.getClockWise();
            BlockPos base = BlockPos.containing(at);
            int half = (int) e.num("size", 5) / 2;
            for (int dx = -half; dx <= half; dx++) for (int dy = 0; dy < 3; dy++) positions.add(base.relative(side, dx).above(dy));
        }
        int placed = 0;
        for (BlockPos pos : positions) {
            if (!level.isLoaded(pos) || !level.getBlockState(pos).isAir()) continue;
            if (!level.mayInteract(p, pos) || !p.mayBuild()) continue;
            if (level.setBlock(pos, state, Block.UPDATE_ALL)) {
                level.scheduleTick(pos, state.getBlock(), Math.max(1, ticks));
                placed++;
            }
        }
        if (placed == 0) p.displayClientMessage(Component.translatable("jjkmod.cast.barrier_blocked"), true);
        return placed > 0;
    }

    /** A lightning strike that never sets fire to blocks: visual bolt plus our own damage. */
    static void lightning(ServerLevel level, Entity owner, Vec3 at, float damage) {
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level, EntitySpawnReason.TRIGGERED);
        if (bolt != null) {
            bolt.snapTo(at.x, at.y, at.z);
            bolt.setVisualOnly(true);
            level.addFreshEntity(bolt);
        }
        for (LivingEntity t : enemiesNear(level, owner, at, 2.5)) {
            dealDamage(level, owner, t, damage);
            t.igniteForSeconds(2);
        }
    }

    // ------------------------------------------------------------------ projectile callbacks

    public static void projectileImpact(ServerLevel level, CursedProjectile proj, Entity owner, Effect e, LivingEntity t) {
        if (owner == null) return;
        impact(level, owner, owner, e, t, proj.position().subtract(proj.getDeltaMovement()));
    }

    public static void projectileBurst(ServerLevel level, CursedProjectile proj, Entity owner, Effect e, Vec3 at) {
        if (owner == null) return;
        if (e.num("radius", 0) > 0) area(level, owner, e, at, true);
        if (e.num("explode", 0) > 0) level.explode(proj, at.x, at.y, at.z, (float) e.num("explode", 1), Level.ExplosionInteraction.NONE);
        burst(level, e, at, 12, 0.3);
    }

    public static void trail(ServerLevel level, Effect e, double x, double y, double z) {
        com.jjkmod.server.Fx.send(level, dust(e), x, y, z, 2, 0.05, 0.05, 0.05, 0);
        ParticleOptions extra = extraParticle(e);
        if (extra != null) com.jjkmod.server.Fx.send(level, extra, x, y, z, 1, 0.05, 0.05, 0.05, 0.01);
    }

    // ------------------------------------------------------------------ shared helpers

    /** Damage, statuses, fire/freeze and knockback on one target. */
    static void impact(ServerLevel level, Entity owner, Entity direct, Effect e, LivingEntity t, Vec3 origin) {
        float dmg = (float) e.num("damage", 0);
        if (e.has("percentMaxHealth")) dmg += (float) (t.getMaxHealth() * e.num("percentMaxHealth", 0));
        if (t instanceof Monster && e.has("bonusVsCurses")) dmg *= (float) e.num("bonusVsCurses", 1);
        if (dmg > 0) dealDamage(level, owner, t, dmg);
        for (Effect.Status s : e.statuses()) addStatus(owner, t, s);
        if (e.has("fire")) t.igniteForSeconds((float) e.num("fire", 3));
        if (e.has("freeze")) {
            t.setTicksFrozen(Math.max(t.getTicksFrozen(), 140));
            addStatus(owner, t, new Effect.Status("minecraft:slowness", e.num("freeze", 2), 3));
        }
        if (e.has("lift")) addStatus(owner, t, new Effect.Status("minecraft:levitation", e.num("lift", 1), 1));
        double k = e.num("knockback", 0);
        if (k != 0) {
            Vec3 dir = t.position().subtract(origin);
            dir = new Vec3(dir.x, 0, dir.z);
            if (dir.lengthSqr() < 1e-4) dir = owner.getLookAngle();
            dir = dir.normalize();
            t.setDeltaMovement(t.getDeltaMovement().add(dir.scale(k * 0.6)).add(0, Math.abs(k) * 0.15, 0));
            t.hurtMarked = true;
        }
    }

    static void dealDamage(ServerLevel level, Entity owner, LivingEntity t, float amount) {
        var src = owner instanceof ServerPlayer sp ? level.damageSources().playerAttack(sp)
                : owner instanceof LivingEntity le ? level.damageSources().mobAttack(le) : level.damageSources().magic();
        boolean prev = dealingTechniqueDamage;
        dealingTechniqueDamage = true;
        try {
            t.hurtServer(level, src, amount);
        } finally {
            dealingTechniqueDamage = prev;
        }
    }

    static void addStatus(Entity source, LivingEntity t, Effect.Status s) {
        Identifier id = Identifier.tryParse(s.id());
        if (id == null) return;
        BuiltInRegistries.MOB_EFFECT.get(id).ifPresent(h ->
                t.addEffect(new MobEffectInstance(h, (int) Math.round(s.seconds() * 20), s.amp()), source));
    }

    private static void selfDamage(ServerPlayer p, Effect e) {
        double self = e.num("selfDamage", 0);
        if (self > 0 && !p.isCreative()) p.hurtServer(p.level(), p.level().damageSources().magic(), (float) self);
    }

    /** Living things near {@code center} that aren't the owner or the owner's allies. */
    static List<LivingEntity> enemiesNear(ServerLevel level, Entity owner, Vec3 center, double radius) {
        AABB box = new AABB(center, center).inflate(radius);
        return level.getEntitiesOfClass(LivingEntity.class, box,
                t -> t != owner && t.isAlive() && t.position().distanceTo(center) <= radius + t.getBbWidth() && !isAlly(owner, t));
    }

    public static String ownerTag(Entity owner) {
        return "jjkmod_owner_" + owner.getUUID();
    }

    /** The owner's own summons and tamed animals are never hit by the owner's techniques. */
    public static boolean isAlly(Entity owner, Entity target) {
        if (owner == null || target == null) return false;
        if (target == owner) return true;
        if (target.getTags().contains(ownerTag(owner))) return true;
        return target instanceof TamableAnimal ta && owner instanceof LivingEntity le && ta.isOwnedBy(le);
    }

    /** The living entity under the crosshair (blocks stop the ray), or null. */
    public static LivingEntity lookTarget(ServerPlayer p, double range) {
        Vec3 from = p.getEyePosition();
        Vec3 to = blockClip(p, from, from.add(p.getLookAngle().scale(range)));
        AABB box = new AABB(from, to).inflate(1.0);
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (LivingEntity t : p.level().getEntitiesOfClass(LivingEntity.class, box, t -> t != p && t.isAlive() && !isAlly(p, t))) {
            Optional<Vec3> hit = t.getBoundingBox().inflate(0.3).clip(from, to);
            if (hit.isPresent()) {
                double dd = hit.get().distanceToSqr(from);
                if (dd < bestDist) {
                    bestDist = dd;
                    best = t;
                }
            }
        }
        return best;
    }

    /** Where the player is looking, stopped by blocks, within {@code range}. */
    public static Vec3 lookPoint(ServerPlayer p, double range) {
        Vec3 from = p.getEyePosition();
        return blockClip(p, from, from.add(p.getLookAngle().scale(range)));
    }

    private static Vec3 blockClip(Entity p, Vec3 from, Vec3 to) {
        BlockHitResult r = p.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        return r.getType() == HitResult.Type.MISS ? to : r.getLocation();
    }

    // ------------------------------------------------------------------ particles

    private static int color(Effect e) {
        return switch (e.str("color", "white")) {
            case "blue" -> 0x3A7BFF;
            case "red" -> 0xFF2A2A;
            case "purple" -> 0xA040FF;
            case "orange" -> 0xFF8A1F;
            case "green" -> 0x4CC94C;
            case "black" -> 0x151515;
            case "gray" -> 0x9A9A9A;
            case "brown" -> 0x7A5230;
            case "aqua" -> 0x3FE0E0;
            case "pink" -> 0xFF77C8;
            case "yellow" -> 0xFFE040;
            case "gold" -> 0xFFC830;
            case "ice" -> 0xBFEFFF;
            default -> 0xF0F0F0;
        };
    }

    static DustParticleOptions dust(Effect e) {
        return new DustParticleOptions(color(e), 1.2f);
    }

    private static ParticleOptions extraParticle(Effect e) {
        return switch (e.str("extra", "")) {
            case "flame" -> ParticleTypes.FLAME;
            case "snowflake" -> ParticleTypes.SNOWFLAKE;
            case "splash" -> ParticleTypes.SPLASH;
            case "bubble" -> ParticleTypes.BUBBLE_POP;
            case "cloud" -> ParticleTypes.CLOUD;
            case "sweep" -> ParticleTypes.SWEEP_ATTACK;
            case "spore" -> ParticleTypes.SPORE_BLOSSOM_AIR;
            case "end_rod" -> ParticleTypes.END_ROD;
            case "spark" -> ParticleTypes.ELECTRIC_SPARK;
            case "lava" -> ParticleTypes.LAVA;
            case "ink" -> ParticleTypes.SQUID_INK;
            case "poof" -> ParticleTypes.POOF;
            case "explosion" -> ParticleTypes.EXPLOSION;
            default -> null;
        };
    }

    static void burst(ServerLevel level, Effect e, Vec3 at, int count, double spread) {
        com.jjkmod.server.Fx.send(level, dust(e), at.x, at.y, at.z, count, spread, spread, spread, 0.02);
    }

    static void trailLine(ServerLevel level, Effect e, Vec3 from, Vec3 to) {
        Vec3 d = to.subtract(from);
        int steps = Math.max(1, (int) (d.length() * 2));
        for (int i = 0; i <= steps; i++) {
            Vec3 pt = from.add(d.scale(i / (double) steps));
            com.jjkmod.server.Fx.send(level, dust(e), pt.x, pt.y, pt.z, 1, 0.02, 0.02, 0.02, 0);
        }
        ParticleOptions extra = extraParticle(e);
        if (extra != null) com.jjkmod.server.Fx.send(level, extra, to.x, to.y, to.z, 6, 0.2, 0.2, 0.2, 0.02);
    }
}
