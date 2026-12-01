package com.jjkmod.content;

import net.minecraft.network.chat.Component;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * A cursed spirit (spec 17). Grade 4 to 1, chosen at spawn and stored as an entity tag; stronger grades have more health
 * and damage. Finger Bearers are always Grade 1 and carry one of Sukuna's fingers. Uses the zombie body as a
 * placeholder until Phase 9 models; curses don't burn in daylight, don't convert in water, and are never babies.
 */
public class CursedSpirit extends Zombie {
    public static final String GRADE_TAG = "jjkmod_curse_grade_";
    private final boolean fingerBearer;

    public CursedSpirit(EntityType<? extends Zombie> type, Level level) {
        this(type, level, false);
    }

    protected CursedSpirit(EntityType<? extends Zombie> type, Level level, boolean fingerBearer) {
        super(type, level);
        this.fingerBearer = fingerBearer;
    }

    public static CursedSpirit fingerBearer(EntityType<? extends Zombie> type, Level level) {
        return new CursedSpirit(type, level, true);
    }

    public boolean isFingerBearer() { return fingerBearer; }

    /** 4..1 (lower is stronger), read from the persisted tag. */
    public int grade() {
        for (int g = 1; g <= 4; g++) if (getTags().contains(GRADE_TAG + g)) return g;
        return fingerBearer ? 1 : 4;
    }

    public void setGrade(int grade) {
        for (int g = 1; g <= 4; g++) removeTag(GRADE_TAG + g);
        addTag(GRADE_TAG + grade);
        double mult = switch (grade) { case 1 -> 4.0; case 2 -> 2.5; case 3 -> 1.6; default -> 1.0; };
        var hp = getAttribute(Attributes.MAX_HEALTH);
        var dmg = getAttribute(Attributes.ATTACK_DAMAGE);
        Identifier id = Identifier.fromNamespaceAndPath("jjkmod", "curse_grade");
        if (hp != null) hp.addOrUpdateTransientModifier(new AttributeModifier(id, mult - 1, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        if (dmg != null) dmg.addOrUpdateTransientModifier(new AttributeModifier(id, mult - 1, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        setHealth(getMaxHealth());
        setCustomName(Component.translatable(fingerBearer ? "entity.jjkmod.finger_bearer.named" : "entity.jjkmod.cursed_spirit.named", grade));
    }

    @Override
    public @Nullable SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason,
                                                 @Nullable SpawnGroupData data) {
        SpawnGroupData out = super.finalizeSpawn(level, difficulty, reason, data);
        setBaby(false);
        if (fingerBearer) {
            setGrade(1);
        } else {
            float r = getRandom().nextFloat();
            setGrade(r < 0.6f ? 4 : r < 0.9f ? 3 : r < 0.98f ? 2 : 1);
        }
        return out;
    }

    /** Re-apply grade modifiers after loading (transient modifiers aren't saved). */
    @Override
    public void tick() {
        super.tick();
        if (tickCount == 1 && !level().isClientSide()) {
            var hp = getAttribute(Attributes.MAX_HEALTH);
            if (hp != null && !hp.hasModifier(Identifier.fromNamespaceAndPath("jjkmod", "curse_grade"))) {
                float frac = getHealth() / Math.max(1f, getMaxHealth());
                setGrade(grade());
                setHealth(getMaxHealth() * frac);
            }
        }
    }

    @Override
    public boolean canAttack(net.minecraft.world.entity.LivingEntity target) {
        return Owners.mayTarget(this, target) && super.canAttack(target);
    }

    @Override
    public boolean hurtServer(net.minecraft.server.level.ServerLevel level, net.minecraft.world.damagesource.DamageSource source, float amount) {
        if (!Owners.mayBeHurtBy(this, source.getEntity())) return false; // a mission's curses belong to its owner
        return super.hurtServer(level, source, amount);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        // Mission curses from an encounter that no longer exists (relog, cancel, restart) clean themselves up.
        if (!level().isClientSide() && tickCount % 100 == 7 && com.jjkmod.server.ServerMissions.isStale(this)) discard();
    }

    @Override
    protected boolean isSunSensitive() {
        return false;
    }

    @Override
    protected boolean convertsInWater() {
        return false;
    }
}
