package net.memezforbeanz.gravityapi.collision;

/**
 * Lightweight immutable 3D double vector for the Minecraft-independent collision core.
 */
public record Vec3d(double x, double y, double z) {
    public static final Vec3d ZERO = new Vec3d(0.0, 0.0, 0.0);
    public static final Vec3d UP = new Vec3d(0.0, 1.0, 0.0);
    public static final Vec3d DOWN = new Vec3d(0.0, -1.0, 0.0);

    public Vec3d add(Vec3d other) {
        return new Vec3d(this.x + other.x, this.y + other.y, this.z + other.z);
    }

    public Vec3d add(double dx, double dy, double dz) {
        return new Vec3d(this.x + dx, this.y + dy, this.z + dz);
    }

    public Vec3d sub(Vec3d other) {
        return new Vec3d(this.x - other.x, this.y - other.y, this.z - other.z);
    }

    public Vec3d scale(double factor) {
        return new Vec3d(this.x * factor, this.y * factor, this.z * factor);
    }

    public double dot(Vec3d other) {
        return this.x * other.x + this.y * other.y + this.z * other.z;
    }

    public Vec3d cross(Vec3d other) {
        return new Vec3d(
                this.y * other.z - this.z * other.y,
                this.z * other.x - this.x * other.z,
                this.x * other.y - this.y * other.x
        );
    }

    public double lengthSq() {
        return this.x * this.x + this.y * this.y + this.z * this.z;
    }

    public double length() {
        return Math.sqrt(lengthSq());
    }

    public Vec3d normalize() {
        double lenSq = lengthSq();
        if (lenSq < 1.0E-18) {
            return ZERO;
        }
        double inv = 1.0 / Math.sqrt(lenSq);
        return new Vec3d(this.x * inv, this.y * inv, this.z * inv);
    }

    /** Component of this vector perpendicular to {@code unitAxis}. */
    public Vec3d rejectFrom(Vec3d unitAxis) {
        double along = dot(unitAxis);
        return new Vec3d(
                this.x - unitAxis.x * along,
                this.y - unitAxis.y * along,
                this.z - unitAxis.z * along
        );
    }
}
