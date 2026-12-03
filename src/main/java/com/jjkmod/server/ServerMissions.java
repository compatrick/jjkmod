package com.jjkmod.server;

import com.jjkmod.JjkMod;
import com.jjkmod.content.CursedSpirit;
import com.jjkmod.content.DisasterCurse;
import com.jjkmod.content.Owners;
import com.jjkmod.core.mission.Missions;
import com.jjkmod.core.spin.ProgressionData;
import com.jjkmod.core.spin.Rng;
import com.jjkmod.network.Payloads;
import com.jjkmod.registry.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Mission boards (spec 17). Missions are tracked server-side; the encounter spawns only when its owner reaches the
 * site, mobs only fight their owner, and leaving/cancelling cleans everything up. Rewards: permanent capacity plus
 * scrolls, cursed tools and fingers by grade.
 */
public final class ServerMissions {
    private ServerMissions() {}

    public static final String MISSION_TAG = "jjkmod_mission:";
    /** You must be this close to a mission board to accept a mission. */
    private static final double BOARD_RANGE = 8;

    /** Owner -> current encounter id (in memory: encounters never outlive the session that spawned them). */
    private static final Map<UUID, String> encounters = new HashMap<>();
    private static final Map<UUID, BlockPos> lastBoard = new HashMap<>();
    private static int nonce;

    public static void register(IEventBus gameBus) {
        gameBus.addListener(ServerMissions::onPlayerTick);
        gameBus.addListener(ServerMissions::onDeath);
        gameBus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> { if (e.getEntity() instanceof ServerPlayer p) leave(p); });
        gameBus.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> { if (e.getEntity() instanceof ServerPlayer p) leave(p); });
        gameBus.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) Missions.resetEncounter(ServerProgression.data(p));
        });
    }

    // ------------------------------------------------------------------ board

    public static void openBoard(ServerPlayer p, BlockPos pos) {
        if (!ServerSettings.missionsEnabled()) {
            p.displayClientMessage(Component.translatable("jjkmod.mission.disabled"), true);
            return;
        }
        lastBoard.put(p.getUUID(), pos.immutable());
        PacketHelper.send(p, new Payloads.MissionBoard(boardData(p)));
    }

    /** "grade_id:secondsUntilReady" entries separated by commas. */
    static String boardData(ServerPlayer p) {
        ProgressionData d = ServerProgression.data(p);
        long now = ServerAbilities.now(p);
        List<String> parts = new ArrayList<>();
        for (Missions.Grade g : Missions.Grade.values()) parts.add(g.id + ":" + Math.max(0, (Missions.readyAt(d, g) - now + 19) / 20));
        return String.join(",", parts);
    }

    private static boolean nearBoard(ServerPlayer p) {
        BlockPos b = lastBoard.get(p.getUUID());
        return b != null && p.level().getBlockState(b).is(ModContent.MISSION_BOARD.get())
                && p.position().distanceTo(b.getCenter()) <= BOARD_RANGE;
    }

    public static Missions.Accept accept(ServerPlayer p, String grade) {
        if (!ServerSettings.missionsEnabled()) return Missions.Accept.DISABLED;
        if (!nearBoard(p)) {
            p.displayClientMessage(Component.translatable("jjkmod.mission.need_board"), true);
            return Missions.Accept.UNKNOWN;
        }
        return acceptAt(p, grade, p.getRandom().nextDouble() * Math.PI * 2,
                Missions.SITE_MIN_DISTANCE + p.getRandom().nextInt(Missions.SITE_MAX_DISTANCE - Missions.SITE_MIN_DISTANCE + 1));
    }

    /** Accepts with an explicit site direction and distance (GameTests use a short one). */
    public static Missions.Accept acceptAt(ServerPlayer p, String grade, double angle, int distance) {
        ProgressionData d = ServerProgression.data(p);
        int x = (int) Math.round(p.getX() + Math.cos(angle) * distance);
        int z = (int) Math.round(p.getZ() + Math.sin(angle) * distance);
        int y = p.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        Missions.Accept r = Missions.accept(d, grade, ServerAbilities.now(p), p.level().dimension().identifier().toString(), x, y, z);
        switch (r) {
            case OK -> p.displayClientMessage(Component.translatable("jjkmod.mission.accepted",
                    Component.translatable("jjkmod.mission." + grade), x, y, z), false);
            case BUSY -> p.displayClientMessage(Component.translatable("jjkmod.mission.busy"), true);
            case COOLDOWN -> p.displayClientMessage(Component.translatable("jjkmod.mission.cooldown"), true);
            default -> { }
        }
        ServerProgression.sync(p);
        return r;
    }

    public static void cancel(ServerPlayer p) {
        ProgressionData d = ServerProgression.data(p);
        if (d.mission == null) return;
        cleanup(p);
        Missions.cancel(d);
        p.displayClientMessage(Component.translatable("jjkmod.mission.cancelled"), false);
        ServerProgression.sync(p);
    }

    // ------------------------------------------------------------------ encounter

    private static void onPlayerTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p.tickCount % 20 != 0) return;
        ProgressionData d = ServerProgression.data(p);
        if (d.mission != null && p.isAlive()
                && Missions.shouldSpawn(d, p.level().dimension().identifier().toString(), p.getX(), p.getZ())) {
            spawnEncounter(p, d);
        }
    }

    /** Spawns the mission's curses (and villagers to rescue) around the site. */
    public static void spawnEncounter(ServerPlayer p, ProgressionData d) {
        Missions.State s = d.mission;
        Missions.Grade g = s.gradeEnum();
        ServerLevel level = p.level();
        String id = MISSION_TAG + p.getUUID() + ":" + (++nonce);
        encounters.put(p.getUUID(), id);
        s.spawned = true;
        List<EntityType<? extends CursedSpirit>> types = new ArrayList<>();
        if (g.curseGrade == 0) {
            List<EntityType<? extends CursedSpirit>> disasters = new ArrayList<>(List.of(ModContent.JOGO.get(), ModContent.DAGON.get(),
                    ModContent.HANAMI.get(), ModContent.MAHITO.get()));
            java.util.Collections.shuffle(disasters, new java.util.Random(p.getRandom().nextLong()));
            for (int i = 0; i < g.enemies; i++) types.add(disasters.get(i % disasters.size()));
        } else {
            for (int i = 0; i < g.enemies; i++) types.add(ModContent.CURSED_SPIRIT.get());
        }
        for (EntityType<? extends CursedSpirit> t : types) {
            CursedSpirit c = t.create(level, EntitySpawnReason.EVENT);
            if (c == null) continue;
            place(level, c, s);
            if (!(c instanceof DisasterCurse)) c.setGrade(g.curseGrade);
            else c.setGrade(0);
            tag(c, p, id);
            level.addFreshEntity(c);
        }
        for (int i = 0; i < g.villagers; i++) {
            Villager v = EntityType.VILLAGER.create(level, EntitySpawnReason.EVENT);
            if (v == null) continue;
            place(level, v, s);
            tag(v, p, id);
            level.addFreshEntity(v);
        }
        com.jjkmod.server.Fx.send(level, ParticleTypes.SOUL, s.x, s.y + 1, s.z, 60, 4, 1, 4, 0.02);
        level.playSound(null, BlockPos.containing(s.x, s.y, s.z), SoundEvents.AMBIENT_CAVE.value(), SoundSource.HOSTILE, 2f, 0.7f);
        p.displayClientMessage(Component.translatable("jjkmod.mission.encounter." + g.kind), false);
        ServerProgression.sync(p);
    }

    private static void place(ServerLevel level, Mob m, Missions.State s) {
        int x = s.x + level.random.nextInt(9) - 4;
        int z = s.z + level.random.nextInt(9) - 4;
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        m.snapTo(x + 0.5, y, z + 0.5, level.random.nextFloat() * 360, 0);
    }

    private static void tag(Mob m, ServerPlayer owner, String id) {
        m.addTag(id);
        Owners.set(m, owner.getUUID());
        m.setPersistenceRequired();
    }

    private static String missionTag(Entity e) {
        for (String t : e.getTags()) if (t.startsWith(MISSION_TAG)) return t;
        return null;
    }

    /** A mission mob whose encounter no longer exists (relog, cancel, restart): it should vanish. */
    public static boolean isStale(Entity e) {
        String t = missionTag(e);
        if (t == null) return false;
        UUID owner = Owners.get(e);
        return owner == null || !t.equals(encounters.get(owner));
    }

    private static void onDeath(LivingDeathEvent e) {
        Entity dead = e.getEntity();
        String t = missionTag(dead);
        if (t == null || isStale(dead) || dead.level().getServer() == null) return;
        ServerPlayer p = dead.level().getServer().getPlayerList().getPlayer(Owners.get(dead));
        if (p == null) return;
        ProgressionData d = ServerProgression.data(p);
        if (dead instanceof Villager) {
            if (Missions.onVillagerLost(d) == Missions.Progress.FAILED) {
                p.displayClientMessage(Component.translatable("jjkmod.mission.failed"), false);
                cleanup(p);
                Missions.cancel(d);
            }
            ServerProgression.sync(p);
            return;
        }
        Missions.Progress pr = Missions.onEnemyDefeated(d);
        if (pr == Missions.Progress.COMPLETE) complete(p, d);
        else if (pr == Missions.Progress.PROGRESS) {
            p.displayClientMessage(Component.translatable("jjkmod.mission.progress", d.mission.remaining), true);
        }
        ServerProgression.sync(p);
    }

    private static void complete(ServerPlayer p, ProgressionData d) {
        Missions.Grade g = d.mission.gradeEnum();
        double before = d.earnedCapacity;
        List<String> tokens = Missions.complete(d, ServerAbilities.now(p), Rng.secure());
        encounters.remove(p.getUUID()); // rescued villagers stay; leftover summons vanish
        for (String token : tokens) give(p, token);
        p.displayClientMessage(Component.translatable("jjkmod.mission.complete", Component.translatable("jjkmod.mission." + g.id),
                String.format("%.0f", d.earnedCapacity - before)), false);
        p.level().playSound(null, p.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1f, 1.1f);
        JjkMod.LOGGER.info("{} completed a {} mission", p.getGameProfile().name(), g.id);
    }

    static void give(ServerPlayer p, String token) {
        var r = p.getRandom();
        List<Item> pool = switch (token) {
            case "common_scroll" -> List.of(ModContent.SCROLLS.get("jjkmod:ce_reinforcement").get(),
                    ModContent.SCROLLS.get("jjkmod:ce_detection").get(), ModContent.SCROLLS.get("jjkmod:basic_barrier").get());
            case "rare_scroll" -> List.of(ModContent.SCROLLS.get("jjkmod:simple_domain").get(), ModContent.SCROLLS.get("jjkmod:black_flash").get(),
                    ModContent.SCROLLS.get("jjkmod:reverse_cursed_technique").get(), ModContent.RESTRICTION_SCROLL.get());
            case "cursed_weapon" -> List.of(ModContent.SPLIT_SOUL_KATANA.get(), ModContent.PLAYFUL_CLOUD.get(), ModContent.CHAIN_OF_A_THOUSAND_MILES.get());
            case "finger" -> List.of(ModContent.SUKUNA_FINGER.get());
            case "inverted_spear" -> List.of(ModContent.INVERTED_SPEAR.get());
            default -> List.of(Items.BREAD, Items.IRON_INGOT, Items.COOKED_BEEF);
        };
        ItemStack stack = new ItemStack(pool.get(r.nextInt(pool.size())), "supplies".equals(token) ? 3 : 1);
        if (!p.getInventory().add(stack)) p.drop(stack, false);
    }

    /** Removes the owner's mission mobs (and the encounter id, so stragglers in unloaded chunks vanish on load). */
    static void cleanup(ServerPlayer p) {
        String id = encounters.remove(p.getUUID());
        if (id == null) return;
        for (ServerLevel level : p.level().getServer().getAllLevels()) {
            for (Entity e : level.getEntities(EntityTypeTest.forClass(Entity.class), e -> e.getTags().contains(id))) e.discard();
        }
    }

    /** The owner left: clean up; the encounter re-spawns when they return to the site. */
    private static void leave(ServerPlayer p) {
        cleanup(p);
        Missions.resetEncounter(ServerProgression.data(p));
        lastBoard.remove(p.getUUID());
    }

    /** GameTests: remember a board without a block-use event. */
    public static void rememberBoard(ServerPlayer p, BlockPos pos) {
        lastBoard.put(p.getUUID(), pos.immutable());
    }

    public static String encounter(ServerPlayer p) {
        return encounters.get(p.getUUID());
    }
}
