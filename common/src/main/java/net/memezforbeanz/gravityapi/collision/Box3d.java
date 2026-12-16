package net.memezforbeanz.gravityapi.collision;

/**
 * Immutable axis-aligned bounding box in double precision for the pure-Java collision engine.
 */
public record Box3d(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {

    public boolean contains(Vec3d p) {
        return p.x() >= minX && p.x() <= maxX
                && p.y() >= minY && p.y() <= maxY
                && p.z() >= minZ && p.z() <= maxZ;
    }

    public boolean intersects(Box3d other) {
        return this.minX < other.maxX && this.maxX > other.minX
                && this.minY < other.maxY && this.maxY > other.minY
                && this.minZ < other.maxZ && this.maxZ > other.minZ;
    }

    public Box3d inflate(double amount) {
        return new Box3d(
                minX - amount, minY - amount, minZ - amount,
                maxX + amount, maxY + amount, maxZ + amount
        );
    }

    public Box3d expandTowards(Vec3d delta) {
        return new Box3d(
                delta.x() < 0 ? minX + delta.x() : minX,
                delta.y() < 0 ? minY + delta.y() : minY,
                delta.z() < 0 ? minZ + delta.z() : minZ,
                delta.x() > 0 ? maxX + delta.x() : maxX,
                delta.y() > 0 ? maxY + delta.y() : maxY,
                delta.z() > 0 ? maxZ + delta.z() : maxZ
        );
    }

    public Vec3d clampPoint(Vec3d p) {
        return new Vec3d(
                clamp(p.x(), minX, maxX),
                clamp(p.y(), minY, maxY),
                clamp(p.z(), minZ, maxZ)
        );
    }

    private static double clamp(double v, double lo, double hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }
}
