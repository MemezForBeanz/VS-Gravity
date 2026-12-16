package net.memezforbeanz.gravityapi.collision;

import org.jetbrains.annotations.Nullable;

/**
 * A ship's transforms copied into plain numbers once per entity move, so the collider's inner loop
 * makes no reflective calls and every box of a ship sees the same transform.
 */
public final class AffineFrame implements FrameTransform {
    // Row-major 3x4: local = [m00 m01 m02 | m03] * world
    private final double[] worldToLocal;
    private final double[] localToWorld;
    private final double scale;
    @Nullable
    private final Object owner;

    private AffineFrame(double[] worldToLocal, double[] localToWorld, double scale, @Nullable Object owner) {
        this.worldToLocal = worldToLocal;
        this.localToWorld = localToWorld;
        this.scale = scale;
        this.owner = owner;
    }

    /**
     * @param worldToLocal row-major 3x4 world-to-local matrix
     * @param localToWorld row-major 3x4 local-to-world matrix
     * @return the frame, or null if either matrix is not finite or is degenerate
     */
    @Nullable
    public static AffineFrame of(double[] worldToLocal, double[] localToWorld, @Nullable Object owner) {
        if (worldToLocal.length != 12 || localToWorld.length != 12) {
            throw new IllegalArgumentException("Expected two row-major 3x4 matrices");
        }
        for (int i = 0; i < 12; i++) {
            if (!Double.isFinite(worldToLocal[i]) || !Double.isFinite(localToWorld[i])) {
                return null;
            }
        }
        // Uniform scale: the mean length of the basis columns
        double scale = (columnLength(worldToLocal, 0) + columnLength(worldToLocal, 1)
                + columnLength(worldToLocal, 2)) / 3.0;
        if (scale < 1.0E-9 || columnLength(localToWorld, 0) < 1.0E-9) {
            return null;
        }
        return new AffineFrame(worldToLocal.clone(), localToWorld.clone(), scale, owner);
    }

    private static double columnLength(double[] m, int column) {
        double x = m[column], y = m[4 + column], z = m[8 + column];
        return Math.sqrt(x * x + y * y + z * z);
    }

    @Override
    public Vec3d worldToLocalPoint(Vec3d p) {
        double[] m = worldToLocal;
        return new Vec3d(
                m[0] * p.x() + m[1] * p.y() + m[2] * p.z() + m[3],
                m[4] * p.x() + m[5] * p.y() + m[6] * p.z() + m[7],
                m[8] * p.x() + m[9] * p.y() + m[10] * p.z() + m[11]);
    }

    @Override
    public Vec3d localToWorldDirection(Vec3d d) {
        double[] m = localToWorld;
        return new Vec3d(
                m[0] * d.x() + m[1] * d.y() + m[2] * d.z(),
                m[4] * d.x() + m[5] * d.y() + m[6] * d.z(),
                m[8] * d.x() + m[9] * d.y() + m[10] * d.z()).normalize();
    }

    @Override
    public double worldToLocalScale() {
        return scale;
    }

    @Override
    @Nullable
    public Object owner() {
        return owner;
    }

    /** The local-space box enclosing a world-space box. */
    public Box3d worldToLocalBox(Box3d box) {
        double minX = Double.POSITIVE_INFINITY, minY = Double.POSITIVE_INFINITY, minZ = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY, maxZ = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < 8; i++) {
            Vec3d p = worldToLocalPoint(new Vec3d(
                    (i & 1) == 0 ? box.minX() : box.maxX(),
                    (i & 2) == 0 ? box.minY() : box.maxY(),
                    (i & 4) == 0 ? box.minZ() : box.maxZ()));
            minX = Math.min(minX, p.x());
            minY = Math.min(minY, p.y());
            minZ = Math.min(minZ, p.z());
            maxX = Math.max(maxX, p.x());
            maxY = Math.max(maxY, p.y());
            maxZ = Math.max(maxZ, p.z());
        }
        return new Box3d(minX, minY, minZ, maxX, maxY, maxZ);
    }
}
