package io.madoka.magic.guide;

import com.mojang.brigadier.CommandDispatcher;
import io.madoka.magic.MadokaMagic;
import io.madoka.magic.data.PlayerMadokaData;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerSleepInBedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * 丘比的引导对话。
 *
 * <p>装在包里就播 ChatBox 对话框（数据包见 {@code data/madoka_magic/chatbox/}），
 * 没装就退化成一行动作栏提示。每个场景只播一次，标记存在玩家的
 * {@code madoka_magic_qb} 标签里。</p>
 *
 * <p>对话末尾的「之后都别出现在我面前」会写入 {@code optout}，
 * 之后所有场景都不再触发；需要重新看就用 {@code /madoka_magic qb on}。</p>
 */
@Mod.EventBusSubscriber(modid = MadokaMagic.MODID)
public final class QbGuide {

    private static final String KEY = "madoka_magic_qb";
    private static final String CHATBOX = "chatbox";
    private static final int CHECK_INTERVAL = 20;

    private QbGuide() {
    }

    // ------------------------------------------------------------ 触发

    @SubscribeEvent
    public static void onSleep(PlayerSleepInBedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (PlayerMadokaData.of(player).isContracted()) return;
        maybePlay(player, "sleep");
    }

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        if (player.tickCount % CHECK_INTERVAL != 0 || !player.isAlive()) return;
        if (out(player) || player.isSpectator()) return;

        PlayerMadokaData data = PlayerMadokaData.of(player);
        if (!data.isContracted()) {
            // 拿到了契约但还没用：蛊惑。
            if (hasContract(player)) maybePlay(player, "contract");
            return;
        }
        if (!seen(player, "tutorial")) {
            // 没在睡前聊过就直接签约：先惊讶一句，再讲基础。
            if (!seen(player, "sleep")) maybePlay(player, "surprise");
            maybePlay(player, "tutorial");
            return;
        }
        if (data.isWitchPath()) {
            maybePlay(player, "witch");
            return;
        }
        if (data.getTaint() >= 60.0F) maybePlay(player, "half");
        if (hasGriefSeed(player)) maybePlay(player, "seed");
    }

    // ------------------------------------------------------------ 播放

    private static void maybePlay(ServerPlayer player, String scene) {
        if (out(player) || seen(player, scene)) return;
        flags(player).putBoolean(scene, true);
        if (chatBoxAvailable(player)) {
            player.getServer().getCommands().performPrefixedCommand(
                    player.createCommandSourceStack().withSuppressedOutput().withPermission(4),
                    "chatbox skip madoka_magic:qb " + scene);
        } else {
            player.displayClientMessage(
                    Component.translatable("chatbox.madoka_magic.qb.fallback." + scene), false);
        }
    }

    private static boolean chatBoxAvailable(ServerPlayer player) {
        return ModList.get().isLoaded(CHATBOX) && player.getServer() != null
                && player.getServer().getCommands().getDispatcher().getRoot().getChild(CHATBOX) != null;
    }

    // ------------------------------------------------------------ 命令

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal("madoka_magic")
                .then(Commands.literal("qb")
                        .then(Commands.literal("on").executes(ctx -> {
                            setOut(ctx.getSource().getPlayerOrException(), false);
                            return 1;
                        }))
                        .then(Commands.literal("off").executes(ctx -> {
                            setOut(ctx.getSource().getPlayerOrException(), true);
                            return 1;
                        }))));
    }

    private static void setOut(Player player, boolean value) {
        flags(player).putBoolean("optout", value);
        if (!value) {
            // 重新打开时把已播标记清掉，否则只会有「我已经听过了」的效果。
            CompoundTag flags = flags(player);
            for (String scene : new String[]{"sleep", "contract", "surprise", "tutorial", "half", "seed", "witch"}) {
                flags.remove(scene);
            }
        }
    }

    // ------------------------------------------------------------ 状态

    private static CompoundTag flags(Player player) {
        CompoundTag data = player.getPersistentData();
        if (!data.contains(KEY, Tag.TAG_COMPOUND)) data.put(KEY, new CompoundTag());
        return data.getCompound(KEY);
    }

    private static boolean seen(Player player, String scene) {
        return flags(player).getBoolean(scene);
    }

    private static boolean out(Player player) {
        return flags(player).getBoolean("optout");
    }

    private static boolean hasContract(Player player) {
        for (ItemStack stack : player.getInventory().items) {
            if (isContract(stack)) return true;
        }
        for (ItemStack stack : player.getInventory().offhand) {
            if (isContract(stack)) return true;
        }
        return false;
    }

    private static boolean isContract(ItemStack stack) {
        String path = pathOf(stack);
        return path.startsWith("contract") && !path.startsWith("contract_weapon");
    }

    private static boolean hasGriefSeed(Player player) {
        for (ItemStack stack : player.getInventory().items) {
            if (pathOf(stack).startsWith("grief_seed")) return true;
        }
        for (ItemStack stack : player.getInventory().offhand) {
            if (pathOf(stack).startsWith("grief_seed")) return true;
        }
        return false;
    }

    private static String pathOf(ItemStack stack) {
        if (stack.isEmpty()) return "";
        var id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return id != null && MadokaMagic.MODID.equals(id.getNamespace()) ? id.getPath() : "";
    }
}
