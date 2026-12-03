package com.jjkmod.registry;

import com.jjkmod.JjkMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Phase 9: the mod's own sound events, each with a subtitle (accessibility). {@code assets/jjkmod/sounds.json} maps
 * each one to a fitting vanilla sound for now; original or licensed voice lines and effects (spec 19) replace those
 * entries without any code change.
 */
public final class ModSounds {
    private ModSounds() {}

    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, JjkMod.MODID);

    public static final DeferredHolder<SoundEvent, SoundEvent> DOMAIN_EXPAND = event("domain_expand");
    public static final DeferredHolder<SoundEvent, SoundEvent> DOMAIN_SHATTER = event("domain_shatter");
    public static final DeferredHolder<SoundEvent, SoundEvent> PURPLE_CHARGE = event("purple_charge");
    public static final DeferredHolder<SoundEvent, SoundEvent> PURPLE_RELEASE = event("purple_release");
    public static final DeferredHolder<SoundEvent, SoundEvent> VESSEL_HEARTBEAT = event("vessel_heartbeat");
    public static final DeferredHolder<SoundEvent, SoundEvent> MAHORAGA_WHEEL = event("mahoraga_wheel");
    public static final DeferredHolder<SoundEvent, SoundEvent> TOJI_ARRIVES = event("toji_arrives");
    public static final DeferredHolder<SoundEvent, SoundEvent> GOD_AWAKENS = event("god_awakens");

    private static DeferredHolder<SoundEvent, SoundEvent> event(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(JjkMod.MODID, name)));
    }

    public static void register(IEventBus modBus) {
        SOUNDS.register(modBus);
    }
}
