package net.memezforbeanz.gravityapi.mixin.scope;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.memezforbeanz.gravityapi.util.VelocityFrames;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.portal.PortalInfo;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Scope state, and Entity#move as a local scope: callers outside one pass world-space movement. */
@Mixin(Entity.class)
public abstract class VelocityScopeEntityMixin implements VelocityFrames.Scoped {
    @Unique private int gravityapi$scopeDepth;
    @Unique private net.memezforbeanz.gravityapi.api.GravityDirection gravityapi$fieldFrame;

    @Override public int gravityapi$scopeDepth() { return gravityapi$scopeDepth; }
    @Override public void gravityapi$scopeDepth(int depth) { gravityapi$scopeDepth = depth; }
    @Override public net.memezforbeanz.gravityapi.api.GravityDirection gravityapi$fieldFrame() { return gravityapi$fieldFrame; }
    @Override public void gravityapi$fieldFrame(net.memezforbeanz.gravityapi.api.GravityDirection frame) { gravityapi$fieldFrame = frame; }

    @WrapMethod(method = "move")
    private void gravityapi$moveScope(MoverType type, Vec3 movement, Operation<Void> original) {
        Entity self = (Entity) (Object) this;
        boolean outermost = gravityapi$scopeDepth == 0;
        VelocityFrames.enter(self);
        try {
            // Inside a scope the movement is already local (vanilla passes its local velocity)
            original.call(type, outermost ? VelocityFrames.inFieldFrame(self, movement) : movement);
        } finally {
            VelocityFrames.exit(self);
        }
    }

    /** The portal exit speed is world space: build it from world velocity even mid-tick (portals trigger from baseTick). */
    @WrapMethod(method = "findDimensionEntryPoint")
    private PortalInfo gravityapi$portalWorldVelocity(ServerLevel destination, Operation<PortalInfo> original) {
        Entity self = (Entity) (Object) this;
        if (!VelocityFrames.isLocal(self)) return original.call(destination);
        Vec3 local = self.getDeltaMovement();
        self.setDeltaMovement(VelocityFrames.worldVelocity(self));
        try {
            return original.call(destination);
        } finally {
            self.setDeltaMovement(local);
        }
    }
}
