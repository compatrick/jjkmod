package com.jjkmod.server;

import com.jjkmod.JjkMod;
import com.jjkmod.content.Owners;
import com.jjkmod.content.TojiBoss;
import com.jjkmod.core.challenge.TojiChallenge;
import com.jjkmod.core.energy.CursedEnergy;
import com.jjkmod.core.spin.ProgressionData;
import com.jjkmod.network.Payloads;
import com.jjkmod.registry.ModContent;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * The Honored One challenge (spec 7): channel into the Inverted Spear with Limitless active, learn RCT in an
 * interactive lesson (no timer, no cost), fight Toji, survive the scripted near-death moment with RCT, awaken, and
 * finish him with the 200% Hollow Purple. Private: Toji only fights, and can only be hurt by, his challenger.
 * Aborts (logout, death, leaving, technical failure) never kill the player and always return the spear.
 */
public final class ServerToji {
    private ServerToji() {}

    /** Leaving this far from Toji abandons the challenge (no penalty). */
    private static final double LEASH = 64;

    static final class Session {
        final TojiChallenge challenge;
        final ServerLevel level;
        UUID boss;
        ItemStack spear; // returned at the end (the reward), or on abort
        TojiChallenge.Stage lastStage;

        Session(TojiChallenge c, ServerLevel level) {
            this.challenge = c;
            this.level = level;
        }
    }

    private static final Map<UUID, Session> sessions = new HashMap<>();

    public static void register(IEventBus gameBus) {
        gameBus.addListener(ServerToji::onServerTick);
        gameBus.addListener(ServerToji::onIncoming);
        gameBus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> { if (e.getEntity() instanceof ServerPlayer p) abort(p, "logout"); });
        gameBus.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> { if (e.getEntity() instanceof ServerPlayer p) abort(p, "left"); });
    }

    public static boolean active(ServerPlayer p) {
        return sessions.containsKey(p.getUUID());
    }

    public static TojiChallenge challenge(ServerPlayer p) {
        Session s = sessions.get(p.getUUID());
        return s == null ? null : s.challenge;
    }

    public static CursedEnergy.Mode mode(ServerPlayer p) {
        Session s = sessions.get(p.getUUID());
        return s != null ? s.challenge.mode() : ServerProgression.energyMode(p);
    }

    static long now(ServerPlayer p) {
        return ServerAbilities.now(p);
    }

    /** Vanilla boss fights in progress nearby: don't stack a mod boss on top (spec 15). */
    public static boolean vanillaBossNearby(ServerPlayer p) {
        ServerLevel level = p.level();
        if (level.getDragons().stream().anyMatch(d -> d.distanceTo(p) < 256)) return true;
        return !level.getEntitiesOfClass(WitherBoss.class, new AABB(p.blockPosition()).inflate(128)).isEmpty();
    }

    private static boolean busy(ServerPlayer p) {
        return active(p) || ServerMahoraga.active(p) || TrainingManager.inSession(p);
    }

    /** Checks entry before the 5-second channel (and tells the player why not). */
    public static boolean canChannel(ServerPlayer p, boolean tell) {
        ProgressionData d = ServerProgression.data(p);
        String innate = ServerAbilities.SERVICE.activeInnate(d, p.isCreative());
        TojiChallenge.Entry e = TojiChallenge.canEnter(d, p.isCreative(), innate, busy(p), vanillaBossNearby(p));
        if (e != TojiChallenge.Entry.OK && tell) p.displayClientMessage(Component.translatable("jjkmod.toji.entry." + e.name().toLowerCase()), true);
        return e == TojiChallenge.Entry.OK;
    }

    /** The channel completed: the spear is taken (returned later), the RCT lesson starts, Toji appears and waits. */
    public static boolean begin(ServerPlayer p, ItemStack spearStack) {
        return beginAs(p, spearStack, ServerProgression.energyMode(p));
    }

    public static boolean beginAs(ServerPlayer p, ItemStack spearStack, CursedEnergy.Mode mode) {
        if (!canChannel(p, true)) return false;
        long now = now(p);
        Session s = new Session(new TojiChallenge(mode, now), p.level());
        if (mode != CursedEnergy.Mode.CREATIVE && spearStack != null && !spearStack.isEmpty()) {
            s.spear = spearStack.copyWithCount(1);
            spearStack.shrink(1);
        }
        TojiBoss toji = ModContent.TOJI.get().create(p.level(), EntitySpawnReason.EVENT);
        if (toji == null) {
            returnSpear(p, s);
            return false;
        }
        Vec3 look = p.getLookAngle().multiply(1, 0, 1).normalize();
        if (look.lengthSqr() < 1e-4) look = new Vec3(0, 0, 1);
        Vec3 at = p.position().add(look.scale(8));
        toji.snapTo(at.x, p.getY(), at.z, p.getYRot() + 180, 0);
        Owners.set(toji, p.getUUID());
        var hp = toji.getAttribute(Attributes.MAX_HEALTH);
        if (hp != null) hp.setBaseValue(TojiChallenge.bossHealth(mode));
        toji.setHealth(toji.getMaxHealth());
        toji.setCustomName(Component.translatable("entity.jjkmod.toji"));
        TojiBoss.effects(toji);
        toji.freeze(true);
        p.level().addFreshEntity(toji);
        s.boss = toji.getUUID();
        s.lastStage = TojiChallenge.Stage.TUTORIAL;
        sessions.put(p.getUUID(), s);
        // The lesson: start hurt so the heal is visible. Never below 1 heart.
        p.setHealth(Math.max(2f, p.getMaxHealth() / 2f));
        p.level().playSound(null, p.blockPosition(), com.jjkmod.registry.ModSounds.TOJI_ARRIVES.get(), SoundSource.HOSTILE, 0.6f, 1.4f);
        ServerVoice.play(p, "toji_arrives");
        p.displayClientMessage(Component.translatable("jjkmod.toji.arrives"), false);
        p.displayClientMessage(Component.translatable("jjkmod.toji.tutorial"), false);
        JjkMod.LOGGER.info("{} started the Honored One challenge ({})", p.getGameProfile().name(), mode);
        status(p, s);
        return true;
    }

    private static TojiBoss boss(Session s) {
        return s.boss != null && s.level.getEntity(s.boss) instanceof TojiBoss t ? t : null;
    }

    /** A Reverse Cursed Technique cast. Returns true when the challenge handled it (no learning or cost needed). */
    public static boolean onRct(ServerPlayer p) {
        Session s = sessions.get(p.getUUID());
        if (s == null) return false;
        TojiChallenge.Stage before = s.challenge.stage();
        if (!s.challenge.onRct(now(p))) return false;
        p.setHealth(p.getMaxHealth());
        com.jjkmod.server.Fx.send(p.level(), ParticleTypes.HEART, p.getX(), p.getY() + 1.6, p.getZ(), 8, 0.4, 0.4, 0.4, 0);
        p.level().playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1f, 1.4f);
        TojiBoss toji = boss(s);
        if (before == TojiChallenge.Stage.TUTORIAL) {
            p.displayClientMessage(Component.translatable("jjkmod.toji.fight"), false);
            if (toji != null) toji.freeze(false);
        } else {
            p.displayClientMessage(Component.translatable("jjkmod.toji.awakening"), false);
            ServerVoice.play(p, "honored_one");
            p.level().playSound(null, p.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.5f, 0.5f);
            com.jjkmod.server.Fx.send(p.level(), ParticleTypes.END_ROD, p.getX(), p.getY() + 1, p.getZ(), 80, 0.6, 1.2, 0.6, 0.15);
        }
        status(p, s);
        return true;
    }

    /** Toji was hurt: at half health the scripted near-death moment starts. */
    public static void onBossHurt(TojiBoss toji) {
        ServerPlayer p = toji.challenger();
        if (p == null) return;
        Session s = sessions.get(p.getUUID());
        if (s == null) return;
        float h = toji.getHealth();
        if (h <= toji.getMaxHealth() * 0.5f + 1f) h = toji.getMaxHealth() * 0.5f; // armor rounding never stalls the script
        if (s.challenge.onBossHealth(h / toji.getMaxHealth(), now(p))) {
            toji.setHealth(toji.getMaxHealth() * 0.5f);
            toji.freeze(true);
            // The scripted hit leaves half a heart; set directly, so no totem is used up and it can't kill (D-058).
            p.setHealth(1f);
            p.level().playSound(null, p.blockPosition(), SoundEvents.PLAYER_HURT_SWEET_BERRY_BUSH, SoundSource.PLAYERS, 1f, 0.5f);
            com.jjkmod.server.Fx.send(p.level(), ParticleTypes.DAMAGE_INDICATOR, p.getX(), p.getY() + 1, p.getZ(), 12, 0.3, 0.5, 0.3, 0.1);
            p.displayClientMessage(Component.translatable("jjkmod.toji.near_death"), false);
            status(p, s);
        }
    }

    /** Toji can only be hurt during the fight stage (or freely if he somehow has no challenge). */
    public static boolean mayBeDamaged(TojiBoss toji) {
        ServerPlayer p = toji.challenger();
        Session s = p == null ? null : sessions.get(p.getUUID());
        return s == null || s.challenge.stage() == TojiChallenge.Stage.FIGHT;
    }

    /** Whether this Toji belongs to a running challenge. */
    public static boolean challenger(TojiBoss toji) {
        ServerPlayer p = toji.challenger();
        return p != null && sessions.containsKey(p.getUUID());
    }

    /** Casts during the finisher: Hollow Purple (any version) fires the tutorial 200% Purple. */
    public static boolean interceptCast(ServerPlayer p, String abilityId) {
        Session s = sessions.get(p.getUUID());
        if (s == null || s.challenge.stage() != TojiChallenge.Stage.FINISHER) return false;
        if (!abilityId.endsWith("/hollow_purple") && !abilityId.endsWith("/purple_200") && !"purple200".equals(abilityId)) return false;
        ServerPurple.trigger(p, true);
        return true;
    }

    /** The tutorial Purple was released along {@code dir} from {@code from}. */
    public static void onFinisherRelease(ServerPlayer p, Vec3 from, Vec3 dir) {
        Session s = sessions.get(p.getUUID());
        if (s == null) return;
        TojiBoss toji = boss(s);
        boolean hit = false;
        if (toji != null) {
            Vec3 c = toji.position().add(0, toji.getBbHeight() / 2, 0);
            Vec3 rel = c.subtract(from);
            double along = rel.dot(dir);
            double off = rel.subtract(dir.scale(along)).length();
            hit = along > 0 && along < 80 && off < 3.0;
        }
        if (!s.challenge.onFinisher(hit, now(p))) {
            p.displayClientMessage(Component.translatable("jjkmod.toji.finisher_miss"), false);
            status(p, s);
            return;
        }
        victory(p, s, toji);
    }

    private static void victory(ServerPlayer p, Session s, TojiBoss toji) {
        if (toji != null) {
            com.jjkmod.server.Fx.send(s.level, ParticleTypes.EXPLOSION_EMITTER, toji.getX(), toji.getY() + 1, toji.getZ(), 2, 0.5, 0.5, 0.5, 0);
            com.jjkmod.server.Fx.send(s.level, ParticleTypes.WITCH, toji.getX(), toji.getY() + 1, toji.getZ(), 120, 1.5, 1.5, 1.5, 0.3);
            toji.discard();
        }
        sessions.remove(p.getUUID());
        boolean creative = s.challenge.mode() == CursedEnergy.Mode.CREATIVE;
        TojiChallenge.awaken(ServerProgression.data(p), creative);
        ServerAdvancements.awardAs(p, "the_sorcerer_killer_falls", s.challenge.mode());
        ServerVoice.play(p, "toji_falls");
        returnSpear(p, s);
        if (creative) p.getInventory().add(new ItemStack(ModContent.INVERTED_SPEAR.get())); // Creative never lost one
        p.displayClientMessage(Component.translatable(creative ? "jjkmod.toji.victory_creative" : "jjkmod.toji.victory"), false);
        p.level().playSound(null, p.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1f, 1f);
        JjkMod.LOGGER.info("{} completed the Honored One challenge{}", p.getGameProfile().name(), creative ? " (Creative test)" : "");
        PacketHelper.send(p, new Payloads.ChallengeStatus("none", "", 0, 0));
        ServerProgression.sync(p);
    }

    private static void returnSpear(ServerPlayer p, Session s) {
        if (s.spear == null || s.spear.isEmpty()) return;
        if (!p.getInventory().add(s.spear)) p.drop(s.spear, false);
        s.spear = null;
    }

    /** Ends a challenge without a result: no death, spear returned, Toji removed. */
    public static void abort(ServerPlayer p, String why) {
        Session s = sessions.remove(p.getUUID());
        if (s == null) return;
        TojiBoss toji = boss(s);
        if (toji != null) toji.discard();
        returnSpear(p, s);
        ServerPurple.cancel(p);
        p.displayClientMessage(Component.translatable("jjkmod.toji.aborted"), false);
        PacketHelper.send(p, new Payloads.ChallengeStatus("none", "", 0, 0));
    }

    private static void fail(ServerPlayer p, Session s) {
        sessions.remove(p.getUUID());
        TojiBoss toji = boss(s);
        if (toji != null) toji.discard();
        returnSpear(p, s); // it drops with the inventory, so it isn't lost
        PacketHelper.send(p, new Payloads.ChallengeStatus("none", "", 0, 0));
        p.displayClientMessage(Component.translatable("jjkmod.toji.failed"), false);
        p.kill(p.level()); // spec 7: failure is fatal outside Creative (Creative's countdown never runs out)
    }

    private static void onServerTick(ServerTickEvent.Post e) {
        if (sessions.isEmpty()) return;
        Iterator<Map.Entry<UUID, Session>> it = sessions.entrySet().iterator();
        java.util.List<Runnable> later = new java.util.ArrayList<>();
        while (it.hasNext()) {
            var entry = it.next();
            Session s = entry.getValue();
            ServerPlayer p = e.getServer().getPlayerList().getPlayer(entry.getKey());
            if (p == null) {
                TojiBoss toji = boss(s);
                if (toji != null) toji.discard();
                it.remove();
                continue;
            }
            TojiBoss toji = boss(s);
            if (!p.isAlive() || toji == null || p.level() != s.level || p.distanceTo(toji) > LEASH) {
                later.add(() -> abort(p, "lost"));
                continue;
            }
            long now = now(p);
            TojiChallenge.Stage st = s.challenge.tick(now);
            if (st == TojiChallenge.Stage.FAILED) {
                later.add(() -> fail(p, s));
                continue;
            }
            if (st != s.lastStage) {
                if (st == TojiChallenge.Stage.FINISHER) p.displayClientMessage(Component.translatable("jjkmod.toji.finisher"), false);
                s.lastStage = st;
                status(p, s);
            } else if (now % 10 == 0) {
                status(p, s);
            }
            if (st == TojiChallenge.Stage.NEAR_DEATH && now % 20 == 0) {
                p.level().playSound(null, p.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1.5f, 1f);
            }
        }
        later.forEach(Runnable::run);
    }

    /** Protection while the lesson, the scripted moment and the finisher run: nothing else can hurt the player. */
    private static void onIncoming(LivingIncomingDamageEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            Session s = sessions.get(p.getUUID());
            if (s != null && s.challenge.playerProtected()) e.setCanceled(true);
        }
    }

    private static void status(ServerPlayer p, Session s) {
        TojiBoss toji = boss(s);
        long left = s.challenge.countdownLeft(now(p));
        int hp = toji == null ? 0 : Math.round(100 * toji.getHealth() / toji.getMaxHealth());
        PacketHelper.send(p, new Payloads.ChallengeStatus("toji", s.challenge.stage().name(), (int) (left < 0 ? -1 : (left + 19) / 20), hp));
    }
}
