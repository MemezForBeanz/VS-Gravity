package net.memezforbeanz.gravityapi.api;

import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Environmental air only: suits, carried oxygen and gravity do not describe atmosphere. */
@FunctionalInterface
public interface AtmosphereProvider {
    Atmosphere.Result query(Level level, Vec3 position);
}
