package com.jjkmod.content;

import com.jjkmod.core.challenge.TojiChallenge;
import com.jjkmod.registry.ModContent;
import com.jjkmod.server.ServerAbilities;
import com.jjkmod.server.ServerToji;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Toji, the Honored One challenge boss (spec 7). Never saved (a challenge never outlives its session); only fights
 * and can only be hurt by his challenger. The challenge state machine lives in {@link ServerToji}.
 *
 * <ul>
 *   <li>100-75%: rapid punches and kicks, dashes, sidestep dodges.</li>
 *   <li>75-50%: Breaking Infinity. Inverted Spear (pierces and interrupts Infinity), Chain of a Thousand Miles
 *       (pulls from range) and Split Soul Katana (armor-piercing). Every heavy strike is telegraphed for 1 s.</li>
 * </ul>
 */
public class TojiBoss extends Zombie {
    private static final Identifier SPEED = Identifier.fromNamespaceAndPath("jjkmod", "toji_phase");

    private int dashCooldown = 40;
    private int heavyCooldown = 80;
    private int windup = -1;
    private int chainCooldown = 100;
    private boolean katanaNext;

    public TojiBoss(EntityType<? extends Zombie> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    public ServerPlayer challenger() {
        var owner = Owners.get(this);
        return owner != null && level().getServer() != null ? level().getServer().getPlayerList().getPlayer(owner) : null;
    }

    public TojiChallenge.Phase phase() {
        return TojiChallenge.phase(getHealth() / getMaxHealth());
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        ServerPlayer p = challenger();
        if (p == null) {
            discard();
            return;
        }
        if (isNoAi()) return;
        setTarget(p);
        super.customServerAiStep(level);
        boolean breaking = phase() == TojiChallenge.Phase.BREAKING_INFINITY;
        var speed = getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.addOrUpdateTransientModifier(new AttributeModifier(SPEED, breaking ? 0.6 : 0.4, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        if (breaking && getMainHandItem().isEmpty()) {
            setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModContent.INVERTED_SPEAR.get()));
            p.displayClientMessage(Component.translatable("jjkmod.toji.phase2"), false);
            com.jjkmod.server.ServerVoice.play(p, "toji_phase2");
            playSound(SoundEvents.ANVIL_PLACE, 1f, 0.6f);
        }
        double dist = distanceTo(p);
        // Dash in.
        if (--dashCooldown <= 0 && dist > 5 && dist < 20) {
            Vec3 dir = p.position().subtract(position()).normalize();
            setDeltaMovement(dir.x * 1.6, 0.25, dir.z * 1.6);
            com.jjkmod.server.Fx.send(level, ParticleTypes.CLOUD, getX(), getY() + 0.2, getZ(), 8, 0.2, 0, 0.2, 0.05);
            dashCooldown = breaking ? 35 : 50;
        }
        if (!breaking) return;
        // Chain of a Thousand Miles: pull a distant challenger in.
        if (--chainCooldown <= 0 && dist > 7 && dist < 18 && hasLineOfSight(p)) {
            Vec3 pull = position().subtract(p.position()).normalize().scale(1.4);
            p.setDeltaMovement(pull.x, 0.35, pull.z);
            p.hurtMarked = true;
            com.jjkmod.server.Fx.send(level, ParticleTypes.CRIT, p.getX(), p.getY() + 1, p.getZ(), 20, 0.3, 0.5, 0.3, 0.2);
            playSound(SoundEvents.CHAIN_PLACE, 2f, 0.6f);
            chainCooldown = 120;
        }
        // Telegraphed heavy strike: 1 s windup (sound + particles), then a lunge.
        if (windup > 0) {
            windup--;
            com.jjkmod.server.Fx.send(level, ParticleTypes.ENCHANTED_HIT, getX(), getY() + 1.2, getZ(), 4, 0.4, 0.4, 0.4, 0.05);
            getNavigation().stop();
            if (windup == 0) {
                Vec3 dir = p.position().subtract(position()).normalize();
                setDeltaMovement(dir.x * 2.2, 0.2, dir.z * 2.2);
                if (dist < 5) heavyHit(level, p);
                heavyCooldown = 90;
            }
        } else if (--heavyCooldown <= 0 && dist < 8) {
            windup = 20;
            playSound(SoundEvents.TRIDENT_RIPTIDE_1.value(), 1.5f, 0.6f);
        }
    }

    private void heavyHit(ServerLevel level, ServerPlayer p) {
        katanaNext = !katanaNext;
        if (katanaNext) {
            // Split Soul Katana: ignores armor.
            p.hurtServer(level, damageSources().indirectMagic(this, this), 8f);
            playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.5f, 0.7f);
        } else {
            // Inverted Spear: pierces and interrupts Infinity.
            ServerAbilities.interruptInfinity(p, TojiChallenge.infinityInterruptTicks(ServerToji.mode(p)));
            p.hurtServer(level, damageSources().mobAttack(this), 10f);
            com.jjkmod.server.Fx.send(level, ParticleTypes.ENCHANTED_HIT, p.getX(), p.getY() + 1, p.getZ(), 16, 0.3, 0.4, 0.3, 0.1);
        }
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        boolean hit = super.doHurtTarget(level, target);
        if (hit && target instanceof ServerPlayer p && getMainHandItem().is(ModContent.INVERTED_SPEAR.get())) {
            ServerAbilities.interruptInfinity(p, TojiChallenge.infinityInterruptTicks(ServerToji.mode(p)));
        }
        return hit;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (isInvulnerable()) return false;
        Entity attacker = source.getEntity();
        if (attacker instanceof net.minecraft.world.entity.player.Player && !Owners.mayBeHurtBy(this, attacker)) return false;
        // Sidestep dodge (physical phase).
        if (phase() == TojiChallenge.Phase.PHYSICAL && attacker != null && getRandom().nextFloat() < 0.2f) {
            Vec3 side = attacker.position().subtract(position()).normalize().cross(new Vec3(0, 1, 0)).scale(getRandom().nextBoolean() ? 1.2 : -1.2);
            setDeltaMovement(side.x, 0.2, side.z);
            com.jjkmod.server.Fx.send(level, ParticleTypes.CLOUD, getX(), getY() + 0.5, getZ(), 6, 0.2, 0.2, 0.2, 0.02);
            return false;
        }
        if (!ServerToji.mayBeDamaged(this)) return false; // he waits (untouchable) outside the fight
        if (ServerToji.challenger(this) && getHealth() - amount <= getMaxHealth() * 0.5f) {
            // He only falls to the 200% Purple: the blow that would cross half health stops exactly there.
            setHealth(getMaxHealth() * 0.5f);
            ServerToji.onBossHurt(this);
            return true;
        }
        boolean hurt = super.hurtServer(level, source, amount);
        if (hurt) ServerToji.onBossHurt(this);
        return hurt;
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return Owners.mayTarget(this, target) && super.canAttack(target);
    }

    @Override protected boolean isSunSensitive() { return false; }
    @Override protected boolean convertsInWater() { return false; }
    @Override public boolean removeWhenFarAway(double d) { return false; }
    @Override public boolean isBaby() { return false; }

    public void freeze(boolean frozen) {
        setNoAi(frozen);
        setInvulnerable(frozen);
        if (frozen) {
            setDeltaMovement(Vec3.ZERO);
            getNavigation().stop();
            windup = -1;
        }
    }

    public static void effects(LivingEntity e) {
        e.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 1_000_000, 0, true, false));
    }
}
