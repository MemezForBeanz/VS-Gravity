package net.memezforbeanz.gravityapi.config;

/**
 * Lightweight cached snapshot of hot-path {@link GravityConfig} values so per-entity per-tick
 * loops avoid repeated {@code ForgeConfigSpec} lookups.
 */
public final class GravityConfigCache {
    private static final long REFRESH_INTERVAL_MS = 1000L;

    private static volatile long lastRefreshMs = 0L;
    private static volatile double gravityStrengthMultiplier = 1.0;
    private static volatile int effectLingerTicks = 5;
    private static volatile boolean smoothArbitraryGravity = true;
    private static volatile double maxGravityChangeAngle = 90.0;
    private static volatile boolean fieldFreeFall = true;
    private static volatile double fieldTiltSeconds = 1.5;
    private static volatile boolean adjustPositionAfterChangingGravity = true;
    private static volatile boolean capsuleCollision = true;

    private GravityConfigCache() {
    }

    public static void maybeRefresh() {
        long now = System.currentTimeMillis();
        if (now - lastRefreshMs < REFRESH_INTERVAL_MS) {
            return;
        }
        refreshNow(now);
    }

    public static void invalidate() {
        lastRefreshMs = 0L;
    }

    private static void refreshNow(long now) {
        lastRefreshMs = now;
        try {
            gravityStrengthMultiplier = GravityConfig.gravityStrengthMultiplier.get();
            effectLingerTicks = GravityConfig.effectLingerTicks.get();
            smoothArbitraryGravity = GravityConfig.smoothArbitraryGravity.get();
            maxGravityChangeAngle = GravityConfig.maxGravityChangeAngle.get();
            fieldFreeFall = GravityConfig.fieldFreeFall.get();
            fieldTiltSeconds = GravityConfig.fieldTiltSeconds.get();
            adjustPositionAfterChangingGravity = GravityConfig.adjustPositionAfterChangingGravity.get();
            capsuleCollision = GravityConfig.capsuleCollision.get();
        } catch (IllegalStateException | NullPointerException ignored) {
            // Config not yet loaded (e.g. early construction or unit tests): keep defaults
        }
    }

    public static double gravityStrengthMultiplier() {
        maybeRefresh();
        return gravityStrengthMultiplier;
    }

    public static int effectLingerTicks() {
        maybeRefresh();
        return effectLingerTicks;
    }

    public static boolean smoothArbitraryGravity() {
        maybeRefresh();
        return smoothArbitraryGravity;
    }

    public static double maxGravityChangeAngle() {
        maybeRefresh();
        return maxGravityChangeAngle;
    }

    public static boolean fieldFreeFall() {
        maybeRefresh();
        return fieldFreeFall;
    }

    public static double fieldTiltSeconds() {
        maybeRefresh();
        return fieldTiltSeconds;
    }

    public static boolean adjustPositionAfterChangingGravity() {
        maybeRefresh();
        return adjustPositionAfterChangingGravity;
    }

    public static boolean capsuleCollision() {
        maybeRefresh();
        return capsuleCollision;
    }
}
