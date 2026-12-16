package net.memezforbeanz.gravityapi.compat.vs2;

import net.memezforbeanz.gravityapi.api.GravityChangerAPI;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.valkyrienskies.core.api.ships.ClientShip;
import org.valkyrienskies.core.api.ships.LoadedShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * Client, VS2 only: a minecart rider placed on its seat at render time, through the ship's render transform (the one
 * the cart is drawn with), as VS2 does for its own mounted entities. Placed once a tick through the physics transform,
 * the camera shook against the cart on a rotating ship.
 */
public final class VS2RenderSeat {
    private VS2RenderSeat() {}

    /** The render rotation (ship to world) of the ship a shipyard entity lives in; null off ships. */
    public static org.joml.Quaternionf renderRotation(Entity shipEntity) {
        LoadedShip ship = VSGameUtilsKt.getLoadedShipManagingPos(shipEntity.level(), shipEntity.blockPosition());
        if (!(ship instanceof ClientShip clientShip)) return null;
        var r = clientShip.getRenderTransform().getShipToWorldRotation();
        return new org.joml.Quaternionf((float) r.x(), (float) r.y(), (float) r.z(), (float) r.w());
    }

    public static void place(Entity rider, float partialTick) {
        if (!(rider.getVehicle() instanceof AbstractMinecart cart)) return;
        LoadedShip ship = VSGameUtilsKt.getLoadedShipManagingPos(cart.level(), cart.blockPosition());
        if (!(ship instanceof ClientShip clientShip)) return;
        Vec3 up = GravityChangerAPI.getGravityDirectionVec(cart).getVector().scale(-1);
        double offset = cart.getPassengersRidingOffset() + rider.getMyRidingOffset();
        double x = Mth.lerp(partialTick, cart.xo, cart.getX()) + up.x * offset;
        double y = Mth.lerp(partialTick, cart.yo, cart.getY()) + up.y * offset;
        double z = Mth.lerp(partialTick, cart.zo, cart.getZ()) + up.z * offset;
        Vector3d world = clientShip.getRenderTransform().getShipToWorld().transformPosition(new Vector3d(x, y, z));
        rider.setPos(world.x, world.y, world.z);
        rider.xo = world.x; rider.yo = world.y; rider.zo = world.z;
        rider.xOld = world.x; rider.yOld = world.y; rider.zOld = world.z;
    }
}
