package net.memezforbeanz.gravityapi.atmosphere;

import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Successful generator ticks only; weak keys and tick expiry prevent stale oxygen volumes. */
public final class BubbleAtmosphere {
    private static final java.util.Map<BlockEntity, Long> ACTIVE = new java.util.WeakHashMap<>();
    private static java.lang.reflect.Method radiusMethod, centerMethod;
    private BubbleAtmosphere() {}
    public static void tick(BlockEntity generator, boolean active) {
        if (active) ACTIVE.put(generator, generator.getLevel().getGameTime());
        else ACTIVE.remove(generator);
        net.memezforbeanz.gravityapi.api.Atmosphere.invalidateVolumes();
    }
    public static boolean hasAir(Level level, Vec3 point, Entity entity) throws ReflectiveOperationException {
        for (var entry : ACTIVE.entrySet()) {
            BlockEntity generator = entry.getKey();
            if (generator.isRemoved() || generator.getLevel() != level || level.getGameTime() - entry.getValue() > 1) continue;
            if (radiusMethod == null) {
                radiusMethod = generator.getClass().getMethod("getCurrentRadius");
                centerMethod = Class.forName("com.sierravanguard.beyond_oxygen.compat.CompatUtils")
                        .getMethod("getCenter", Level.class, net.minecraft.core.BlockPos.class);
            }
            float radius = (float) radiusMethod.invoke(generator);
            Vec3 center = (Vec3) centerMethod.invoke(null, level, generator.getBlockPos());
            AABB selection = AABB.ofSize(center, 2 * radius + 1, 2 * radius + 1, 2 * radius + 1);
            if ((entity == null ? selection.contains(point) : selection.intersects(entity.getBoundingBox()))
                    && point.distanceToSqr(center) <= 4 * radius * radius) return true;
        }
        return false;
    }
}
