package io.madoka.magic.space;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.SmithingRecipe;
import net.minecraftforge.network.PacketDistributor;

/** 预览分页和一次性确认令牌。客户端不会上传扣料清单或产物。 */
final class GemSpaceCraftPreview {
    static final int PAGE_SIZE = 4;
    private static final long LIFETIME = 20 * 120;

    private GemSpaceCraftPreview() {}

    enum Kind { STEP, OUTPUT, CONSUME, LEFTOVER, SHORTAGE }

    record Amount(ItemStack item, int count) {}

    record Row(Kind kind, int number, boolean smithing, boolean target, List<Amount> inputs, Amount output) {
        static Row item(Kind kind, Amount amount) {
            return new Row(kind, 0, false, false, List.of(), amount);
        }
    }

    record Pending(int ticket, long tick, boolean toStorage, GemSpaceCrafting.Batch batch,
                   List<Row> chain, List<Row> materials) {}

    record Request(int menuId, int ticket, ResourceLocation recipe, boolean toStorage, int amount,
                   ResourceLocation trimBase, ResourceLocation trimAddition) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(menuId).writeVarInt(ticket).writeResourceLocation(recipe);
            buf.writeBoolean(toStorage);
            buf.writeVarInt(amount);
            buf.writeNullable(trimBase, FriendlyByteBuf::writeResourceLocation);
            buf.writeNullable(trimAddition, FriendlyByteBuf::writeResourceLocation);
        }
        static Request decode(FriendlyByteBuf buf) {
            return new Request(buf.readVarInt(), buf.readVarInt(), buf.readResourceLocation(), buf.readBoolean(),
                    buf.readVarInt(), buf.readNullable(FriendlyByteBuf::readResourceLocation),
                    buf.readNullable(FriendlyByteBuf::readResourceLocation));
        }
    }

    record Page(int menuId, int ticket, boolean materials, int index) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(menuId).writeVarInt(ticket);
            buf.writeBoolean(materials);
            buf.writeVarInt(index);
        }
        static Page decode(FriendlyByteBuf buf) {
            return new Page(buf.readVarInt(), buf.readVarInt(), buf.readBoolean(), buf.readVarInt());
        }
    }

    record Confirm(int menuId, int ticket) {
        void encode(FriendlyByteBuf buf) { buf.writeVarInt(menuId).writeVarInt(ticket); }
        static Confirm decode(FriendlyByteBuf buf) { return new Confirm(buf.readVarInt(), buf.readVarInt()); }
    }

    record View(int menuId, int ticket, String failure, int produced, int chainPages, int materialPages,
                boolean materials, int page, List<Row> rows) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(menuId).writeVarInt(ticket).writeUtf(failure, 32).writeVarInt(produced)
                    .writeVarInt(chainPages).writeVarInt(materialPages);
            buf.writeBoolean(materials);
            buf.writeVarInt(page).writeVarInt(rows.size());
            for (Row row : rows) {
                buf.writeEnum(row.kind).writeVarInt(row.number);
                buf.writeBoolean(row.smithing);
                buf.writeBoolean(row.target);
                buf.writeVarInt(row.inputs.size());
                for (Amount input : row.inputs) writeAmount(buf, input);
                writeAmount(buf, row.output);
            }
        }
        static View decode(FriendlyByteBuf buf) {
            int menuId = buf.readVarInt();
            int ticket = buf.readVarInt();
            String failure = buf.readUtf(32);
            int produced = buf.readVarInt();
            int chainPages = buf.readVarInt();
            int materialPages = buf.readVarInt();
            boolean materials = buf.readBoolean();
            int page = buf.readVarInt();
            int length = readSize(buf, PAGE_SIZE);
            var rows = new ArrayList<Row>(length);
            for (int i = 0; i < length; i++) {
                Kind kind = buf.readEnum(Kind.class);
                int number = buf.readVarInt();
                boolean smithing = buf.readBoolean();
                boolean target = buf.readBoolean();
                int inputs = readSize(buf, 9);
                var stacks = new ArrayList<Amount>(inputs);
                for (int j = 0; j < inputs; j++) stacks.add(readAmount(buf));
                rows.add(new Row(kind, number, smithing, target, stacks, readAmount(buf)));
            }
            return new View(menuId, ticket, failure, produced, chainPages, materialPages, materials, page, rows);
        }
        private static int readSize(FriendlyByteBuf buf, int max) {
            int size = buf.readVarInt();
            if (size < 0 || size > max) throw new IllegalArgumentException("Gem space craft preview size: " + size);
            return size;
        }
        private static void writeAmount(FriendlyByteBuf buf, Amount amount) {
            buf.writeItem(amount.item).writeVarInt(amount.count);
        }
        private static Amount readAmount(FriendlyByteBuf buf) { return new Amount(buf.readItem(), buf.readVarInt()); }
    }

    static void request(ServerPlayer player, GemSpaceMenu menu, Request request) {
        menu.pendingCraft = null;
        long now = player.level().getGameTime();
        if (now - menu.lastCraftPreviewTick < 4 && menu.lastCraftPreviewTick != Long.MIN_VALUE) {
            fail(player, menu, request.ticket, "busy");
            return;
        }
        menu.lastCraftPreviewTick = now;
        if (request.amount < 1 || request.amount > GemSpaceCrafting.MAX_AMOUNT) {
            fail(player, menu, request.ticket, "amount_range");
            return;
        }
        var batch = GemSpaceCrafting.preview(player, menu, request.recipe, request.toStorage, request.amount,
                request.trimBase, request.trimAddition);
        var materials = new ArrayList<Row>();
        if (!batch.steps().isEmpty()) {
            for (Amount output : sum(batch.results())) materials.add(Row.item(Kind.OUTPUT, output));
            addDifference(materials, Kind.CONSUME, batch.original(), batch.remainder());
            addDifference(materials, Kind.LEFTOVER, batch.remainder(), batch.original());
        } else {
            for (Amount missing : sum(batch.missing().stream().map(GemSpaceCrafting.Missing::example).toList())) {
                materials.add(Row.item(Kind.SHORTAGE, missing));
            }
            batch.missing().stream().filter(m -> m.example().isEmpty()).distinct().forEach(m -> materials.add(
                    new Row(Kind.SHORTAGE, m.smithingSlot(), m.smithingSlot() != 0, false, List.of(), new Amount(ItemStack.EMPTY, 1))));
        }
        var pending = new Pending(request.ticket, now, request.toStorage, batch, chain(batch.steps(), request.recipe), materials);
        menu.pendingCraft = pending;
        sendPage(player, menu, pending, false, 0);
        sendPage(player, menu, pending, true, 0);
    }

    static void page(ServerPlayer player, GemSpaceMenu menu, Page page) {
        Pending pending = current(player, menu, page.ticket);
        if (pending == null) {
            fail(player, menu, page.ticket, "changed");
            return;
        }
        sendPage(player, menu, pending, page.materials, page.index);
    }

    static void confirm(ServerPlayer player, GemSpaceMenu menu, Confirm confirm) {
        Pending pending = current(player, menu, confirm.ticket);
        if (pending != null) menu.pendingCraft = null;
        if (pending == null || !GemSpaceCrafting.commit(player, menu, pending.batch, pending.toStorage)) {
            fail(player, menu, confirm.ticket, "changed");
            return;
        }
        GemSpace.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new GemSpace.CraftFeedback(menu.containerId,
                confirm.ticket, text(pending.toStorage ? "chain.stored" : "chain.given", pending.batch.produced())));
    }

    private static Pending current(ServerPlayer player, GemSpaceMenu menu, int ticket) {
        Pending pending = menu.pendingCraft;
        if (pending == null || pending.ticket != ticket) return null;
        if (player.level().getGameTime() - pending.tick > LIFETIME) {
            menu.pendingCraft = null;
            return null;
        }
        return pending;
    }

    private static void sendPage(ServerPlayer player, GemSpaceMenu menu, Pending pending, boolean materials, int page) {
        var rows = materials ? pending.materials : pending.chain;
        if (page < 0 || page >= pages(rows)) return;
        int start = page * PAGE_SIZE;
        GemSpace.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new View(menu.containerId, pending.ticket,
                pending.batch.failure(), pending.batch.produced(), pages(pending.chain), pages(pending.materials), materials,
                page, rows.subList(start, Math.min(start + PAGE_SIZE, rows.size()))));
    }

    private static void fail(ServerPlayer player, GemSpaceMenu menu, int ticket, String key) {
        GemSpace.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new View(menu.containerId, ticket, key, 0, 1, 1, true, 0, List.of()));
    }

    static Component text(String key, Object... args) {
        return Component.translatable("gui.madoka_magic.gem_space.craft." + key, args);
    }

    private static int pages(List<Row> rows) { return Math.max(1, (rows.size() + PAGE_SIZE - 1) / PAGE_SIZE); }

    private static List<Row> chain(List<GemSpaceCrafting.CraftStep> steps, ResourceLocation recipe) {
        var rows = new ArrayList<Row>();
        for (int start = 0; start < steps.size(); ) {
            var step = steps.get(start);
            int end = start + 1;
            while (end < steps.size() && identical(step, steps.get(end))) end++;
            int times = end - start;
            var inputs = sum(step.inputs());
            var scaled = inputs.stream().map(a -> new Amount(a.item, a.count * times)).toList();
            rows.add(new Row(Kind.STEP, rows.size() + 1, step.recipe() instanceof SmithingRecipe,
                    step.recipe().getId().equals(recipe), scaled, new Amount(step.result().copyWithCount(1), step.result().getCount() * times)));
            start = end;
        }
        return rows;
    }

    private static boolean identical(GemSpaceCrafting.CraftStep a, GemSpaceCrafting.CraftStep b) {
        if (a.recipe() != b.recipe() || !GemSpaceStore.same(a.result(), b.result())
                || a.result().getCount() != b.result().getCount()) return false;
        for (int i = 0; i < a.inputs().size(); i++) {
            if (!GemSpaceStore.same(a.inputs().get(i), b.inputs().get(i))) return false;
        }
        return true;
    }

    private static List<Amount> sum(List<ItemStack> stacks) {
        var totals = new ArrayList<Amount>();
        for (ItemStack stack : stacks) {
            if (stack.isEmpty()) continue;
            int i = 0;
            while (i < totals.size() && !GemSpaceStore.same(totals.get(i).item, stack)) i++;
            if (i == totals.size()) totals.add(new Amount(stack.copyWithCount(1), stack.getCount()));
            else totals.set(i, new Amount(totals.get(i).item, totals.get(i).count + stack.getCount()));
        }
        return totals;
    }

    private static void addDifference(List<Row> rows, Kind kind, List<GemSpaceStore.Entry> before,
                                      List<GemSpaceStore.Entry> after) {
        for (var item : before) {
            BigInteger difference = item.count();
            for (var next : after) {
                if (GemSpaceStore.same(next.item(), item.item())) {
                    difference = difference.subtract(next.count());
                    break;
                }
            }
            if (difference.signum() > 0) rows.add(Row.item(kind, new Amount(item.item(), difference.intValueExact())));
        }
    }
}
