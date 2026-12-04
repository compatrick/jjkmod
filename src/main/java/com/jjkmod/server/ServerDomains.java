package com.jjkmod.server;

import com.google.gson.JsonObject;
import com.jjkmod.JjkMod;
import com.jjkmod.core.ability.Effect;
import com.jjkmod.core.domain.DomainClash;
import com.jjkmod.core.domain.DomainRoster;
import com.jjkmod.core.domain.DomainRoster.Domain;
import com.jjkmod.core.domain.DomainRules;
import com.jjkmod.core.energy.CursedEnergy;
import com.jjkmod.core.spin.ProgressionData;
import com.jjkmod.network.Payloads;
import com.jjkmod.registry.ModContent;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Domain Expansions and clashes (spec 10/11). Domains are particle barriers anchored where they were cast: they hold
 * targets inside and apply their sure-hit effect, but never edit terrain. Overlapping domains clash: the realm splits
 * 50/50 and sure-hits pause, then grade, refinement or a stability fight decides; the loser shatters. Every domain ends
 * cleanly on timeout, dismissal, a lost clash, or its caster dying, leaving or logging out, and its cooldown starts then.
 */
public final class ServerDomains {
    private ServerDomains() {}

    public static final DomainRoster ROSTER = DomainRoster.defaults();

    public static final class Active {
        final UUID owner;
        final Domain def;
        final ServerLevel level;
        final Vec3 center;
        final long end;
        final DomainRoster.Grade grade;
        final CursedEnergy.Mode mode;
        Clash clash;
        /** The domain's visible set piece (null if it couldn't be spawned). */
        com.jjkmod.content.DomainPiece piece;

        Active(UUID owner, Domain def, ServerLevel level, Vec3 center, long end, DomainRoster.Grade grade, CursedEnergy.Mode mode) {
            this.owner = owner;
            this.def = def;
            this.level = level;
            this.center = center;
            this.end = end;
            this.grade = grade;
            this.mode = mode;
        }

        public Domain def() { return def; }
        public DomainRoster.Grade grade() { return grade; }
        public Vec3 center() { return center; }

        /** Sure-hit effects pause while a clash is unresolved. */
        public boolean suspended() {
            return clash != null && !clash.rules.resolved();
        }

        boolean contains(Vec3 p) {
            return p.distanceToSqr(center) <= (double) def.radius() * def.radius();
        }
    }

    static final class Clash {
        final DomainClash rules;
        final Active a, b;

        Clash(DomainClash rules, Active a, Active b) {
            this.rules = rules;
            this.a = a;
            this.b = b;
        }

        Active other(Active x) { return x == a ? b : a; }
        DomainClash.Side side(Active x) { return x == a ? DomainClash.Side.A : DomainClash.Side.B; }
    }

    private static final List<Active> domains = new ArrayList<>();

    public static void register(IEventBus gameBus) {
        com.jjkmod.content.DomainPiece.stillActive = piece -> domains.stream().anyMatch(a -> a.piece == piece);
        gameBus.addListener(ServerDomains::onServerTick);
        gameBus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> { if (e.getEntity() instanceof ServerPlayer p) endAll(p, "left"); });
        gameBus.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> { if (e.getEntity() instanceof ServerPlayer p) endAll(p, "left"); });
        gameBus.addListener((LivingDeathEvent e) -> { if (e.getEntity() instanceof ServerPlayer p) endAll(p, "died"); });
        gameBus.addListener(ServerDomains::onCasterDamaged);
        gameBus.addListener(ServerDomains::onSwordHit);
        gameBus.addListener(ServerDomains::onToss);
        gameBus.addListener(ServerDomains::onDrops);
        gameBus.addListener(ServerDomains::onContainer);
    }

    static long now(ServerPlayer p) {
        return ServerAbilities.now(p);
    }

    public static List<Active> of(ServerPlayer p) {
        return domains.stream().filter(a -> a.owner.equals(p.getUUID())).toList();
    }

    public static boolean hasThrone(ServerPlayer p) {
        return domains.stream().anyMatch(a -> a.owner.equals(p.getUUID()) && a.def.isThrone());
    }

    // ------------------------------------------------------------------ casting

    /** From the ability engine (effect "domain"). */
    static boolean cast(ServerPlayer p, String domainId) {
        return castAs(p, domainId, ServerAbilities.currentMode(p));
    }

    public static boolean castAs(ServerPlayer p, String domainId, CursedEnergy.Mode mode) {
        Domain def = ROSTER.get(domainId).orElse(null);
        if (def == null) return false;
        ProgressionData d = ServerProgression.data(p);
        long now = now(p);
        List<Active> mine = of(p);
        boolean creative = mode == CursedEnergy.Mode.CREATIVE;
        // Creative: recast the same domain to dismiss it (unlimited duration).
        for (Active a : mine) {
            if (creative && a.def == def && !a.suspended()) {
                end(a, "dismissed");
                return true;
            }
        }
        boolean inClash = mine.stream().anyMatch(Active::suspended);
        double max = ServerProgression.SERVICE.maxEnergy(d, creative);
        DomainRules.Check c = DomainRules.check(d, def, mode, now, max, !mine.isEmpty(), inClash);
        if (c != DomainRules.Check.OK) {
            Long ready = d.cooldowns.get(DomainRules.cooldownKey(def));
            p.displayClientMessage(Component.translatable("jjkmod.domain." + c.name().toLowerCase(), def.name(),
                    ready == null ? 0 : Math.max(0, (ready - now + 19) / 20)), true);
            return false;
        }
        if (!DomainRules.pay(d, def, mode, max)) return false;
        long dur = DomainRules.durationTicks(def, mode);
        if (dur > 0) dur = Math.round(dur * com.jjkmod.core.vow.VowRules.domainDurationFactor(d, creative)); // "Domain Specialist"
        boolean god = ServerAbilities.SERVICE.godEquipped(d, p.isCreative());
        Active a = new Active(p.getUUID(), def, p.level(), p.position(), dur < 0 ? -1 : now + dur,
                DomainRules.effectiveGrade(def, god), mode);
        domains.add(a);
        spawnPiece(a, p.getYRot());
        Component line = Component.translatable("jjkmod.domain.expansion", def.name());
        for (ServerPlayer near : p.level().players()) {
            if (near.distanceTo(p) < 64) near.displayClientMessage(line, false);
        }
        p.level().playSound(null, p.blockPosition(), com.jjkmod.registry.ModSounds.DOMAIN_EXPAND.get(), SoundSource.PLAYERS, 1.2f, 1.4f);
        ServerVoice.playDomain(p, def.id());
        if (def.isThrone()) giveSword(p);
        ServerAdvancements.awardAs(p, "domain_master", mode);
        JjkMod.LOGGER.info("{} expanded {} ({}{})", p.getGameProfile().name(), def.name(), a.grade, god ? ", Divine Authority" : "");
        // Overlap with another active domain starts a clash (each domain clashes with one other at a time).
        for (Active o : List.copyOf(domains)) {
            if (o == a || o.owner.equals(a.owner) || o.level != a.level || o.clash != null) continue;
            if (o.center.distanceTo(a.center) < o.def.radius() + a.def.radius()) {
                Clash clash = new Clash(new DomainClash(o.grade, o.def.refinement(), a.grade, a.def.refinement(), now), o, a);
                o.clash = clash;
                a.clash = clash;
                notifyBoth(clash, "jjkmod.domain.clash");
                break;
            }
        }
        ServerProgression.sync(p);
        status(p, a);
        return true;
    }

    // ------------------------------------------------------------------ ending

    public static void endAll(ServerPlayer p, String reason) {
        for (Active a : of(p)) end(a, reason);
    }

    /** Ends a domain: cooldown, sword removal, a waiting clash partner wins. */
    static void end(Active a, String reason) {
        if (!domains.remove(a)) return;
        if (a.piece != null) a.piece.discard();
        ServerPlayer p = a.level.getServer().getPlayerList().getPlayer(a.owner);
        if (a.clash != null) {
            Clash c = a.clash;
            if (!c.rules.resolved()) c.rules.forfeit(c.side(a));
            Active winner = c.other(a);
            winner.clash = null;
            ServerPlayer w = a.level.getServer().getPlayerList().getPlayer(winner.owner);
            if (w != null && domains.contains(winner)) {
                w.displayClientMessage(Component.translatable("jjkmod.domain.clash_won", winner.def.name()), false);
                status(w, winner);
            }
            a.clash = null;
        }
        shatterEffect(a);
        if (p != null) {
            ProgressionData pd = ServerProgression.data(p);
            DomainRules.onEnded(pd, a.def, a.mode, now(p));
            // Binding Vow "Domain Specialist": the cooldown that just started is longer (existing cooldowns untouched).
            double cdf = com.jjkmod.core.vow.VowRules.domainCooldownFactor(pd, a.mode == CursedEnergy.Mode.CREATIVE);
            Long ready = pd.cooldowns.get(DomainRules.cooldownKey(a.def));
            if (cdf != 1 && ready != null && ready > now(p)) pd.cooldowns.put(DomainRules.cooldownKey(a.def), now(p) + Math.round((ready - now(p)) * cdf));
            if (a.def.isThrone()) removeSwords(p);
            p.displayClientMessage(Component.translatable("jjkmod.domain.ended." + reason, a.def.name()), true);
            PacketHelper.send(p, new Payloads.ChallengeStatus("none", "", 0, 0));
            ServerProgression.sync(p);
        }
    }

    /** Spawns the domain's set piece at its centre, facing the way the caster faced. */
    static void spawnPiece(Active a, float yaw) {
        var piece = new com.jjkmod.content.DomainPiece(com.jjkmod.registry.ModContent.DOMAIN_PIECE.get(), a.level);
        piece.setup(a.def.effect(), a.def.radius());
        piece.snapTo(a.center.x, a.center.y, a.center.z, yaw, 0f);
        a.piece = a.level.addFreshEntity(piece) ? piece : null;
    }

    /** The set piece of the caster's active domain, if any (for tests). */
    public static com.jjkmod.content.DomainPiece pieceOf(ServerPlayer p) {
        return of(p).stream().map(x -> x.piece).filter(java.util.Objects::nonNull).findFirst().orElse(null);
    }

    private static void shatterEffect(Active a) {
        a.level.playSound(null, a.center.x, a.center.y, a.center.z, com.jjkmod.registry.ModSounds.DOMAIN_SHATTER.get(), SoundSource.PLAYERS, 2f, 0.5f);
        com.jjkmod.server.Fx.send(a.level, new DustParticleOptions(a.def.color(), 2f), a.center.x, a.center.y + 2, a.center.z, 120,
                a.def.radius() / 2.0, a.def.radius() / 3.0, a.def.radius() / 2.0, 0);
    }

    // ------------------------------------------------------------------ tick

    private static void onServerTick(ServerTickEvent.Post e) {
        if (domains.isEmpty()) return;
        for (Active a : List.copyOf(domains)) {
            if (!domains.contains(a)) continue;
            ServerPlayer p = e.getServer().getPlayerList().getPlayer(a.owner);
            if (p == null || !p.isAlive() || p.level() != a.level) {
                end(a, "left");
                continue;
            }
            long now = now(p);
            if (a.end >= 0 && now >= a.end) {
                end(a, "expired");
                continue;
            }
            if (!a.contains(p.position())) {
                end(a, "left");
                continue;
            }
            Clash c = a.clash;
            if (c != null && c.a == a) {
                DomainClash.State before = c.rules.state();
                DomainClash.State st = c.rules.tick(now);
                if (st != before && st == DomainClash.State.STABILITY) notifyBoth(c, "jjkmod.domain.clash_tie");
                if (c.rules.resolved()) {
                    Active loser = c.rules.winner() == DomainClash.Side.A ? c.b : c.a;
                    end(loser, "shattered");
                    continue;
                }
            }
            if (now % 4 == 0) visuals(a);
            barrier(a);
            if (!a.suspended() && now % 20 == 0) sureHit(a, p);
            if (a.def.effect().equals("gamble") && !a.suspended() && now % 100 == 0) gamble(p);
            if (now % 10 == 0) status(p, a);
        }
    }

    /** The barrier: a dome of particles in the domain's colour (split along the clash plane during a clash). */
    private static void visuals(Active a) {
        var rnd = a.level.random;
        Active other = a.clash != null ? a.clash.other(a) : null;
        DustParticleOptions dust = new DustParticleOptions(a.def.color(), 1.6f);
        for (int i = 0; i < 40; i++) {
            double u = rnd.nextDouble() * 2 - 1, t = rnd.nextDouble() * Math.PI * 2, s = Math.sqrt(1 - u * u);
            Vec3 pt = a.center.add(s * Math.cos(t) * a.def.radius(), Math.abs(u) * a.def.radius(), s * Math.sin(t) * a.def.radius());
            if (other != null && pt.distanceToSqr(other.center) < pt.distanceToSqr(a.center)) continue; // 50/50 split
            com.jjkmod.server.Fx.send(a.level, dust, pt.x, pt.y, pt.z, 1, 0, 0, 0, 0);
        }
    }

    /** Targets can't simply walk out: anything (but the caster) at the edge moving outward is pushed back in. */
    private static void barrier(Active a) {
        double r = a.def.radius();
        for (LivingEntity t : a.level.getEntitiesOfClass(LivingEntity.class, new AABB(a.center, a.center).inflate(r + 1.5))) {
            if (t.getUUID().equals(a.owner) || t instanceof Player pl && (pl.isSpectator())) continue;
            Vec3 rel = t.position().subtract(a.center);
            double dist = rel.length();
            if (dist < r - 0.6 || dist > r + 1.5 || dist < 1e-3) continue;
            Vec3 out = rel.scale(1 / dist);
            if (t.getDeltaMovement().dot(out) > -0.05) {
                t.setDeltaMovement(out.scale(-0.45).add(0, 0.05, 0));
                t.hurtMarked = true;
            }
        }
    }

    // ------------------------------------------------------------------ sure-hit effects

    private static void sureHit(Active a, ServerPlayer owner) {
        String kind = a.def.effect();
        if (kind.equals("throne") || kind.equals("gamble")) return; // Throne: the Divine Sword is its mechanic (spec 11)
        if (kind.equals("sentencing")) owner.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 40, 0, true, false));
        double r = a.def.radius();
        for (LivingEntity t : a.level.getEntitiesOfClass(LivingEntity.class, new AABB(a.center, a.center).inflate(r),
                t -> t != owner && t.isAlive() && a.contains(t.position()))) {
            if (AbilityEngine.isAlly(owner, t)) continue;
            if (t instanceof Player && !a.level.isPvpAllowed()) continue;
            if (t instanceof ServerPlayer sp && ServerTechniques.isSimpleDomainActive(sp)) {
                // Simple Domain blocks the sure-hit, even Divine, but stronger domains wear it down (spec 10/12).
                ServerTechniques.drainSimpleDomain(sp, DomainRules.simpleDomainDrainTicks(a.grade));
                ServerAdvancements.award(sp, "the_art_of_defense");
                com.jjkmod.server.Fx.send(a.level, ParticleTypes.ENCHANT, sp.getX(), sp.getY() + 1, sp.getZ(), 10, 0.6, 0.6, 0.6, 0.2);
                continue;
            }
            apply(kind, owner, t);
        }
    }

    static void apply(String kind, ServerPlayer owner, LivingEntity t) {
        ServerLevel level = owner.level();
        var src = level.damageSources().indirectMagic(owner, owner);
        boolean prev = AbilityEngine.dealingTechniqueDamage;
        AbilityEngine.dealingTechniqueDamage = true;
        try {
            switch (kind) {
                case "void", "void_enhanced" -> {
                    // Infinite information: the target can barely act.
                    t.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 5), owner);
                    t.addEffect(new MobEffectInstance(MobEffects.MINING_FATIGUE, 40, 2), owner);
                    t.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 40, 1), owner);
                    t.hurtServer(level, src, kind.equals("void") ? 1f : 3f);
                    com.jjkmod.server.Fx.send(level, ParticleTypes.END_ROD, t.getX(), t.getEyeY(), t.getZ(), 4, 0.2, 0.2, 0.2, 0.02);
                }
                case "slash" -> {
                    t.hurtServer(level, src, 4f);
                    com.jjkmod.server.Fx.send(level, ParticleTypes.SWEEP_ATTACK, t.getX(), t.getY() + 1, t.getZ(), 2, 0.3, 0.4, 0.3, 0);
                }
                case "love" -> {
                    t.hurtServer(level, src, 3f);
                    var pick = switch (level.random.nextInt(3)) {
                        case 0 -> MobEffects.SLOWNESS;
                        case 1 -> MobEffects.WEAKNESS;
                        default -> MobEffects.BLINDNESS;
                    };
                    t.addEffect(new MobEffectInstance(pick, 40, 1), owner);
                }
                case "soul" -> {
                    t.hurtServer(level, src, 3f); // magic: ignores armor (the soul, not the body)
                    t.addEffect(new MobEffectInstance(MobEffects.WITHER, 40, 0), owner);
                }
                case "heat" -> {
                    t.hurtServer(level, src, 3f);
                    t.igniteForSeconds(3);
                }
                case "shadow" -> {
                    t.hurtServer(level, src, 2f);
                    t.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 1), owner);
                    t.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 30, 0), owner);
                }
                case "swarm" -> {
                    t.hurtServer(level, src, 3f);
                    com.jjkmod.server.Fx.send(level, ParticleTypes.BUBBLE, t.getX(), t.getY() + 1, t.getZ(), 12, 0.4, 0.5, 0.4, 0.05);
                }
                case "sentencing" -> {
                    // Confiscation: the defendant's beneficial effects and techniques are stripped. No instant kill.
                    ServerAbilities.cleanse(t);
                    t.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 40, 1), owner);
                }
                default -> { }
            }
        } finally {
            AbilityEngine.dealingTechniqueDamage = prev;
        }
    }

    /** Idle Death Gamble: a jackpot roll every 5 s inside the domain (better odds than the plain ability). */
    private static void gamble(ServerPlayer p) {
        JsonObject o = new JsonObject();
        o.addProperty("key", "jackpot_roll");
        o.addProperty("seconds", 15);
        o.addProperty("chance", 0.25);
        ServerAbilities.applyState(p, new Effect("state", o));
    }

    // ------------------------------------------------------------------ clashes

    /** During a stability fight, damage to a caster weakens their domain. */
    private static void onCasterDamaged(LivingDamageEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        for (Active a : of(p)) {
            Clash c = a.clash;
            if (c == null || c.rules.state() != DomainClash.State.STABILITY) continue;
            c.rules.onCasterDamaged(c.side(a), e.getNewDamage());
            if (c.rules.resolved()) end(c.rules.winner() == DomainClash.Side.A ? c.b : c.a, "shattered");
        }
    }

    private static void notifyBoth(Clash c, String key) {
        for (Active x : List.of(c.a, c.b)) {
            ServerPlayer p = x.level.getServer().getPlayerList().getPlayer(x.owner);
            if (p != null) p.displayClientMessage(Component.translatable(key, c.other(x).def.name()), false);
        }
    }

    private static void status(ServerPlayer p, Active a) {
        long left = a.end < 0 ? -1 : Math.max(0, (a.end - now(p) + 19) / 20);
        String stage;
        int b = 100;
        if (a.clash != null && !a.clash.rules.resolved()) {
            stage = a.clash.rules.state() == DomainClash.State.STABILITY ? "stability" : "clash";
            b = (int) Math.round(a.clash.rules.stability(a.clash.side(a)));
        } else {
            stage = "active";
        }
        PacketHelper.send(p, new Payloads.ChallengeStatus("domain", stage + ":" + a.def.id(), (int) left, b));
    }

    // ------------------------------------------------------------------ Divine Sword (Throne of Eternity, spec 11)

    public enum SwordArt { BLUE, RED, PURPLE, FLAME, BLACK_FLASH }

    private static final Map<UUID, SwordArt> swordArt = new HashMap<>();
    private static final Map<UUID, Long> blackFlashPrimed = new HashMap<>();

    public static SwordArt art(ServerPlayer p) {
        return swordArt.getOrDefault(p.getUUID(), SwordArt.BLUE);
    }

    private static void giveSword(ServerPlayer p) {
        removeSwords(p);
        ItemStack sword = new ItemStack(ModContent.DIVINE_SWORD.get());
        int slot = p.getInventory().getSelectedSlot();
        ItemStack held = p.getInventory().getItem(slot);
        if (!held.isEmpty() && !p.getInventory().add(held.copy())) p.drop(held.copy(), false);
        p.getInventory().setItem(slot, sword);
    }

    public static void removeSwords(ServerPlayer p) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i).is(ModContent.DIVINE_SWORD.get())) inv.setItem(i, ItemStack.EMPTY);
        }
        if (p.containerMenu != null && p.containerMenu.getCarried().is(ModContent.DIVINE_SWORD.get())) p.containerMenu.setCarried(ItemStack.EMPTY);
    }

    /** Right-click: channel the selected technique through the sword; sneak + right-click cycles techniques. */
    public static boolean swordUse(ServerPlayer p) {
        return swordUseAs(p, ServerProgression.energyMode(p));
    }

    public static boolean swordUseAs(ServerPlayer p, CursedEnergy.Mode mode) {
        Active throne = of(p).stream().filter(a -> a.def.isThrone()).findFirst().orElse(null);
        if (throne == null) return false;
        if (p.isShiftKeyDown()) {
            SwordArt next = SwordArt.values()[(art(p).ordinal() + 1) % SwordArt.values().length];
            swordArt.put(p.getUUID(), next);
            p.displayClientMessage(Component.translatable("jjkmod.sword.art", Component.translatable("jjkmod.sword.art." + next.name().toLowerCase())), true);
            return true;
        }
        SwordArt art = art(p);
        double baseCost = switch (art) { case BLUE -> 200; case RED -> 250; case PURPLE -> 1200; case FLAME -> 1500; case BLACK_FLASH -> 300; };
        long baseCd = switch (art) { case BLUE -> 40; case RED -> 60; case PURPLE -> 400; case FLAME -> 600; case BLACK_FLASH -> 100; };
        ProgressionData d = ServerProgression.data(p);
        long now = now(p);
        String key = "sword:" + art.name().toLowerCase();
        if (mode != CursedEnergy.Mode.CREATIVE) {
            Long ready = d.cooldowns.get(key);
            if (ready != null && ready > now) {
                p.displayClientMessage(Component.translatable("jjkmod.sword.cooldown", (ready - now + 19) / 20), true);
                return false;
            }
            double cost = mode == CursedEnergy.Mode.HARDCORE ? baseCost * 1.25 : baseCost;
            double max = ServerProgression.SERVICE.maxEnergy(d, false);
            if (!CursedEnergy.trySpend(d, cost, max, mode)) {
                p.displayClientMessage(Component.translatable("jjkmod.sword.no_energy"), true);
                return false;
            }
            d.cooldowns.put(key, now + (mode == CursedEnergy.Mode.HARDCORE ? Math.round(baseCd * 1.5) : baseCd));
        }
        ServerLevel level = p.level();
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        int color = switch (art) { case BLUE -> 0x3060FF; case RED -> 0xFF3030; case PURPLE -> 0x9B30FF; case FLAME -> 0xFF8020; case BLACK_FLASH -> 0x200010; };
        DustParticleOptions dust = new DustParticleOptions(color, 1.8f);
        boolean prev = AbilityEngine.dealingTechniqueDamage;
        AbilityEngine.dealingTechniqueDamage = true;
        try {
            switch (art) {
                case BLUE -> {
                    Vec3 at = eye.add(look.scale(8));
                    for (LivingEntity t : targets(throne, p, new AABB(at, at).inflate(6))) {
                        Vec3 pull = at.subtract(t.position()).normalize().scale(0.9);
                        t.setDeltaMovement(pull);
                        t.hurtMarked = true;
                        t.hurtServer(level, level.damageSources().indirectMagic(p, p), 6f);
                    }
                    com.jjkmod.server.Fx.send(level, dust, at.x, at.y, at.z, 40, 1.5, 1.5, 1.5, 0);
                }
                case RED -> {
                    for (LivingEntity t : targets(throne, p, p.getBoundingBox().inflate(6))) {
                        Vec3 push = t.position().subtract(p.position()).normalize().scale(1.6);
                        t.setDeltaMovement(push.x, 0.5, push.z);
                        t.hurtMarked = true;
                        t.hurtServer(level, level.damageSources().indirectMagic(p, p), 10f);
                    }
                    com.jjkmod.server.Fx.send(level, dust, p.getX(), p.getY() + 1, p.getZ(), 60, 3, 0.5, 3, 0);
                }
                case PURPLE -> {
                    for (int i = 1; i <= 30; i++) {
                        Vec3 at = eye.add(look.scale(i));
                        if (!throne.contains(at)) break;
                        com.jjkmod.server.Fx.send(level, dust, at.x, at.y, at.z, 3, 0.3, 0.3, 0.3, 0);
                        for (LivingEntity t : targets(throne, p, new AABB(at, at).inflate(1.2))) {
                            t.invulnerableTime = 0;
                            t.hurtServer(level, level.damageSources().indirectMagic(p, p), 30f);
                        }
                    }
                }
                case FLAME -> {
                    Vec3 at = eye.add(look.scale(10));
                    level.explode(p, at.x, at.y, at.z, 3f, true, net.minecraft.world.level.Level.ExplosionInteraction.NONE);
                    for (LivingEntity t : targets(throne, p, new AABB(at, at).inflate(4))) {
                        t.hurtServer(level, level.damageSources().indirectMagic(p, p), 20f);
                        t.igniteForSeconds(5);
                    }
                }
                case BLACK_FLASH -> {
                    blackFlashPrimed.put(p.getUUID(), now + 100);
                    com.jjkmod.server.Fx.send(level, dust, p.getX(), p.getY() + 1, p.getZ(), 30, 0.4, 0.6, 0.4, 0);
                }
            }
        } finally {
            AbilityEngine.dealingTechniqueDamage = prev;
        }
        level.playSound(null, p.blockPosition(), SoundEvents.TRIDENT_THUNDER.value(), SoundSource.PLAYERS, 0.6f, 1.6f);
        ServerProgression.sync(p);
        return true;
    }

    /** Eligible sword targets: inside the Throne, not the caster or allies, PvP rules respected. */
    private static List<LivingEntity> targets(Active throne, ServerPlayer p, AABB box) {
        return throne.level.getEntitiesOfClass(LivingEntity.class, box, t -> t != p && t.isAlive() && throne.contains(t.position())
                && !AbilityEngine.isAlly(p, t) && (!(t instanceof Player) || throne.level.isPvpAllowed()));
    }

    /** A primed Black Flash makes the next sword strike within 5 s hit 2.5x. */
    private static void onSwordHit(LivingIncomingDamageEvent e) {
        if (e.getSource().getEntity() instanceof ServerPlayer p && e.getSource().getDirectEntity() == p
                && p.getMainHandItem().is(ModContent.DIVINE_SWORD.get())) {
            Long until = blackFlashPrimed.remove(p.getUUID());
            if (until != null && until > now(p)) {
                e.setAmount(e.getAmount() * 2.5f);
                com.jjkmod.server.Fx.send(p.level(), ParticleTypes.CRIT, e.getEntity().getX(), e.getEntity().getY() + 1, e.getEntity().getZ(), 30, 0.4, 0.5, 0.4, 0.3);
            }
        }
    }

    /** The sword can't be dropped... */
    private static void onToss(ItemTossEvent e) {
        ItemStack s = e.getEntity().getItem();
        if (!s.is(ModContent.DIVINE_SWORD.get())) return;
        e.setCanceled(true);
        if (e.getPlayer() instanceof ServerPlayer p && hasThrone(p) && !p.getInventory().add(s.copy())) {
            p.getInventory().setItem(p.getInventory().getSelectedSlot(), s.copy());
        }
    }

    /** ...isn't dropped on death... */
    private static void onDrops(LivingDropsEvent e) {
        e.getDrops().removeIf(ie -> ie.getItem().is(ModContent.DIVINE_SWORD.get()));
    }

    /** ...and can't be stored: containers stay shut while the Throne is up. */
    private static void onContainer(PlayerContainerEvent.Open e) {
        if (e.getEntity() instanceof ServerPlayer p && hasThrone(p) && p.containerMenu != p.inventoryMenu) {
            p.closeContainer();
            p.displayClientMessage(Component.translatable("jjkmod.sword.no_storage"), true);
        }
    }

    /** GameTests: drop every domain (no cooldowns), so arenas don't leak into each other. */
    public static void clearForTests(ServerPlayer p) {
        for (Active a : of(p)) {
            domains.remove(a);
            if (a.clash != null) a.clash.other(a).clash = null;
        }
    }

    /** For item ticks: a sword outside an active Throne is removed at once. */
    public static boolean swordAllowed(ServerPlayer p) {
        return hasThrone(p);
    }
}
