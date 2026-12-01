package com.jjkmod.content;

import com.jjkmod.core.ability.Effect;
import com.jjkmod.server.AbilityEngine;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Generic technique projectile: no gravity, carries its ability's effect parameters, draws a coloured particle trail,
 * damages/affects what it hits. Never saved (registered with noSave), so stray projectiles can't survive a restart.
 */
public class CursedProjectile extends ThrowableProjectile {
    private Effect effect;
    private int life = 60;
    private final Set<UUID> hit = new HashSet<>();

    public CursedProjectile(EntityType<? extends CursedProjectile> type, Level level) {
        super(type, level);
    }

    public CursedProjectile configure(Effect effect, int lifeTicks) {
        this.effect = effect;
        this.life = lifeTicks;
        return this;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    @Override
    protected double getDefaultGravity() {
        return effect != null && effect.bool("gravity") ? 0.03 : 0.0;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel sl)) return;
        if (effect == null || --life <= 0) {
            discard();
            return;
        }
        AbilityEngine.trail(sl, effect, getX(), getY(), getZ());
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        Entity owner = getOwner();
        if (target == owner || hit.contains(target.getUUID())) return false;
        if (owner != null && AbilityEngine.isAlly(owner, target)) return false;
        return super.canHitEntity(target);
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        if (!(level() instanceof ServerLevel sl) || effect == null) return;
        Entity target = result.getEntity();
        hit.add(target.getUUID());
        if (target instanceof LivingEntity living) AbilityEngine.projectileImpact(sl, this, getOwner(), effect, living);
        if (!effect.bool("pierce")) {
            AbilityEngine.projectileBurst(sl, this, getOwner(), effect, position());
            discard();
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        if (level() instanceof ServerLevel sl && effect != null) {
            AbilityEngine.projectileBurst(sl, this, getOwner(), effect, result.getLocation());
        }
        discard();
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
    }
}
