package net.memezforbeanz.gravityapi.atmosphere;

import dev.architectury.platform.Platform;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;
import java.lang.reflect.Method;

/** Only mod-owned members are reflected; runtime Minecraft parameter classes survive loader remapping. */
public final class AtmosphereCompat {
    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("GravityAtmosphere");
    private static final Adapter AD_ASTRA = load("ad_astra", AdAstra::new);
    private static final Adapter COSMOS = load("cosmos", Cosmos::new);
    private static final Adapter BEYOND = load("beyond_oxygen", Beyond::new);
    private AtmosphereCompat() {}

    private interface Factory { Adapter create() throws ReflectiveOperationException; }
    private abstract static class Adapter {
        boolean failed;
        boolean air(Level level, Vec3 point, Entity entity) throws ReflectiveOperationException { return false; }
        Double gravity(Entity entity) throws ReflectiveOperationException { return null; }
        abstract boolean airless(Level level) throws ReflectiveOperationException;
    }
    private static Adapter load(String mod, Factory factory) {
        if (!Platform.isModLoaded(mod)) return null;
        // The inspected Cosmos and Beyond Oxygen APIs are Forge implementations.
        if (!mod.equals("ad_astra") && !Platform.isForge()) return null;
        try { return factory.create(); }
        catch (ReflectiveOperationException | LinkageError e) {
            LOGGER.warn("Atmosphere integration unavailable: {}", mod, e);
            return null;
        }
    }
    private static void fail(Adapter adapter, Throwable error) {
        adapter.failed = true;
        LOGGER.warn("Disabling atmosphere integration {} after API failure", adapter.getClass().getSimpleName(), error);
    }
    public static boolean hasAir(Level level, Vec3 point, Entity entity) {
        if (!(level instanceof ServerLevel)) return false;
        return air(AD_ASTRA, level, point, entity) || air(BEYOND, level, point, entity);
    }
    private static boolean air(Adapter adapter, Level level, Vec3 point, Entity entity) {
        if (adapter == null || adapter.failed) return false;
        try { return adapter.air(level, point, entity); }
        catch (ReflectiveOperationException | RuntimeException | LinkageError e) { fail(adapter, e); return false; }
    }
    public static boolean isAirless(Level level) {
        return airless(AD_ASTRA, level) || airless(COSMOS, level) || airless(BEYOND, level);
    }
    private static boolean airless(Adapter adapter, Level level) {
        if (adapter == null || adapter.failed) return false;
        try { return adapter.airless(level); }
        catch (ReflectiveOperationException | RuntimeException | LinkageError e) { fail(adapter, e); return false; }
    }
    /** Retain planet acceleration when its aerodynamic travel implementation is bypassed. */
    public static double livingGravity(Entity entity) {
        for (Adapter adapter : new Adapter[] {COSMOS, AD_ASTRA}) {
            if (adapter == null || adapter.failed) continue;
            try {
                Double gravity = adapter.gravity(entity);
                if (gravity != null) return gravity;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) { fail(adapter, e); }
        }
        return 1;
    }

    private static final class AdAstra extends Adapter {
        final Object api;
        final Method dimension, position, gravity;
        final Object gravityApi;
        AdAstra() throws ReflectiveOperationException {
            Class<?> type = Class.forName("earth.terrarium.adastra.api.systems.OxygenApi");
            api = type.getField("API").get(null);
            dimension = type.getMethod("hasOxygen", Level.class);
            position = type.getMethod("hasOxygen", Level.class, BlockPos.class);
            Class<?> gravityType = Class.forName("earth.terrarium.adastra.api.systems.GravityApi");
            gravityApi = gravityType.getField("API").get(null);
            gravity = gravityType.getMethod("getGravity", Entity.class);
        }
        Double gravity(Entity entity) throws ReflectiveOperationException { return ((Number) gravity.invoke(gravityApi, entity)).doubleValue(); }
        boolean airless(Level level) throws ReflectiveOperationException { return !(boolean) dimension.invoke(api, level); }
        boolean air(Level level, Vec3 point, Entity entity) throws ReflectiveOperationException {
            // A breathable dimension is policy, not a room override of another mod's vacuum policy.
            return airless(level) && (boolean) position.invoke(api, level, BlockPos.containing(point));
        }
    }
    private static final class Cosmos extends Adapter {
        final Method get, applyGravity, gravity;
        final java.lang.reflect.Field types;
        Cosmos() throws ReflectiveOperationException {
            Class<?> type = Class.forName("net.lointain.cosmos.network.CosmosModVariables$WorldVariables");
            get = type.getMethod("get", LevelAccessor.class);
            types = type.getField("dimension_type");
            applyGravity = Class.forName("net.lointain.cosmos.procedures.ApplyGravityLogicProcedure").getMethod("execute", LevelAccessor.class, String.class);
            gravity = Class.forName("net.lointain.cosmos.procedures.GravityDataProviderProcedure").getMethod("execute", LevelAccessor.class, String.class);
        }
        Double gravity(Entity entity) throws ReflectiveOperationException {
            String dimension = entity.level().dimension().location().toString();
            return (boolean) applyGravity.invoke(null, entity.level(), dimension)
                    ? ((Number) gravity.invoke(null, entity.level(), dimension)).doubleValue() : null;
        }
        boolean airless(Level level) throws ReflectiveOperationException {
            return "space".equals(((CompoundTag) types.get(get.invoke(null, level))).getString(level.dimension().location().toString()));
        }
    }
    private static final class Beyond extends Adapter {
        final Method dimension, get, areas, hermetic, air, contains, containsPosition, areaPosition;
        Beyond() throws ReflectiveOperationException {
            String base = "com.sierravanguard.beyond_oxygen.";
            dimension = Class.forName(base + "registry.BODimensions").getMethod("isUnbreathable", Level.class);
            Class<?> data = Class.forName(base + "utils.HermeticAreaData");
            Class<?> area = Class.forName(base + "utils.HermeticArea");
            get = data.getMethod("get", ServerLevel.class);
            areas = data.getMethod("getAreas");
            hermetic = area.getMethod("isHermetic");
            air = area.getMethod("hasAir");
            contains = area.getMethod("contains", Entity.class);
            containsPosition = area.getMethod("contains", BlockPos.class);
            areaPosition = Class.forName(base + "compat.CompatUtils").getMethod("getAreaBlockPos", Vec3.class, area);
        }
        boolean airless(Level level) throws ReflectiveOperationException { return (boolean) dimension.invoke(null, level); }
        boolean air(Level level, Vec3 point, Entity entity) throws ReflectiveOperationException {
            // Scan existing values only every cache refresh; ship areas can move outside their spatial index.
            for (Object area : ((java.util.Map<?, ?>) areas.invoke(get.invoke(null, level))).values()) {
                if (!(boolean) hermetic.invoke(area) || !(boolean) air.invoke(area)) continue;
                if (entity != null ? (boolean) contains.invoke(area, entity)
                        : (boolean) containsPosition.invoke(area, areaPosition.invoke(null, point, area))) return true;
            }
            return BubbleAtmosphere.hasAir(level, point, entity);
        }
    }
}
