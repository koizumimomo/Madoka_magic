package io.madoka.magic.network;

import io.madoka.magic.block.AltarBlockEntity;
import io.madoka.magic.entity.WitchStage;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;
import java.util.UUID;

/** 客户端只回答是否同意，不指定实际推进的阶段或扣除的材料。 */
public record StagePrompt(BlockPos pos, UUID token, WitchStage next) {
    private record Answer(BlockPos pos, UUID token, boolean accepted) {}

    static void register(SimpleChannel channel, int id) {
        channel.registerMessage(id, StagePrompt.class, (m, buf) -> {
            buf.writeBlockPos(m.pos);
            buf.writeUUID(m.token);
            buf.writeEnum(m.next);
        }, buf -> new StagePrompt(buf.readBlockPos(), buf.readUUID(), buf.readEnum(WitchStage.class)), (m, context) -> {
            var ctx = context.get();
            ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> io.madoka.magic.client.MagicalGirlInfoScreen.confirmStage(m)));
            ctx.setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        channel.registerMessage(id + 1, Answer.class, (m, buf) -> {
            buf.writeBlockPos(m.pos);
            buf.writeUUID(m.token);
            buf.writeBoolean(m.accepted);
        }, buf -> new Answer(buf.readBlockPos(), buf.readUUID(), buf.readBoolean()), (m, context) -> {
            var ctx = context.get();
            ctx.enqueueWork(() -> {
                ServerPlayer player = ctx.getSender();
                if (player == null) return;
                var level = player.serverLevel();
                boolean valid = m.pos.closerToCenterThan(player.position(), 6.0D) && level.hasChunkAt(m.pos)
                        && level.getBlockEntity(m.pos) instanceof AltarBlockEntity altar
                        && altar.answerStage(player, m.token, m.accepted);
                if (m.accepted && !valid) {
                    player.displayClientMessage(Component.translatable("message.madoka_magic.stage.expired"), false);
                }
            });
            ctx.setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
    }

    public void send(ServerPlayer player) {
        MadokaNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), this);
    }

    public void respond(boolean accepted) {
        MadokaNetwork.CHANNEL.sendToServer(new Answer(pos, token, accepted));
    }
}
