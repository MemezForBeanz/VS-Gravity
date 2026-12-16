package net.memezforbeanz.gravityapi.atmosphere;

import net.minecraft.world.phys.Vec3;

/** Pure local-frame calculations shared by movement hooks and impact handling. */
public final class AtmospherePhysics {
    private AtmospherePhysics() {}

    public static Vec3 capInput(Vec3 velocity, Vec3 acceleration, double cap) {
        double length = acceleration.length();
        if (length < 1.0E-12) return acceleration;
        double along = velocity.dot(acceleration) / length;
        double allowed = Math.min(length, Math.max(0, cap - along));
        if (allowed == length) return acceleration;
        double factor = allowed / length;
        return acceleration.scale(factor);
    }

    /** Zero gravity has no equivalent fall height; upward motion and resting contact cause no impact. */
    public static float impactDistance(double down, double gravity) {
        down = Math.max(0, down);
        return gravity > 0 ? (float) Math.min(Float.MAX_VALUE, down * down / (2 * gravity)) : 0;
    }
}
