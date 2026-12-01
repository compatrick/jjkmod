package com.jjkmod.content;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.UUID;

/**
 * Mission and challenge mobs belong to one player (spec 17: no bosses on unsuspecting players; private challenges
 * with no collateral damage). The owner is stored as an entity tag.
 */
public final class Owners {
    private Owners() {}

    public static final String PREFIX = "jjkmod_owner:";

    public static void set(Entity e, UUID owner) {
        e.getTags().stream().filter(t -> t.startsWith(PREFIX)).toList().forEach(e::removeTag);
        e.addTag(PREFIX + owner);
    }

    public static UUID get(Entity e) {
        for (String t : e.getTags()) {
            if (t.startsWith(PREFIX)) {
                try {
                    return UUID.fromString(t.substring(PREFIX.length()));
                } catch (IllegalArgumentException ignored) {
                    return null;
                }
            }
        }
        return null;
    }

    /** Owned mobs only fight their owner among players (other mobs are unaffected). */
    public static boolean mayTarget(Entity self, LivingEntity target) {
        UUID o = get(self);
        return o == null || !(target instanceof Player) || target.getUUID().equals(o);
    }

    /** Owned mobs only take damage from their owner, or from the owner's techniques/summons. */
    public static boolean mayBeHurtBy(Entity self, Entity attacker) {
        UUID o = get(self);
        if (o == null || attacker == null) return true;
        if (attacker.getUUID().equals(o)) return true;
        if (!(attacker instanceof Player)) return true; // environment, owner's summons, projectiles resolved by caller
        return false;
    }
}
