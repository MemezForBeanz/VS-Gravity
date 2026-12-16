package net.memezforbeanz.gravityapi.api;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.memezforbeanz.gravityapi.atmosphere.AtmosphereCompat;
import net.memezforbeanz.gravityapi.atmosphere.AtmosphereState;
import net.memezforbeanz.gravityapi.config.GravityServerConfig;

public final class Atmosphere {
    public enum Result { AIR, VACUUM, UNKNOWN }
    private static final java.util.List<AtmosphereProvider> PROVIDERS = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static long revision;
    private Atmosphere() {}

    /** Providers should call this after changing a volume, including within the current tick. */
    public static void invalidateVolumes() { revision++; }
    public static long revision() { return revision; }

    /** First non-UNKNOWN provider wins, after verified breathable rooms and before dimension policy. */
    public static void registerProvider(AtmosphereProvider provider) {
        PROVIDERS.add(java.util.Objects.requireNonNull(provider));
        invalidateVolumes();
    }

    /** Entities cache server queries; tracking clients consume the server's flag. */
    public static boolean isVacuum(Entity entity) {
        return ((AtmosphereState.Holder) entity).gravityapi$atmosphere().isVacuum(entity);
    }

    /** World-space query for prospective positions; no entity cache is changed. */
    public static boolean isVacuum(Level level, Vec3 position) {
        return resolve(level, position, null);
    }

    public static boolean resolve(Level level, Vec3 position, Entity entity) {
        if (AtmosphereCompat.hasAir(level, position, entity)) return false;
        for (AtmosphereProvider provider : PROVIDERS) {
            Result result = provider.query(level, position);
            if (result != null && result != Result.UNKNOWN) return result == Result.VACUUM;
        }
        String id = level.dimension().location().toString();
        if (GravityServerConfig.forcedAirDimensions().contains(id)) return false;
        if (GravityServerConfig.vacuumDimensions().contains(id)) return true;
        // Vanilla and unknown dimensions default to air; only explicit mod data can declare vacuum.
        return AtmosphereCompat.isAirless(level);
    }

    public static boolean dryAirborne(Entity entity) {
        return !entity.onGround() && !entity.isInWater() && !entity.isInLava() && isVacuum(entity);
    }
}
