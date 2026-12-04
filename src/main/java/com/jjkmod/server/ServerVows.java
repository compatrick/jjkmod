package com.jjkmod.server;

import com.jjkmod.JjkMod;
import com.jjkmod.core.energy.CursedEnergy;
import com.jjkmod.core.spin.ProgressionData;
import com.jjkmod.core.vow.VowRules;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Binding Vows on the server (spec 18): learning, swearing, breaking and their effects. Rules: {@link VowRules}. */
public final class ServerVows {
    private ServerVows() {}

    static final Identifier GLASS_HEALTH = Identifier.fromNamespaceAndPath(JjkMod.MODID, "vow_glass_cannon");

    public static void register(IEventBus gameBus) {
        gameBus.addListener(ServerVows::onPlayerTick);
        gameBus.addListener(ServerVows::onDamage);
    }

    static boolean creative(CursedEnergy.Mode mode) {
        return mode == CursedEnergy.Mode.CREATIVE;
    }

    /** A vow scroll. Returns whether the scroll should be used up. */
    public static boolean learn(ServerPlayer p, String id) {
        VowRules.Learn r = VowRules.learn(ServerProgression.data(p), id, ServerProgression.energyMode(p) == CursedEnergy.Mode.CREATIVE);
        p.displayClientMessage(Component.translatable("jjkmod.vow.learn." + r.name().toLowerCase(), Component.translatable("jjkmod.vow." + id)), false);
        if (r == VowRules.Learn.LEARNED) {
            p.level().playSound(null, p.blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 1f, 0.7f);
            ServerProgression.sync(p);
        }
        return r == VowRules.Learn.LEARNED;
    }

    public static VowRules.Result swear(ServerPlayer p, String id) {
        return swearAs(p, id, ServerProgression.energyMode(p));
    }

    public static VowRules.Result swearAs(ServerPlayer p, String id, CursedEnergy.Mode mode) {
        ProgressionData d = ServerProgression.data(p);
        long now = ServerAbilities.now(p);
        VowRules.Result r = VowRules.swear(d, id, mode, now);
        message(p, "swear", r, id, d, now);
        if (r == VowRules.Result.OK) {
            p.level().playSound(null, p.blockPosition(), SoundEvents.RESPAWN_ANCHOR_SET_SPAWN, SoundSource.PLAYERS, 1f, 0.6f);
            ServerVoice.play(p, "vow_sworn");
            JjkMod.LOGGER.info("{} swore the Binding Vow {}{}", p.getGameProfile().name(), id, creative(mode) ? " (Creative test)" : "");
            applyAttributes(p, d, creative(mode));
            ServerProgression.sync(p);
        }
        return r;
    }

    public static VowRules.Result breakVow(ServerPlayer p, String id) {
        return breakAs(p, id, ServerProgression.energyMode(p));
    }

    public static VowRules.Result breakAs(ServerPlayer p, String id, CursedEnergy.Mode mode) {
        ProgressionData d = ServerProgression.data(p);
        long now = ServerAbilities.now(p);
        VowRules.Result r = VowRules.breakVow(d, id, mode, now);
        message(p, "break", r, id, d, now);
        if (r == VowRules.Result.OK) {
            p.level().playSound(null, p.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1f, 0.5f);
            ServerVoice.play(p, "vow_broken");
            JjkMod.LOGGER.info("{} broke the Binding Vow {}{}", p.getGameProfile().name(), id, creative(mode) ? " (Creative test)" : "");
            applyAttributes(p, d, creative(mode));
            ServerProgression.sync(p);
        }
        return r;
    }

    private static void message(ServerPlayer p, String action, VowRules.Result r, String id, ProgressionData d, long now) {
        long seconds = switch (r) {
            case LOCKED -> (d.vowLockUntil - now + 19) / 20;
            case TOO_SOON -> (VowRules.holdLeft(d, id, now) + 19) / 20;
            default -> 0;
        };
        p.displayClientMessage(Component.translatable("jjkmod.vow." + action + "." + r.name().toLowerCase(),
                Component.translatable("jjkmod.vow." + id), seconds), r != VowRules.Result.OK);
    }

    /**
     * Glass Cannon halves max health through an attribute modifier. Raising max health back never heals (vanilla
     * keeps current health), and lowering it clamps health down: the cost can't be dodged by toggling.
     */
    static void applyAttributes(ServerPlayer p, ProgressionData d, boolean creative) {
        var attr = p.getAttribute(Attributes.MAX_HEALTH);
        if (attr == null) return;
        double factor = VowRules.maxHealthFactor(d, creative);
        boolean want = factor != 1;
        boolean has = attr.getModifier(GLASS_HEALTH) != null;
        if (want && !has) {
            attr.addPermanentModifier(new AttributeModifier(GLASS_HEALTH, factor - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
        } else if (!want && has) {
            attr.removeModifier(GLASS_HEALTH);
        }
    }

    private static void onPlayerTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p.tickCount % 20 != 0) return;
        applyAttributes(p, ServerProgression.data(p), ServerProgression.energyMode(p) == CursedEnergy.Mode.CREATIVE);
    }

    /** Glass Cannon and Last Stand raise the damage the vow holder deals (melee, abilities, projectiles they own). */
    private static void onDamage(LivingIncomingDamageEvent e) {
        if (!(e.getSource().getEntity() instanceof ServerPlayer p) || p == e.getEntity()) return;
        double m = damageMultiplier(p, ServerProgression.energyMode(p));
        if (m != 1) e.setAmount((float) (e.getAmount() * m));
    }

    public static double damageMultiplier(ServerPlayer p, CursedEnergy.Mode mode) {
        float max = p.getMaxHealth();
        double frac = max <= 0 ? 1 : p.getHealth() / max;
        return VowRules.damageMultiplier(ServerProgression.data(p), creative(mode), frac);
    }
}
