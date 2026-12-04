package com.jjkmod.server;

import com.jjkmod.JjkMod;
import com.jjkmod.core.advancement.AdvancementRules;
import com.jjkmod.core.energy.CursedEnergy;
import com.jjkmod.core.innate.Innate;
import com.jjkmod.core.innate.InnateRoster;
import com.jjkmod.core.vessel.VesselRules;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.advancements.CriterionTrigger;
import net.minecraft.advancements.criterion.ContextAwarePredicate;
import net.minecraft.advancements.criterion.EntityPredicate;
import net.minecraft.advancements.criterion.SimpleCriterionTrigger;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;
import java.util.Optional;

/**
 * The Jujutsu VR advancement tab (spec 19), driven by one custom trigger, {@code jjkmod:event}, whose condition names
 * the advancement. See {@link AdvancementRules} for which advancements exist and how each is earned.
 */
public final class ServerAdvancements {
    private ServerAdvancements() {}

    public static final class EventTrigger extends SimpleCriterionTrigger<EventTrigger.Instance> {
        @Override
        public Codec<Instance> codec() {
            return Instance.CODEC;
        }

        public void trigger(ServerPlayer p, String event) {
            this.trigger(p, i -> i.event().equals(event));
        }

        public record Instance(Optional<ContextAwarePredicate> player, String event) implements SimpleCriterionTrigger.SimpleInstance {
            public static final Codec<Instance> CODEC = RecordCodecBuilder.create(b -> b.group(
                    EntityPredicate.ADVANCEMENT_CODEC.optionalFieldOf("player").forGetter(Instance::player),
                    Codec.STRING.fieldOf("event").forGetter(Instance::event)
            ).apply(b, Instance::new));
        }
    }

    private static final DeferredRegister<CriterionTrigger<?>> TRIGGERS = DeferredRegister.create(Registries.TRIGGER_TYPE, JjkMod.MODID);
    public static final DeferredHolder<CriterionTrigger<?>, EventTrigger> EVENT = TRIGGERS.register("event", EventTrigger::new);

    public static void register(IEventBus modBus, IEventBus gameBus) {
        TRIGGERS.register(modBus);
        gameBus.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) {
                fire(p, "root");
                checkState(p);
            }
        });
    }

    /** Fires the trigger (no rules applied). */
    static void fire(ServerPlayer p, String event) {
        EVENT.get().trigger(p, event);
    }

    /** A moment advancement, outside Creative only. */
    public static void award(ServerPlayer p, String event) {
        awardAs(p, event, ServerProgression.energyMode(p));
    }

    /** A moment advancement with an explicit mode (GameTests: mock players are always Creative). */
    public static boolean awardAs(ServerPlayer p, String event, CursedEnergy.Mode mode) {
        if (mode == CursedEnergy.Mode.CREATIVE || event == null) return false;
        fire(p, event);
        return true;
    }

    /** Awards every state advancement the player's earned profile qualifies for. Cheap; done on login and each sync. */
    public static void checkState(ServerPlayer p) {
        var d = ServerProgression.data(p);
        List<String> ids = InnateRoster.defaults().all().stream().map(Innate::id).toList();
        for (String ev : AdvancementRules.earnedFromState(d, ids, VesselRules.fingersEaten(d, false))) fire(p, ev);
    }

    /**
     * "Natural Talent": the client reports a recognised hand sign (only sent from the gesture route). It counts only if
     * the sign is for something this player has EARNED: a learned technique or an ability of an owned innate.
     */
    public static boolean onSign(ServerPlayer p, String id) {
        return onSignAs(p, id, ServerProgression.energyMode(p));
    }

    public static boolean onSignAs(ServerPlayer p, String id, CursedEnergy.Mode mode) {
        if (mode == CursedEnergy.Mode.CREATIVE) return false;
        var d = ServerProgression.data(p);
        boolean earned = d.learned.contains(id) || com.jjkmod.core.ability.AbilityRoster.defaults().get(id)
                .map(a -> d.owned.contains(a.innate())).orElse(false);
        if (earned) fire(p, "natural_talent");
        return earned;
    }

    public static Identifier id(String name) {
        return Identifier.fromNamespaceAndPath(JjkMod.MODID, "jujutsu/" + name);
    }
}
