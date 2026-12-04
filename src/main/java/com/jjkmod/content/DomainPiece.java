package com.jjkmod.content;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * The visible set piece of an active Domain Expansion (Phase 9): an inert, unsaved marker at the domain's centre,
 * facing the way the caster faced. Clients draw the domain's model for its kind (see DomainPieceModels); being an
 * entity, it reaches every nearby player through normal tracking. The server removes it when the domain ends, and it
 * removes itself if its domain no longer exists (e.g. after a restart, since it is never saved).
 */
public class DomainPiece extends Entity {
    private static final EntityDataAccessor<String> KIND = SynchedEntityData.defineId(DomainPiece.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Float> RADIUS = SynchedEntityData.defineId(DomainPiece.class, EntityDataSerializers.FLOAT);

    /** Server side: asks whether this piece still belongs to an active domain. Set by ServerDomains. */
    public static java.util.function.Predicate<DomainPiece> stillActive = p -> true;

    public DomainPiece(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public void setup(String kind, float radius) {
        entityData.set(KIND, kind);
        entityData.set(RADIUS, radius);
    }

    public String kind() {
        return entityData.get(KIND);
    }

    public float radius() {
        return entityData.get(RADIUS);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(KIND, "");
        b.define(RADIUS, 16f);
    }

    @Override
    public void tick() {
        if (!level().isClientSide() && !stillActive.test(this)) discard();
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double d) {
        return d < 192 * 192; // it is as big as the domain, not its tiny hitbox
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {}

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {}
}
