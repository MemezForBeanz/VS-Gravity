package net.memezforbeanz.gravityapi.collision;

/**
 * Geometric helpers for representing a Minecraft entity as a discrete sphere-stack capsule
 * aligned to an arbitrary unit {@code up} direction.
 */
public final class CapsuleGeometry {
    private static final double MIN_RADIUS = 0.01;
    private static final double RADIUS_RATIO = 14.0 / 15.0;

    private CapsuleGeometry() {
    }

    /**
     * Proportional sphere radius: slightly slimmer than the entity half-width (0.28 for a 0.6-wide
     * player) while scaling cleanly down for tiny or size-modded entities.
     */
    public static double radius(double width) {
        return Math.max(MIN_RADIUS, width * 0.5 * RADIUS_RATIO);
    }

    /** Effective height guaranteed to fit at least one sphere with margin. */
    public static double effectiveHeight(double height, double radius) {
        return Math.max(height, radius * 2.0 + 0.02);
    }

    /** Scale factor relative to a standard 1.8-tall player, clamped to [0.05, 1.0]. */
    public static double bodyScale(double effectiveHeight) {
        double s = effectiveHeight / 1.8;
        return s < 0.05 ? 0.05 : (s > 1.0 ? 1.0 : s);
    }

    /** Offsets of the 1..3 sphere centers along {@code up} measured from the feet point. */
    public static double[] sphereOffsets(double effectiveHeight, double radius) {
        double bottom = radius;
        double top = Math.max(effectiveHeight - radius, radius);
        double span = top - bottom;
        if (span < 1.0E-4) {
            return new double[]{bottom};
        }
        if (span < radius) {
            return new double[]{bottom, top};
        }
        return new double[]{bottom, (bottom + top) * 0.5, top};
    }

    /**
     * Tight world-axis-aligned envelope containing a cylinder of diameter {@code width} and
     * {@code height} starting at {@code feetPos} along unit {@code up}.
     * <p>
     * Matches vanilla's rotated box bounds identically on all six cardinal axes (including for
     * entities wider than they are tall) and never extends below the feet along {@code up}.
     */
    public static Box3d worldEnvelope(Vec3d feetPos, Vec3d up, double width, double height) {
        double r = width * 0.5;
        double latX = r * Math.sqrt(Math.max(0.0, 1.0 - up.x() * up.x()));
        double latY = r * Math.sqrt(Math.max(0.0, 1.0 - up.y() * up.y()));
        double latZ = r * Math.sqrt(Math.max(0.0, 1.0 - up.z() * up.z()));

        double topX = feetPos.x() + up.x() * height;
        double topY = feetPos.y() + up.y() * height;
        double topZ = feetPos.z() + up.z() * height;

        return new Box3d(
                Math.min(feetPos.x(), topX) - latX,
                Math.min(feetPos.y(), topY) - latY,
                Math.min(feetPos.z(), topZ) - latZ,
                Math.max(feetPos.x(), topX) + latX,
                Math.max(feetPos.y(), topY) + latY,
                Math.max(feetPos.z(), topZ) + latZ
        );
    }
}
