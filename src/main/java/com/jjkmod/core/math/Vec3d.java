package com.jjkmod.core.math;

/**
 * Minimal immutable 3D vector used by the platform-independent core (no Minecraft dependency,
 * so gesture logic can be unit tested without a game instance). Units are metres; +Y is up.
 */
public record Vec3d(double x, double y, double z) {
    public static final Vec3d ZERO = new Vec3d(0, 0, 0);
    public static final Vec3d UP = new Vec3d(0, 1, 0);

    public Vec3d add(Vec3d o) { return new Vec3d(x + o.x, y + o.y, z + o.z); }
    public Vec3d sub(Vec3d o) { return new Vec3d(x - o.x, y - o.y, z - o.z); }
    public Vec3d scale(double s) { return new Vec3d(x * s, y * s, z * s); }
    public double dot(Vec3d o) { return x * o.x + y * o.y + z * o.z; }
    public double length() { return Math.sqrt(x * x + y * y + z * z); }
    public double distanceTo(Vec3d o) { return sub(o).length(); }

    /** Horizontal (XZ) component only. */
    public Vec3d horizontal() { return new Vec3d(x, 0, z); }

    public Vec3d normalize() {
        double len = length();
        return len < 1.0e-9 ? ZERO : scale(1.0 / len);
    }

    /**
     * Unit horizontal forward vector for a Minecraft-style yaw in degrees
     * (yaw 0 faces +Z, yaw 90 faces -X; increasing yaw turns right).
     */
    public static Vec3d forwardFromYaw(double yawDegrees) {
        double r = Math.toRadians(yawDegrees);
        return new Vec3d(-Math.sin(r), 0, Math.cos(r));
    }

    /** Unit horizontal vector pointing to the player's right for the given yaw. */
    public static Vec3d rightFromYaw(double yawDegrees) {
        double r = Math.toRadians(yawDegrees);
        return new Vec3d(-Math.cos(r), 0, -Math.sin(r));
    }
}
