package com.jjkmod.content;

import com.jjkmod.core.ability.Adaptation;
import com.jjkmod.core.energy.CursedEnergy;
import com.jjkmod.server.ServerMahoraga;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Mahoraga (spec 6). Appears calm for the Choosing Ritual (no AI, can't be hurt) while the wheel turns. If patience
 * runs out it fights its summoner: it adapts to repeated attacks of the same kind (capped, never invulnerable outside
 * Creative), and its weakness is variety (the first hit of a new kind does +25%). The heavy slam is telegraphed for 1 s.
 * Never saved.
 */
public class MahoragaBoss extends Zombie {
    private final Adaptation adaptation = new Adaptation();
    private boolean hostile;
    private CursedEnergy.Mode mode = CursedEnergy.Mode.SURVIVAL;
    private int slamCooldown = 120;
    private int windup = -1;

    public MahoragaBoss(EntityType<? extends Zombie> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    public boolean hostile() { return hostile; }

    /** Calm ritual presence. */
    public void calm() {
        hostile = false;
        setNoAi(true);
        setInvulnerable(true);
    }

    /** Patience ran out: fight the summoner. */
    public void enrage(CursedEnergy.Mode mode, double health) {
        this.mode = mode;
        hostile = true;
        setNoAi(false);
        setInvulnerable(false);
        var hp = getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
        if (hp != null) hp.setBaseValue(health);
        setHealth((float) health);
        adaptation.reset();
        playSound(SoundEvents.WARDEN_ROAR, 3f, 0.8f);
    }

    public ServerPlayer summoner() {
        var owner = Owners.get(this);
        return owner != null && level().getServer() != null ? level().getServer().getPlayerList().getPlayer(owner) : null;
    }

    @Override
    public void tick() {
        super.tick();
        if (level() instanceof ServerLevel sl && tickCount % 3 == 0) {
            // The wheel above its head turns (gold dust ring).
            double a = tickCount * 0.15;
            double y = getY() + getBbHeight() + 0.4;
            for (int i = 0; i < 8; i++) {
                double t = a + i * Math.PI / 4;
                com.jjkmod.server.Fx.send(sl, new DustParticleOptions(0xE8B830, 1.2f), getX() + Math.cos(t) * 0.9, y, getZ() + Math.sin(t) * 0.9, 1, 0, 0, 0, 0);
            }
        }
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        ServerPlayer p = summoner();
        if (p == null || !hostile) {
            if (p == null) discard();
            return;
        }
        setTarget(p);
        super.customServerAiStep(level);
        double dist = distanceTo(p);
        if (windup > 0) {
            windup--;
            getNavigation().stop();
            com.jjkmod.server.Fx.send(level, ParticleTypes.ELECTRIC_SPARK, getX(), getY() + 1, getZ(), 10, 1, 0.2, 1, 0.1);
            if (windup == 0) {
                com.jjkmod.server.Fx.send(level, ParticleTypes.EXPLOSION, getX(), getY() + 0.2, getZ(), 6, 2, 0.1, 2, 0);
                playSound(SoundEvents.GENERIC_EXPLODE.value(), 2f, 0.6f);
                for (LivingEntity t : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(4), e -> e != this)) {
                    if (!Owners.mayTarget(this, t)) continue;
                    t.hurtServer(level, damageSources().mobAttack(this), 12f);
                    Vec3 push = t.position().subtract(position()).normalize().scale(1.2);
                    t.setDeltaMovement(push.x, 0.5, push.z);
                    t.hurtMarked = true;
                }
                slamCooldown = 160;
            }
        } else if (--slamCooldown <= 0 && dist < 5) {
            windup = 20;
            playSound(SoundEvents.BELL_BLOCK, 3f, 0.5f);
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (!hostile || isInvulnerable()) return false;
        Entity attacker = source.getEntity();
        if (attacker instanceof net.minecraft.world.entity.player.Player && !Owners.mayBeHurtBy(this, attacker)) return false;
        String kind = source.typeHolder().unwrapKey().map(k -> k.identifier().toString()).orElse(source.getMsgId());
        boolean fresh = adaptation.resistance(kind) == 0;
        double red = adaptation.onHit(kind, level.getGameTime(), mode, 1.0);
        float dealt = amount * (float) (1 - red) * (fresh ? 1.25f : 1f);
        if (red > 0) {
            com.jjkmod.server.Fx.send(level, new DustParticleOptions(0xFFD040, 1.6f), getX(), getY() + getBbHeight() + 0.4, getZ(), 12, 0.6, 0.05, 0.6, 0);
            playSound(SoundEvents.BELL_RESONATE, 1f, 1.4f); // the wheel turns: it is adapting
        }
        boolean hurt = super.hurtServer(level, source, dealt);
        if (hurt && isDeadOrDying()) ServerMahoraga.onDefeated(this, attacker);
        return hurt;
    }

    public double resistanceTo(String kind) {
        return adaptation.resistance(kind);
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return hostile && Owners.mayTarget(this, target) && super.canAttack(target);
    }

    @Override protected boolean isSunSensitive() { return false; }
    @Override protected boolean convertsInWater() { return false; }
    @Override public boolean removeWhenFarAway(double d) { return false; }
    @Override public boolean isBaby() { return false; }
}
