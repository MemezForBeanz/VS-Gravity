package net.memezforbeanz.gravityapi.rotation;

import net.memezforbeanz.gravityapi.placement.CubeRotation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.Vec3;
import java.lang.reflect.*;

/** Local neighbour coordinates for canSurvive and updateShape. Concrete Level casts are not supported. */
public record LocalNeighbourView(LevelReader level, BlockPos origin, CubeRotation rotation) implements InvocationHandler {
    public BlockPos world(BlockPos pos) {
        Vec3 offset = rotation.apply(Vec3.atLowerCornerOf(pos.subtract(origin)));
        return origin.offset((int) Math.round(offset.x), (int) Math.round(offset.y), (int) Math.round(offset.z));
    }
    public BlockPos local(BlockPos pos) {
        Vec3 offset = rotation.inverse(Vec3.atLowerCornerOf(pos.subtract(origin)));
        return origin.offset((int) Math.round(offset.x), (int) Math.round(offset.y), (int) Math.round(offset.z));
    }
    public LevelReader proxy() { return (LevelReader) Proxy.newProxyInstance(LevelReader.class.getClassLoader(), new Class<?>[]{LevelReader.class}, this); }
    /** A mutable view, for neighbour-shape updates that schedule ticks or write through the accessor. */
    public LevelAccessor accessor() {
        return (LevelAccessor) Proxy.newProxyInstance(LevelAccessor.class.getClassLoader(), new Class<?>[]{LevelAccessor.class}, this);
    }
    public static LocalNeighbourView of(Object object) {
        return object != null && Proxy.isProxyClass(object.getClass()) && Proxy.getInvocationHandler(object) instanceof LocalNeighbourView view ? view : null;
    }
    @Override public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        Object[] mapped = args == null ? null : args.clone();
        if (mapped != null) for (int i = 0; i < mapped.length; i++) {
            if (mapped[i] instanceof BlockPos pos) mapped[i] = world(pos);
            else if (mapped[i] instanceof net.minecraft.core.Direction direction) mapped[i] = rotation.apply(direction);
        }
        try { return method.invoke(level, mapped); } catch (InvocationTargetException exception) { throw exception.getCause(); }
    }
}
