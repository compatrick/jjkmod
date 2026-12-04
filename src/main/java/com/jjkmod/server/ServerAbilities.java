package com.jjkmod.server;

import com.jjkmod.JjkMod;
import com.jjkmod.core.ability.Ability;
import com.jjkmod.core.ability.AbilityRoster;
import com.jjkmod.core.ability.AbilityService;
import com.jjkmod.core.ability.Adaptation;
import com.jjkmod.core.ability.Effect;
import com.jjkmod.core.ability.Forms;
import com.jjkmod.core.ability.HitCharges;
import com.jjkmod.core.energy.CursedEnergy;
import com.jjkmod.core.innate.InnateRoster;
import com.jjkmod.core.spin.ProgressionData;
import com.jjkmod.core.spin.ProgressionService;
import com.jjkmod.network.Payloads;
import com.jjkmod.registry.ModContent;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingUseTotemEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Innate abilities, transformations, Heavenly Restriction and cursed tools on the server (spec sections 4-8, 14, 15).
 * One cast pipeline for every input route; all state changes happen here.
 */
public final class ServerAbilities {
    private ServerAbilities() {}

    public static final AbilityService SERVICE = new AbilityService(AbilityRoster.defaults(), Forms.defaults(), InnateRoster.defaults());
    private static final int CAST_RATE_TICKS = 4;

    /** Transient per-player combat states (reset on death/logout). */
    private static final class States {
        final HitCharges invert = new HitCharges();
        final HitCharges empowered = new HitCharges();
        long infinityUntil;
        double infinityAmount;
        long jackpotUntil;
        long weaponUntil;
        double weaponAmount;
        boolean weaponFire;
        long adaptBoostUntil;
        long revealUntil;
        double revealRadius;
        UUID markTarget;
        long markUntil;
        long lastCast;
        long infinityBlockedUntil;
        final Adaptation adaptation = new Adaptation();
        String appliedSignature = "";
    }

    private static final Map<UUID, States> states = new HashMap<>();
    /** Summoned entity -> expiry game tick. */
    private static final Map<UUID, Long> summons = new HashMap<>();
    private static final Map<UUID, ServerLevel> summonLevels = new HashMap<>();

    public static void register(IEventBus gameBus) {
        gameBus.addListener(ServerAbilities::onPlayerTick);
        gameBus.addListener(ServerAbilities::onServerTick);
        gameBus.addListener(ServerAbilities::onIncoming);
        gameBus.addListener(ServerAbilities::onDamagePre);
        gameBus.addListener(ServerAbilities::onAttack);
        gameBus.addListener(ServerAbilities::onTotem);
        gameBus.addListener(ServerAbilities::onDeath);
        gameBus.addListener(ServerAbilities::onJoin);
        gameBus.addListener((PlayerEvent.PlayerLoggedInEvent e) -> { if (e.getEntity() instanceof ServerPlayer p) applyStats(p, true); });
        gameBus.addListener((PlayerEvent.PlayerRespawnEvent e) -> { if (e.getEntity() instanceof ServerPlayer p) applyStats(p, true); });
        gameBus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> states.remove(e.getEntity().getUUID()));
    }

    private static States st(Entity p) {
        return states.computeIfAbsent(p.getUUID(), k -> new States());
    }

    static long now(ServerPlayer p) {
        return p.level().getServer().overworld().getGameTime();
    }

    // ------------------------------------------------------------------ casting

    public static AbilityService.Check cast(ServerPlayer p, String id) {
        long now = now(p);
        States s = st(p);
        if (now - s.lastCast < CAST_RATE_TICKS) return AbilityService.Check.COOLDOWN;
        s.lastCast = now;
        return castAs(p, id, ServerProgression.energyMode(p), false);
    }

    /** The cast pipeline with explicit mode (GameTests use it; no rate limit). */
    public static AbilityService.Check castAs(ServerPlayer p, String id, CursedEnergy.Mode mode, boolean viaCopy) {
        if (ServerToji.interceptCast(p, id)) return AbilityService.Check.OK; // the challenge's free 200% Purple
        ProgressionData d = ServerProgression.data(p);
        boolean practice = TrainingManager.inSession(p);
        long now = now(p);
        AbilityService.Check check = SERVICE.check(d, id, mode, practice, now, viaCopy);
        String name = SERVICE.roster().get(id).map(Ability::name).orElse(id);
        if (check != AbilityService.Check.OK) {
            Long ready = d.cooldowns.get(id);
            p.displayClientMessage(Component.translatable("jjkmod.ability." + check.name().toLowerCase(), name,
                    ready == null ? 0 : Math.max(0, (ready - now + 19) / 20)), true);
            return check;
        }
        Ability a = SERVICE.roster().get(id).orElseThrow();
        boolean jackpot = st(p).jackpotUntil > now; // jackpot: no cursed energy drain
        CursedEnergy.Mode prevMode = castingMode;
        castingMode = mode;
        boolean ran;
        try {
            ran = AbilityEngine.run(p, a);
        } finally {
            castingMode = prevMode;
        }
        if (!ran) return AbilityService.Check.UNKNOWN;
        double max = ServerProgression.SERVICE.maxEnergy(d, mode == CursedEnergy.Mode.CREATIVE);
        if (!jackpot) SERVICE.commit(d, id, mode, practice, now, max, viaCopy ? AbilityService.COPY_MULTIPLIER : 1.0);
        else if (!practice && mode != CursedEnergy.Mode.CREATIVE) {
            long cd = SERVICE.cooldownTicks(a, mode);
            if (cd > 0) d.cooldowns.put(id, now + cd);
        }
        TrainingManager.onAbilityCast(p, id);
        p.displayClientMessage(Component.translatable("jjkmod.cast.ok", name), true);
        ServerProgression.sync(p);
        return check;
    }

    /** The mode of the cast in progress (explicit in GameTests), else the player's own mode. */
    static CursedEnergy.Mode currentMode(ServerPlayer p) {
        return castingMode != null ? castingMode : ServerProgression.energyMode(p);
    }

    /** Mode of the cast currently running (so Mimicry uses the same rules as the cast that triggered it). */
    private static CursedEnergy.Mode castingMode;

    /** Copy's Mimicry: casts the stored ability at 1.5x cost. */
    static boolean castCopy(ServerPlayer p) {
        ProgressionData d = ServerProgression.data(p);
        if (d.copySlot == null) {
            p.displayClientMessage(Component.translatable("jjkmod.ability.copy_empty"), true);
            return false;
        }
        Ability a = SERVICE.roster().get(d.copySlot).orElse(null);
        if (a == null) return false;
        CursedEnergy.Mode mode = castingMode != null ? castingMode : ServerProgression.energyMode(p);
        AbilityService.Check c = SERVICE.check(d, a.id(), mode, TrainingManager.inSession(p), now(p), true);
        if (c != AbilityService.Check.OK) {
            p.displayClientMessage(Component.translatable("jjkmod.ability." + c.name().toLowerCase(), a.name(), 0), true);
            return false;
        }
        if (!AbilityEngine.run(p, a)) return false;
        double max = ServerProgression.SERVICE.maxEnergy(d, mode == CursedEnergy.Mode.CREATIVE);
        // Mimicry's own cost is 0; the copied ability's cost x1.5 is paid here. Its cooldown is the copied one's.
        if (mode != CursedEnergy.Mode.CREATIVE && !TrainingManager.inSession(p)) {
            CursedEnergy.trySpend(d, SERVICE.cost(a, mode, AbilityService.COPY_MULTIPLIER), max, mode);
            d.cooldowns.put(a.id(), now(p) + SERVICE.cooldownTicks(a, mode));
        }
        return true;
    }

    // ------------------------------------------------------------------ requests from the client

    public static void handleRequest(ServerPlayer p, String action, String arg) {
        ProgressionData d = ServerProgression.data(p);
        boolean creative = p.isCreative();
        switch (action) {
            case "cast" -> cast(p, arg);
            case "channel" -> {
                // God of Jujutsu nested wheel: choose which innate to channel.
                if (SERVICE.godEquipped(d, creative) && InnateRoster.defaults().contains(arg) && !AbilityService.GOD.equals(arg)) {
                    d.godChannel = arg;
                    ServerProgression.sync(p);
                }
            }
            case "channel_off" -> {
                // God of Jujutsu's second channel: the off hand's innate ("none" clears it).
                if (SERVICE.godEquipped(d, creative)) {
                    if ("none".equals(arg)) d.godChannelOff = null;
                    else if (InnateRoster.defaults().contains(arg) && !AbilityService.GOD.equals(arg)) d.godChannelOff = arg;
                    ServerProgression.sync(p);
                }
            }
            case "set_copy" -> {
                if (SERVICE.canStoreInCopy(d, arg, creative)) {
                    d.copySlot = arg;
                    ServerProgression.sync(p);
                }
            }
            case "restriction" -> toggleRestriction(p);
            case "revert_form" -> revertForm(p);
            case "fx_prefs" -> Fx.setPrefs(p, com.jjkmod.core.fx.FxRules.Prefs.decode(arg));
            case "awaken" -> awaken(p, arg);
            case "eat_finger" -> ServerVessel.eat(p, ServerProgression.energyMode(p), com.jjkmod.core.spin.Rng.secure());
            case "extract" -> ServerVessel.extract(p);
            case "purple200" -> { if (!ServerToji.interceptCast(p, "purple200")) ServerPurple.trigger(p, false); }
            case "mission_accept" -> ServerMissions.accept(p, arg);
            case "mission_cancel" -> ServerMissions.cancel(p);
            case "hardcore_accept" -> ServerHardcore.accept(p);
            case "innate_tutorial" -> TrainingManager.startInnate(p, SERVICE.activeInnate(d, creative));
            case "vow_swear" -> ServerVows.swear(p, arg);
            case "vow_break" -> ServerVows.breakVow(p, arg);
            case "sign" -> ServerAdvancements.onSign(p, arg);
            default -> { }
        }
    }

    /** Uses the Heavenly Restriction scroll: permanent unlock (consumed only on a real unlock). */
    public static ProgressionService.RestrictionUnlock useRestrictionScroll(ServerPlayer p, boolean creative) {
        var r = ServerProgression.SERVICE.unlockRestriction(ServerProgression.data(p), creative);
        p.displayClientMessage(Component.translatable("jjkmod.restriction.scroll_" + r.name().toLowerCase()), false);
        if (r == ProgressionService.RestrictionUnlock.UNLOCKED) {
            p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8f, 0.8f);
            ServerProgression.sync(p);
        }
        return r;
    }

    /** Creative-only awakening of God of Jujutsu or Fox Spirit (creator request). */
    public static boolean awaken(ServerPlayer p, String innate) {
        ProgressionData d = ServerProgression.data(p);
        if (!ServerProgression.SERVICE.creativeAwaken(d, innate, p.isCreative())) return false;
        if (AbilityService.GOD.equals(innate)) {
            PacketHelper.send(p, new Payloads.DivineScene("awaken"));
            ServerVoice.play(p, "divine_awaken");
            p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1f, 0.6f);
        }
        JjkMod.LOGGER.info("{} awakened {} (Creative test only)", p.getGameProfile().name(), innate);
        ServerProgression.sync(p);
        return true;
    }

    // ------------------------------------------------------------------ states

    static boolean applyState(ServerPlayer p, Effect e) {
        States s = st(p);
        long now = now(p);
        long until = now + (long) (e.num("seconds", 10) * 20);
        switch (e.str("key", "")) {
            case "invert" -> s.invert.grant((int) e.num("hits", 3), until, 1);
            case "empowered" -> s.empowered.grant((int) e.num("hits", 1), until, e.num("amount", 1.5));
            case "infinity" -> {
                if (s.infinityBlockedUntil > now) {
                    p.displayClientMessage(Component.translatable("jjkmod.ability.infinity_broken", (s.infinityBlockedUntil - now + 19) / 20), true);
                    return false;
                }
                s.infinityUntil = until;
                s.infinityAmount = e.num("amount", 0.9);
            }
            case "flame_weapon", "edge" -> {
                s.weaponUntil = until;
                s.weaponAmount = e.num("amount", 3);
                s.weaponFire = e.str("key", "").equals("flame_weapon");
            }
            case "adapt_boost" -> s.adaptBoostUntil = until;
            case "jackpot_roll" -> {
                boolean win = p.getRandom().nextDouble() < e.num("chance", 0.125);
                if (win) {
                    s.jackpotUntil = until;
                    p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, (int) (until - now), 2));
                    p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, (int) (until - now), 0));
                    p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1f, 1f);
                    p.displayClientMessage(Component.translatable("jjkmod.ability.jackpot"), false);
                } else {
                    p.displayClientMessage(Component.translatable("jjkmod.ability.no_jackpot"), true);
                }
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    static void mark(ServerPlayer owner, LivingEntity target, int seconds) {
        States s = st(owner);
        s.markTarget = target.getUUID();
        s.markUntil = now(owner) + seconds * 20L;
        target.addEffect(new MobEffectInstance(MobEffects.GLOWING, seconds * 20, 0), owner);
    }

    static void reveal(ServerPlayer p, double radius, int ticks) {
        States s = st(p);
        s.revealUntil = now(p) + ticks;
        s.revealRadius = radius;
    }

    /** Extinguishes active techniques and beneficial effects (Technique Extinguishment, Judgment, Inverted Spear). */
    public static void cleanse(LivingEntity t) {
        t.getActiveEffects().stream().filter(i -> i.getEffect().value().isBeneficial()).map(MobEffectInstance::getEffect)
                .toList().forEach(t::removeEffect);
        States s = states.get(t.getUUID());
        if (s != null) {
            s.infinityUntil = 0;
            s.weaponUntil = 0;
            s.invert.clear();
            s.empowered.clear();
            s.jackpotUntil = 0;
        }
        if (t instanceof ServerPlayer sp) ServerTechniques.cancelStates(sp);
    }

    /** The Inverted Spear broke Infinity: it drops now and can't be re-cast for {@code ticks} (spec 7: 3/5/8 s). */
    public static void interruptInfinity(ServerPlayer p, int ticks) {
        States s = st(p);
        s.infinityUntil = 0;
        s.infinityBlockedUntil = now(p) + ticks;
    }

    public static boolean infinityActive(Entity p) {
        States s = states.get(p.getUUID());
        return s != null && p instanceof ServerPlayer sp && s.infinityUntil > now(sp);
    }

    // ------------------------------------------------------------------ forms

    /** Toggles a transformation; "none" (or the current form) reverts. */
    /**
     * Jujutsu Menu > End transformation: leaving a form never depends on re-making a hard sign. Overload still can't
     * be ended early (spec 5), and Hardcore's Full God cooldown still starts.
     */
    public static boolean revertForm(ServerPlayer p) {
        ProgressionData d = ServerProgression.data(p);
        if (d.form == null) return false;
        if (d.overloadUntil > now(p)) {
            p.displayClientMessage(Component.translatable("jjkmod.ability.overloaded"), true);
            return false;
        }
        return toggleForm(p, "none");
    }

    static boolean toggleForm(ServerPlayer p, String form) {
        ProgressionData d = ServerProgression.data(p);
        if ("none".equals(form) || form.equals(d.form)) {
            if (d.form == null) return false;
            String old = d.form;
            d.form = null;
            fullGodEnded(p, d, old);
            // Form effects that are refreshed while the form lasts end with it (fox night vision lasts 15 s otherwise).
            if (Forms.defaults().get(old).map(Forms.Form::nightVision).orElse(false)) p.removeEffect(MobEffects.NIGHT_VISION);
            p.displayClientMessage(Component.translatable("jjkmod.form.reverted", Forms.defaults().get(old).map(Forms.Form::name).orElse(old)), true);
        } else {
            if (Forms.defaults().get(form).isEmpty()) return false;
            d.form = form;
            d.formSince = now(p);
            p.displayClientMessage(Component.translatable("jjkmod.form.entered", Forms.defaults().get(form).get().name()), true);
            com.jjkmod.server.Fx.send(p.level(), ParticleTypes.LARGE_SMOKE, p.getX(), p.getY() + 1, p.getZ(), 30, 0.4, 0.8, 0.4, 0.02);
        }
        applyStats(p, true);
        // Always tell the client: its HUD and menus read the form (a revert from the menu used to leave it showing fox).
        ServerProgression.sync(p);
        return true;
    }

    // ------------------------------------------------------------------ heavenly restriction

    public static boolean toggleRestriction(ServerPlayer p) {
        return toggleRestrictionAs(p, ServerProgression.energyMode(p));
    }

    /** Switch with an explicit mode (GameTests use it). Needs the scroll unlock outside Creative (D-043). */
    public static boolean toggleRestrictionAs(ServerPlayer p, CursedEnergy.Mode mode) {
        ProgressionData d = ServerProgression.data(p);
        long now = now(p);
        if (!ServerProgression.SERVICE.canSwitchRestriction(d, mode == CursedEnergy.Mode.CREATIVE)) {
            p.displayClientMessage(Component.translatable("jjkmod.restriction.locked"), true);
            return false;
        }
        if (d.restrictionReadyAt > now && mode != CursedEnergy.Mode.CREATIVE) {
            p.displayClientMessage(Component.translatable("jjkmod.restriction.cooldown", (d.restrictionReadyAt - now + 19) / 20), true);
            return false;
        }
        d.restricted = !d.restricted;
        if (d.restricted) d.form = null; // cursed forms end; restriction buffs and cursed powers never combine
        d.restrictionReadyAt = now + Forms.defaults().restrictionCooldownSeconds(mode) * 20L;
        // No health/energy/cooldown reset: stored energy and cooldowns are untouched (spec 14).
        p.displayClientMessage(Component.translatable(d.restricted ? "jjkmod.restriction.on" : "jjkmod.restriction.off"), false);
        applyStats(p, true);
        ServerProgression.sync(p);
        return true;
    }

    // ------------------------------------------------------------------ stats (attribute modifiers)

    private static Identifier mod(String name) {
        return Identifier.fromNamespaceAndPath(JjkMod.MODID, "trait_" + name);
    }

    /** Applies form or restriction stats. Idempotent; transient modifiers are re-applied on login/respawn/changes. */
    public static void applyStats(ServerPlayer p, boolean force) {
        ProgressionData d = ServerProgression.data(p);
        CursedEnergy.Mode mode = ServerProgression.energyMode(p);
        Forms forms = Forms.defaults();
        Forms.Stats s = Forms.Stats.NONE;
        double scale = 1.0;
        if (d.restricted) s = forms.restriction(mode);
        else if (d.form != null) {
            var f = forms.get(d.form);
            if (f.isPresent()) {
                s = f.get().stats(mode);
                scale = f.get().scale();
            }
        }
        boolean god = SERVICE.godEquipped(d, p.isCreative()) && !d.restricted;
        com.jjkmod.core.divine.GodRules.Stats gs = god ? com.jjkmod.core.divine.GodRules.stats(mode, com.jjkmod.core.divine.GodRules.mortal(d)) : null;
        String sig = d.restricted + "|" + d.form + "|" + mode + "|" + god + "|" + d.ascension;
        States st = st(p);
        if (!force && sig.equals(st.appliedSignature)) return;
        st.appliedSignature = sig;
        set(p, Attributes.MOVEMENT_SPEED, "speed", s.speedMultiplier() - 1, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        set(p, Attributes.JUMP_STRENGTH, "jump", s.jumpBlocks() > 0 ? Forms.jumpStrengthFor(s.jumpBlocks()) - 0.42 : 0, AttributeModifier.Operation.ADD_VALUE);
        set(p, Attributes.SAFE_FALL_DISTANCE, "safe_fall", s.fallReduction() >= 1 ? 1000 : s.jumpBlocks(), AttributeModifier.Operation.ADD_VALUE);
        set(p, Attributes.FALL_DAMAGE_MULTIPLIER, "fall", -Math.min(1, s.fallReduction()), AttributeModifier.Operation.ADD_VALUE);
        set(p, Attributes.MAX_HEALTH, "health", s.extraHealth(), AttributeModifier.Operation.ADD_VALUE);
        set(p, Attributes.ATTACK_DAMAGE, "attack", s.extraAttack(), AttributeModifier.Operation.ADD_VALUE);
        set(p, Attributes.ARMOR, "armor", s.extraArmor(), AttributeModifier.Operation.ADD_VALUE);
        set(p, Attributes.SCALE, "scale", scale - 1, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        // God of Jujutsu (spec 9): hearts and attack while equipped (finite energy and cooldowns still apply).
        set(p, Attributes.MAX_HEALTH, "god_health", gs == null ? 0 : (gs.hearts() - 10) * 2.0, AttributeModifier.Operation.ADD_VALUE);
        set(p, Attributes.ATTACK_DAMAGE, "god_attack", gs == null ? 0 : gs.attackMultiplier() - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
    }

    private static void set(ServerPlayer p, Holder<Attribute> attr, String name, double amount, AttributeModifier.Operation op) {
        AttributeInstance inst = p.getAttribute(attr);
        if (inst == null) return;
        if (Math.abs(amount) < 1e-9) inst.removeModifier(mod(name));
        else inst.addOrUpdateTransientModifier(new AttributeModifier(mod(name), amount, op));
    }

    /** Current form's restriction attack multiplier (Heavenly Restriction physical damage). */
    private static double restrictionAttackMultiplier(ServerPlayer p) {
        ProgressionData d = ServerProgression.data(p);
        return d.restricted ? Forms.defaults().restriction(ServerProgression.energyMode(p)).attackMultiplier() : 1.0;
    }

    // ------------------------------------------------------------------ summons

    static void trackSummon(Entity e, ServerLevel level, long expiry) {
        summons.put(e.getUUID(), expiry);
        summonLevels.put(e.getUUID(), level);
    }

    /** Summons don't survive restarts: any tagged summon not tracked this session is removed when it loads. */
    private static void onJoin(EntityJoinLevelEvent e) {
        if (!e.getLevel().isClientSide() && e.getEntity().getTags().contains(AbilityEngine.SUMMON_TAG)
                && !summons.containsKey(e.getEntity().getUUID())) {
            e.setCanceled(true);
        }
    }

    private static void onServerTick(ServerTickEvent.Post e) {
        if (summons.isEmpty()) return;
        long now = e.getServer().overworld().getGameTime();
        Iterator<Map.Entry<UUID, Long>> it = summons.entrySet().iterator();
        while (it.hasNext()) {
            var en = it.next();
            ServerLevel lvl = summonLevels.get(en.getKey());
            Entity ent = lvl == null ? null : lvl.getEntity(en.getKey());
            if (ent == null || !ent.isAlive() || now >= en.getValue()) {
                if (ent != null) {
                    com.jjkmod.server.Fx.send(lvl, ParticleTypes.LARGE_SMOKE, ent.getX(), ent.getY() + 0.5, ent.getZ(), 12, 0.3, 0.4, 0.3, 0.02);
                    ent.discard();
                }
                summonLevels.remove(en.getKey());
                it.remove();
            }
        }
    }

    // ------------------------------------------------------------------ ticking

    private static void onPlayerTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        ProgressionData d = ServerProgression.data(p);
        long now = now(p);
        States s = st(p);
        if (now % 10 == 0) applyStats(p, false);
        CursedEnergy.Mode mode = ServerProgression.energyMode(p);

        if (d.form != null) {
            Forms.Form f = Forms.defaults().get(d.form).orElse(null);
            if (f == null) {
                d.form = null;
            } else {
                int dur = f.duration(mode);
                if ("god".equals(d.form) && mode == CursedEnergy.Mode.HARDCORE) {
                    dur = com.jjkmod.core.divine.GodRules.stats(mode, com.jjkmod.core.divine.GodRules.mortal(d)).fullFormSeconds();
                }
                if (dur > 0 && now - d.formSince > dur * 20L) toggleForm(p, "none");
                if (f.nightVision() && now % 40 == 0) p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 300, 0, true, false));
                if (f.regenAtFingers() >= 0 && SERVICE.fingers(d, p.isCreative()) >= f.regenAtFingers() && now % 40 == 0) {
                    p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, 0, true, false)); // RCT benefit
                }
                if (now % 10 == 0) {
                    com.jjkmod.server.Fx.send(p.level(), new net.minecraft.core.particles.DustParticleOptions(formColor(f), 1.0f),
                            p.getX(), p.getY() + 1.2, p.getZ(), 3, 0.3, 0.5, 0.3, 0);
                }
            }
        }
        if (s.infinityUntil > now && now % 5 == 0) {
            com.jjkmod.server.Fx.send(p.level(), ParticleTypes.END_ROD, p.getX(), p.getY() + 1, p.getZ(), 2, 0.6, 0.8, 0.6, 0);
        }
        if (s.revealUntil > now && now % 20 == 0) {
            for (LivingEntity t : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(s.revealRadius),
                    t -> t instanceof net.minecraft.world.entity.monster.Monster && t.isAlive())) {
                com.jjkmod.server.Fx.send(p.level(), p, ParticleTypes.SOUL_FIRE_FLAME, true, true, t.getX(), t.getY() + t.getBbHeight() + 0.4, t.getZ(), 5, 0.1, 0.2, 0.1, 0.01);
            }
        }
        if (s.markTarget != null) {
            if (s.markUntil <= now) s.markTarget = null;
            else {
                Entity t = p.level().getEntity(s.markTarget);
                if (t instanceof LivingEntity lt && lt.distanceTo(p) > 10) {
                    // Love Rendezvous: marked targets can't stray more than 10 blocks.
                    Vec3 pull = p.position().subtract(lt.position()).normalize().scale(0.6);
                    lt.setDeltaMovement(lt.getDeltaMovement().add(pull));
                    lt.hurtMarked = true;
                }
            }
        }
        if (s.jackpotUntil > now && mode != CursedEnergy.Mode.CREATIVE) {
            d.energy = ServerProgression.SERVICE.maxEnergy(d, false); // jackpot: unlimited cursed energy while it lasts
        }
    }

    private static int formColor(Forms.Form f) {
        return switch (f.particle()) {
            case "red" -> 0xC8102E;
            case "orange" -> 0xFF8A1F;
            case "gold" -> 0xFFC830;
            case "yellow" -> 0xFFE040;
            default -> 0xFFFFFF;
        };
    }

    // ------------------------------------------------------------------ damage events

    private static boolean holding(LivingEntity e, net.minecraft.world.item.Item item) {
        ItemStack s = e.getMainHandItem();
        return !s.isEmpty() && s.is(item);
    }

    /** Split Soul Katana bypasses conventional armor (spec 14). */
    private static void onIncoming(LivingIncomingDamageEvent e) {
        if (e.getSource().getEntity() instanceof LivingEntity attacker && e.getSource().getDirectEntity() == attacker
                && holding(attacker, ModContent.SPLIT_SOUL_KATANA.get())) {
            e.getContainer().addModifier(DamageContainer.Reduction.ARMOR, (container, reduction) -> 0f);
        }
    }

    private static void onDamagePre(LivingDamageEvent.Pre e) {
        LivingEntity victim = e.getEntity();
        DamageSource src = e.getSource();
        float dmg = e.getNewDamage();

        // ---- attacker side: melee only (never technique damage)
        if (src.getEntity() instanceof ServerPlayer att && src.getDirectEntity() == att && !AbilityEngine.dealingTechniqueDamage) {
            States s = st(att);
            long now = now(att);
            dmg *= (float) s.empowered.consume(now, 1.0);
            if (s.weaponUntil > now) {
                dmg += (float) s.weaponAmount;
                if (s.weaponFire) victim.igniteForSeconds(3);
            }
            dmg *= (float) restrictionAttackMultiplier(att);
            if (holding(att, ModContent.PLAYFUL_CLOUD.get())) {
                var str = att.getEffect(MobEffects.STRENGTH);
                double bonus = 2 + (str == null ? 0 : 2 * (str.getAmplifier() + 1));
                if (ServerProgression.data(att).restricted) bonus *= 1.5; // scales with physical strength
                dmg += (float) bonus;
            }
            ProgressionData ad = ServerProgression.data(att);
            if ("amber".equals(ad.form) && att.getRandom().nextFloat() < 0.35f) {
                AbilityEngine.lightning(att.level(), att, victim.position(), 4f); // amber: melee chains lightning
            }
        }

        // ---- victim side
        if (victim instanceof ServerPlayer vp) {
            States s = st(vp);
            long now = now(vp);
            boolean spear = src.getEntity() instanceof LivingEntity a && holding(a, ModContent.INVERTED_SPEAR.get());
            if (s.infinityUntil > now && !spear && !src.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
                dmg *= (float) (1 - s.infinityAmount);
            }
            if (s.invert.charges(now) > 0 && dmg > 0) {
                s.invert.consume(now, 1);
                vp.heal(dmg * 0.5f);
                dmg = 0;
                com.jjkmod.server.Fx.send(vp.level(), ParticleTypes.HEART, vp.getX(), vp.getY() + 1.5, vp.getZ(), 3, 0.3, 0.3, 0.3, 0);
            }
            ProgressionData d = ServerProgression.data(vp);
            if (SERVICE.godEquipped(d, vp.isCreative()) && com.jjkmod.core.divine.GodRules.mortal(d)) {
                dmg *= (float) (1 - com.jjkmod.core.divine.GodRules.stats(ServerProgression.energyMode(vp), true).resistance());
            }
            if (SERVICE.activeInnates(d, vp.isCreative()).contains("jjkmod:divine_adaptation") && dmg > 0) {
                double mult = Forms.defaults().get(d.form).map(Forms.Form::adaptationMultiplier).orElse(1.0);
                if (s.adaptBoostUntil > now) mult *= 2;
                String kind = src.typeHolder().unwrapKey().map(k -> k.identifier().toString()).orElse(src.getMsgId());
                double red = s.adaptation.onHit(kind, now, ServerProgression.energyMode(vp), mult);
                dmg *= (float) (1 - red);
                if (red > 0 && now % 4 == 0) {
                    com.jjkmod.server.Fx.send(vp.level(), new net.minecraft.core.particles.DustParticleOptions(0xFFC830, 1.4f),
                            vp.getX(), vp.getY() + 2.4, vp.getZ(), 8, 0.4, 0.05, 0.4, 0);
                }
            }
        }
        e.setNewDamage(Math.max(0, dmg));
    }

    /** Inverted Spear of Heaven cancels techniques on contact (spec 14). */
    private static void onAttack(AttackEntityEvent e) {
        if (holding(e.getEntity(), ModContent.INVERTED_SPEAR.get()) && e.getTarget() instanceof LivingEntity t) {
            States s = states.get(t.getUUID());
            if (s != null) {
                s.infinityUntil = 0;
                s.weaponUntil = 0;
            }
            if (t instanceof ServerPlayer sp) ServerTechniques.cancelStates(sp);
            if (e.getEntity().level() instanceof ServerLevel sl) {
                com.jjkmod.server.Fx.send(sl, ParticleTypes.ENCHANTED_HIT, t.getX(), t.getY() + 1, t.getZ(), 12, 0.3, 0.4, 0.3, 0.1);
            }
        }
    }

    /** Totems are disabled (not consumed) in major forms (spec 15). */
    private static void onTotem(LivingUseTotemEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            String form = ServerProgression.data(p).form;
            if (!Forms.defaults().totemsAllowed(form)) {
                e.setCanceled(true);
                p.displayClientMessage(Component.translatable("jjkmod.form.totem_disabled",
                        Forms.defaults().get(form).map(Forms.Form::name).orElse(form)), false);
            }
        }
    }

    /** Death ends transformations and combat states; Heavenly Restriction (a trait) persists. */
    /** Hardcore: the Full God cooldown starts whenever the form ends (early exit, expiry or death). */
    static void fullGodEnded(ServerPlayer p, ProgressionData d, String oldForm) {
        if ("god".equals(oldForm) && currentMode(p) == CursedEnergy.Mode.HARDCORE) {
            d.cooldowns.put("jjkmod:god_of_jujutsu/full_god", now(p) + com.jjkmod.core.divine.GodRules.FULL_FORM_COOLDOWN_TICKS);
        }
    }

    private static void onDeath(LivingDeathEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            fullGodEnded(p, ServerProgression.data(p), ServerProgression.data(p).form);
            ServerProgression.data(p).form = null;
            states.remove(p.getUUID());
        }
    }

    /** Server-side helper for the HUD: is a totem currently usable? */
    public static boolean totemsAllowed(Player p) {
        return p instanceof ServerPlayer sp && Forms.defaults().totemsAllowed(ServerProgression.data(sp).form);
    }

    /** GameTest/admin helper: the creative-unlock service. */
    public static ProgressionService progression() {
        return ServerProgression.SERVICE;
    }
}
