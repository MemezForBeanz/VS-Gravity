package net.memezforbeanz.gravityapi.util;

import net.minecraft.world.entity.Entity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** TEMPORARY minecart diagnostics: one line per cart per ~2s per tag. Remove after the ship minecart fix. */
public final class CartDebug {
    private static final Logger LOGGER = LoggerFactory.getLogger("VSG-cart");
    private CartDebug() {}

    public static void log(Entity cart, String tag, String format, Object... args) {
        if ((cart.tickCount + cart.getId()) % 40 != 0) return;
        Object[] all = new Object[args.length + 3];
        all[0] = cart.level().isClientSide ? "CLIENT" : "SERVER";
        all[1] = cart.getId();
        all[2] = tag;
        System.arraycopy(args, 0, all, 3, args.length);
        LOGGER.info("[VSG-cart] {} #{} {} " + format, all);
    }

    /** For per-frame client calls: logs at most every ~2s of game time per cart. */
    public static boolean due(Entity cart) {
        return (cart.tickCount + cart.getId()) % 40 == 0;
    }
}
