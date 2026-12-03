package com.jjkmod.content;

import com.jjkmod.registry.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;
import net.minecraft.tags.DamageTypeTags;
import org.jspecify.annotations.Nullable;

/**
 * Disaster Curses (spec 17): Special Grade enemies with telegraphed abilities and a weakness each. Only spawned by
 * Special/Calamity missions (or commands), never as random ambushes. Proposed tuning D-062.
 *
 * <ul>
 *   <li>Jogo (fire, meteor): fire-immune; fireballs; a meteor marked on the ground 1.5 s before it lands.
 *       Weak to water: hurt while wet.</li>
 *   <li>Dagon (water, summons): calls lesser curses; stronger in water. Weak on dry land (slower).</li>
 *   <li>Hanami (plants, defense): heavy armor, regenerates in daylight, roots its target after a warning.
 *       Weak to fire (double fire damage).</li>
 *   <li>Mahito (soul): touches wound the soul (armor-piercing + wither), transfigures lesser curses.
 *       Weak to the Split Soul Katana (double damage).</li>
 * </ul>
 */
public class DisasterCurse extends CursedSpirit {
    public enum Kind { JOGO, DAGON, HANAMI, MAHITO }

    private final Kind kind;
    private int abilityTimer = 60;
    private int telegraph = -1;
    private Vec3 telegraphAt;

    public DisasterCurse(EntityType<? extends Zombie> type, Level level, Kind kind) {
        super(type, level, false);
        this.kind = kind;
    }

    public Kind kind() { return kind; }

    @Override
    public int grade() {
        return 0; // Special Grade (curse rewards +500)
    }

    @Override
    public void setGrade(int grade) {
        var hp = getAttribute(Attributes.MAX_HEALTH);
        var armor = getAttribute(Attributes.ARMOR);
        var dmg = getAttribute(Attributes.ATTACK_DAMAGE);
        if (hp != null) hp.setBaseValue(switch (kind) { case HANAMI -> 220; case MAHITO -> 160; default -> 180; });
        if (armor != null) armor.setBaseValue(kind == Kind.HANAMI ? 14 : 6);
        if (dmg != null) dmg.setBaseValue(kind == Kind.MAHITO ? 7 : 9);
        setHealth(getMaxHealth());
        setCustomName(Component.translatable("entity.jjkmod." + kind.name().toLowerCase()));
        setPersistenceRequired();
    }

    @Override
    public @Nullable SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason,
                                                 @Nullable SpawnGroupData data) {
        SpawnGroupData out = super.finalizeSpawn(level, difficulty, reason, data);
        setGrade(0);
        return out;
    }

    @Override
    public void tick() {
        super.tick();
        if (tickCount == 1 && !level().isClientSide() && getMaxHealth() < 100) setGrade(0); // after loading
    }

    @Override
    public boolean fireImmune() {
        return kind == Kind.JOGO || super.fireImmune();
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        LivingEntity target = getTarget();
        // Passive traits and weaknesses.
        switch (kind) {
            case JOGO -> { if (isInWaterOrRain() && tickCount % 20 == 0) hurtServer(level, damageSources().drown(), 2f); }
            case DAGON -> {
                if (isInWater()) {
                    addEffect(new MobEffectInstance(MobEffects.SPEED, 40, 1, true, false));
                    addEffect(new MobEffectInstance(MobEffects.STRENGTH, 40, 0, true, false));
                } else {
                    addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 0, true, false));
                }
            }
            case HANAMI -> { if (level.isBrightOutside() && level.canSeeSky(blockPosition()) && tickCount % 40 == 0) heal(2f); }
            case MAHITO -> { }
        }
        // Telegraphed ability resolving.
        if (telegraph > 0) {
            telegraph--;
            if (telegraphAt != null) com.jjkmod.server.Fx.send(level, ParticleTypes.FLAME, telegraphAt.x, telegraphAt.y + 0.1, telegraphAt.z, 6, 1.2, 0, 1.2, 0);
            if (telegraph == 0) resolve(level, target);
            return;
        }
        if (target == null || !target.isAlive() || --abilityTimer > 0) return;
        double dist = distanceTo(target);
        switch (kind) {
            case JOGO -> {
                if (getRandom().nextFloat() < 0.35f) {
                    telegraphAt = target.position();
                    telegraph = 30;
                    playSound(SoundEvents.BLAZE_AMBIENT, 2f, 0.5f);
                    abilityTimer = 200;
                } else if (dist < 24) {
                    for (int i = 0; i < 3; i++) {
                        Vec3 dir = target.getEyePosition().subtract(getEyePosition()).normalize()
                                .add(getRandom().nextGaussian() * 0.05, 0, getRandom().nextGaussian() * 0.05);
                        SmallFireball f = new SmallFireball(level, this, dir);
                        f.setPos(getX(), getEyeY() - 0.2, getZ());
                        level.addFreshEntity(f);
                    }
                    playSound(SoundEvents.BLAZE_SHOOT, 1f, 0.8f);
                    abilityTimer = 80;
                }
            }
            case DAGON -> {
                summonLesser(level, 2);
                playSound(SoundEvents.ELDER_GUARDIAN_CURSE, 1f, 1.2f);
                abilityTimer = 220;
            }
            case HANAMI -> {
                if (dist < 16) {
                    telegraphAt = target.position();
                    telegraph = 20;
                    playSound(SoundEvents.ROOTED_DIRT_BREAK, 2f, 0.6f);
                }
                abilityTimer = 140;
            }
            case MAHITO -> {
                summonLesser(level, 1);
                playSound(SoundEvents.ZOMBIE_VILLAGER_CONVERTED, 1f, 0.7f);
                abilityTimer = 240;
            }
        }
    }

    private void resolve(ServerLevel level, @Nullable LivingEntity target) {
        if (telegraphAt == null) return;
        Vec3 at = telegraphAt;
        telegraphAt = null;
        if (kind == Kind.JOGO) {
            // Meteor: a fiery blast where it was marked; no terrain damage.
            level.explode(this, at.x, at.y, at.z, 2.5f, true, Level.ExplosionInteraction.NONE);
            com.jjkmod.server.Fx.send(level, ParticleTypes.LAVA, at.x, at.y + 1, at.z, 30, 1.5, 1, 1.5, 0.1);
        } else if (kind == Kind.HANAMI && target != null && target.position().distanceTo(at) < 2.5) {
            target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 4));
            BlockPos base = target.blockPosition();
            for (BlockPos p : new BlockPos[]{base.north(), base.south(), base.east(), base.west()}) {
                if (level.getBlockState(p).isAir()) {
                    level.setBlockAndUpdate(p, ModContent.CONJURED_ROOTS.get().defaultBlockState());
                    level.scheduleTick(p, ModContent.CONJURED_ROOTS.get(), 60);
                }
            }
        }
    }

    private void summonLesser(ServerLevel level, int count) {
        long nearby = level.getEntitiesOfClass(CursedSpirit.class, getBoundingBox().inflate(16), e -> !(e instanceof DisasterCurse)).size();
        for (int i = 0; i < count && nearby + i < 4; i++) {
            CursedSpirit c = ModContent.CURSED_SPIRIT.get().create(level, EntitySpawnReason.MOB_SUMMONED);
            if (c == null) return;
            c.snapTo(getX() + getRandom().nextInt(5) - 2, getY(), getZ() + getRandom().nextInt(5) - 2, 0, 0);
            c.setGrade(4);
            var owner = Owners.get(this);
            if (owner != null) Owners.set(c, owner);
            level.addFreshEntity(c);
            com.jjkmod.server.Fx.send(level, ParticleTypes.SOUL, c.getX(), c.getY() + 1, c.getZ(), 12, 0.3, 0.6, 0.3, 0.02);
        }
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        boolean hit = super.doHurtTarget(level, target);
        if (hit && target instanceof LivingEntity t) {
            if (kind == Kind.MAHITO) {
                t.hurtServer(level, damageSources().indirectMagic(this, this), 3f); // the soul, not the body
                t.addEffect(new MobEffectInstance(MobEffects.WITHER, 60, 0), this);
            } else if (kind == Kind.JOGO) {
                t.igniteForSeconds(4);
            }
        }
        return hit;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (kind == Kind.HANAMI && source.is(DamageTypeTags.IS_FIRE)) amount *= 2;
        if (kind == Kind.MAHITO && source.getEntity() instanceof LivingEntity a
                && a.getMainHandItem().is(ModContent.SPLIT_SOUL_KATANA.get())) amount *= 2;
        return super.hurtServer(level, source, amount);
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    protected void playStepSound(BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        if (kind != Kind.DAGON) super.playStepSound(pos, state);
    }

    public static void sound(Entity e, net.minecraft.sounds.SoundEvent s) {
        e.level().playSound(null, e.getX(), e.getY(), e.getZ(), s, SoundSource.HOSTILE, 1f, 1f);
    }
}
