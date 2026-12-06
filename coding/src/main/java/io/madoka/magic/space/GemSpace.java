package io.madoka.magic.space;

import java.math.BigInteger;
import java.util.ArrayList;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkHooks;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** 此模块的独立注册入口。 */
public final class GemSpace {
    public static final String MOD_ID = io.madoka.magic.MadokaMagic.MODID;
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(ForgeRegistries.MENU_TYPES, MOD_ID);
    static final RegistryObject<MenuType<GemSpaceMenu>> MENU = MENUS.register("gem_space", () -> IForgeMenuType.create(GemSpaceMenu::new));
    private static final String PROTOCOL = "9";
    static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath(MOD_ID, "gem_space"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    private GemSpace() {}

    public static void register(IEventBus modBus) {
        MENUS.register(modBus);
        MinecraftForge.EVENT_BUS.register(GemSpaceEvents.class);
        CHANNEL.messageBuilder(Open.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder((msg, buf) -> {}).decoder(buf -> new Open())
                .consumerMainThread((msg, ctx) -> {
                    ServerPlayer player = ctx.get().getSender();
                    if (player == null || player.containerMenu != player.inventoryMenu) return;
                    if (GemSpacePlayerData.isContracted(player)) open(player, GemSpaceStation.NONE, false);
                    else player.displayClientMessage(Component.translatable("gui.madoka_magic.gem_space.contract"), true);
                }).add();
        CHANNEL.messageBuilder(Action.class, 1, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Action::encode).decoder(Action::decode)
                .consumerMainThread((msg, ctx) -> {
                    ServerPlayer player = ctx.get().getSender();
                    if (player != null && player.containerMenu instanceof GemSpaceMenu menu && menu.containerId == msg.menuId) {
                        menu.use(player, msg.version, msg.action, msg.mode);
                    }
                }).add();
        CHANNEL.messageBuilder(Rename.class, 2, NetworkDirection.PLAY_TO_SERVER)
                .encoder((msg, buf) -> buf.writeVarInt(msg.menuId).writeUtf(msg.name, 50))
                .decoder(buf -> new Rename(buf.readVarInt(), buf.readUtf(50)))
                .consumerMainThread((msg, ctx) -> {
                    ServerPlayer player = ctx.get().getSender();
                    if (player != null && player.containerMenu instanceof GemSpaceMenu menu
                            && menu.containerId == msg.menuId && menu.stillValid(player)) menu.rename(msg.name);
                }).add();
        CHANNEL.messageBuilder(Snapshot.class, 3, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Snapshot::encode).decoder(Snapshot::decode)
                .consumerMainThread((msg, ctx) -> GemSpaceClient.apply(msg)).add();
        CHANNEL.messageBuilder(CollectContainer.class, 4, NetworkDirection.PLAY_TO_SERVER)
                .encoder((msg, buf) -> buf.writeVarInt(msg.menuId))
                .decoder(buf -> new CollectContainer(buf.readVarInt()))
                .consumerMainThread((msg, ctx) -> {
                    ServerPlayer player = ctx.get().getSender();
                    if (player != null) GemSpaceContainerTransfer.collect(player, msg.menuId);
                }).add();
        CHANNEL.messageBuilder(CraftStored.class, 5, NetworkDirection.PLAY_TO_SERVER)
                .encoder((msg, buf) -> {
                    buf.writeVarInt(msg.menuId()).writeResourceLocation(msg.recipeId());
                    buf.writeBoolean(msg.toStorage());
                    buf.writeVarInt(msg.amount());
                })
                .decoder(buf -> new CraftStored(buf.readVarInt(), buf.readResourceLocation(), buf.readBoolean(), buf.readVarInt()))
                .consumerMainThread((msg, ctx) -> {
                    ServerPlayer player = ctx.get().getSender();
                    if (player != null && player.containerMenu instanceof GemSpaceMenu menu
                            && menu.containerId == msg.menuId && menu.stillValid(player)) {
                        long tick = player.level().getGameTime();
                        if (menu.lastStoredCraftTick == tick) return;
                        menu.lastStoredCraftTick = tick;
                        GemSpaceCrafting.craft(player, menu, msg.recipeId, msg.toStorage, msg.amount);
                    }
                }).add();
        CHANNEL.messageBuilder(CraftFeedback.class, 6, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((msg, buf) -> buf.writeVarInt(msg.menuId).writeComponent(msg.text))
                .decoder(buf -> new CraftFeedback(buf.readVarInt(), buf.readComponent()))
                .consumerMainThread((msg, ctx) -> GemSpaceClient.apply(msg)).add();
    }

    /** <p>工作台常驻，打开侧边工具时保留九宫格里的材料。</p> */
    static void open(ServerPlayer player, GemSpaceStation extra, boolean recovered) {
        if (!player.isAlive() || player.isSpectator() || !GemSpacePlayerData.isContracted(player)) return;
        var craftingInputs = player.containerMenu instanceof GemSpaceMenu previous
                ? previous.detachCraftingInputs() : java.util.List.<net.minecraft.world.item.ItemStack>of();
        try {
            NetworkHooks.openScreen(player, new SimpleMenuProvider((id, inventory, owner) -> {
                GemSpaceMenu menu = new GemSpaceMenu(id, inventory, extra);
                menu.setSection(recovered);
                return menu;
            }, Component.translatable("gui.madoka_magic.gem_space.title")), buf -> buf.writeEnum(extra));
        } finally {
            if (player.containerMenu instanceof GemSpaceMenu next) {
                next.restoreCraftingInputs(craftingInputs);
            } else {
                for (var stack : craftingInputs) player.getInventory().placeItemBackInInventory(stack);
            }
        }
    }

    record Open() {}
    record Rename(int menuId, String name) {}
    record CollectContainer(int menuId) {}
    record CraftStored(int menuId, ResourceLocation recipeId, boolean toStorage, int amount) {}
    record CraftFeedback(int menuId, Component text) {}

    record Action(int menuId, int version, int action, int mode) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(menuId).writeVarInt(version).writeVarInt(action).writeByte(mode);
        }

        static Action decode(FriendlyByteBuf buf) {
            return new Action(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readUnsignedByte());
        }
    }

    record Snapshot(int menuId, int offset, boolean complete, GemSpaceMenu.View view) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(menuId).writeVarInt(view.revision()).writeVarInt(offset).writeBoolean(complete);
            buf.writeBoolean(view.recovery());
            buf.writeVarInt(view.count()).writeVarInt(view.capacity());
            buf.writeVarInt(view.recoveredCount()).writeVarInt(view.stations()).writeVarInt(view.entries().size());
            for (GemSpaceStore.Entry entry : view.entries()) {
                buf.writeItemStack(entry.item(), false);
                buf.writeUtf(entry.count().toString());
            }
        }

        static Snapshot decode(FriendlyByteBuf buf) {
            int id = buf.readVarInt();
            int revision = buf.readVarInt();
            int offset = buf.readVarInt();
            boolean complete = buf.readBoolean();
            boolean recovery = buf.readBoolean();
            int occupied = buf.readVarInt();
            int capacity = buf.readVarInt();
            int recovered = buf.readVarInt();
            int stations = buf.readVarInt();
            int length = buf.readVarInt();
            if (length < 0 || length > GemSpaceMenu.PAGE_SIZE) throw new IllegalArgumentException("Gem space page size: " + length);
            var entries = new ArrayList<GemSpaceStore.Entry>(length);
            for (int i = 0; i < length; i++) {
                entries.add(new GemSpaceStore.Entry(buf.readItem(), new BigInteger(buf.readUtf())));
            }
            return new Snapshot(id, offset, complete, new GemSpaceMenu.View(revision, recovery,
                    occupied, capacity, recovered, stations, entries));
        }
    }
}
