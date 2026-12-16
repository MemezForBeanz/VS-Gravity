package net.memezforbeanz.gravityapi.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.memezforbeanz.gravityapi.atmosphere.AtmosphereState;
import net.memezforbeanz.gravityapi.util.GCUtil;

/** Authoritative atmosphere for the owner and all tracking clients. */
public record UpdateAtmospherePacket(java.util.UUID entity, ResourceLocation dimension, boolean vacuum) {
    public UpdateAtmospherePacket(FriendlyByteBuf buf) { this(buf.readUUID(), buf.readResourceLocation(), buf.readBoolean()); }
    public void encode(FriendlyByteBuf buf) { buf.writeUUID(entity); buf.writeResourceLocation(dimension); buf.writeBoolean(vacuum); }
    public static void handle(UpdateAtmospherePacket packet, java.util.function.Supplier<dev.architectury.networking.NetworkManager.PacketContext> context) {
        context.get().queue(() -> GCUtil.getClientLevel(level -> {
            if (!level.dimension().location().equals(packet.dimension)) return;
            net.minecraft.world.entity.Entity entity = GCUtil.getEntityByUUID(level, packet.entity);
            if (entity != null) ((AtmosphereState.Holder) entity).gravityapi$atmosphere().sync(level, packet.vacuum);
        }));
    }
}
