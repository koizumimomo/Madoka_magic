package io.madoka.magic.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;
import java.util.UUID;

/** 救济之环的纯表现同步，不参与伤害或冷却计算。 */
public record SalvationWardFx(Kind kind, int entityId, UUID playerId, long start, long end, float angle) {
    public enum Kind { OPEN, SHATTER, CLEAR }

    public static void open(ServerPlayer owner, ServerPlayer watcher, long start, long end) {
        var fx = new SalvationWardFx(Kind.OPEN, owner.getId(), owner.getUUID(), start, end, 0);
        if (watcher == null) fx.broadcast(owner);
        else if (connected(watcher)) MadokaNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> watcher), fx);
    }

    public static void shatter(ServerPlayer owner, float angle) {
        new SalvationWardFx(Kind.SHATTER, owner.getId(), owner.getUUID(), 0, 0, angle).broadcast(owner);
    }

    public static void clear(ServerPlayer owner) {
        new SalvationWardFx(Kind.CLEAR, owner.getId(), owner.getUUID(), 0, 0, 0).broadcast(owner);
    }

    private void broadcast(ServerPlayer owner) {
        if (connected(owner)) {
            MadokaNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> owner), this);
        }
    }

    private static boolean connected(ServerPlayer player) {
        return player.connection != null && player.connection.connection.channel() != null;
    }

    static void register(SimpleChannel channel, int id) {
        channel.registerMessage(id, SalvationWardFx.class, SalvationWardFx::encode, SalvationWardFx::decode,
                (msg, context) -> {
                    var ctx = context.get();
                    ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                            () -> () -> io.madoka.magic.client.renderer.SalvationWardVisuals.accept(msg)));
                    ctx.setPacketHandled(true);
                }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    private static void encode(SalvationWardFx msg, FriendlyByteBuf buf) {
        buf.writeEnum(msg.kind);
        buf.writeVarInt(msg.entityId);
        buf.writeUUID(msg.playerId);
        if (msg.kind == Kind.OPEN) {
            buf.writeVarLong(msg.start);
            buf.writeVarLong(msg.end);
        } else if (msg.kind == Kind.SHATTER) {
            buf.writeFloat(msg.angle);
        }
    }

    private static SalvationWardFx decode(FriendlyByteBuf buf) {
        var kind = buf.readEnum(Kind.class);
        int id = buf.readVarInt();
        UUID player = buf.readUUID();
        return switch (kind) {
            case OPEN -> new SalvationWardFx(kind, id, player, buf.readVarLong(), buf.readVarLong(), 0);
            case SHATTER -> new SalvationWardFx(kind, id, player, 0, 0, buf.readFloat());
            case CLEAR -> new SalvationWardFx(kind, id, player, 0, 0, 0);
        };
    }
}
