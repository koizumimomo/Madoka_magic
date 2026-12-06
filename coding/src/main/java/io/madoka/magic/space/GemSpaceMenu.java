package io.madoka.magic.space;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.PacketDistributor;

public final class GemSpaceMenu extends AbstractContainerMenu {
    static final int PAGE_SIZE = 45;
    static final int DEPOSIT = -1;
    static final int RECOVERY = -2;
    static final int STATION = -10;
    static final int WIDTH = 276;
    static final int HEIGHT = 220;

    static final int BUTTON_ENABLED = 0;
    static final int BUTTON_THRESHOLD = 1;
    static final int BUTTON_MODE = 2;
    static final int BUTTON_PRIORITY = 3;
    static final int BUTTON_HALF_WITCH = 4;
    static final int BUTTON_ATTRACT = 5;
    static final int BUTTON_TAINT = 6;
    static final int STONE_RECIPE = -100;

    static final int DATA_ENABLED = 0;
    static final int DATA_THRESHOLD = 1;
    static final int DATA_MODE = 2;
    static final int DATA_PRIORITY = 3;
    static final int DATA_HALF_WITCH = 4;
    static final int DATA_ATTRACT = 5;
    static final int DATA_TAINT = 6;

    final Player owner;
    long lastStoredCraftTick = Long.MIN_VALUE;
    private boolean craftToStorage = true;
    private int craftAmount = 1;
    net.minecraft.network.chat.Component craftFeedback;
    long craftFeedbackUntil;

    boolean craftToStorage() { return craftToStorage; }
    void setCraftToStorage(boolean value) { craftToStorage = value; }
    int craftAmount() { return craftAmount; }
    void cycleCraftAmount() { craftAmount = craftAmount == 1 ? 8 : craftAmount == 8 ? 16 : craftAmount == 16 ? 32 : 1; }
    /** 主工作台：画在右侧工作区里。 */
    final GemSpaceStation station;
    final AbstractContainerMenu stationMenu;
    final int stationSlots;
    /** 左侧点开的第二个工作台：浮窗显示。 */
    final GemSpaceStation extra;
    final AbstractContainerMenu extraMenu;
    final int extraSlots;
    /** 第一个非工作台的辅助格（喂食白名单）下标。 */
    final int auxStart;
    /** 客户端置 true，关掉原版对工作格的渲染和命中（坐标写死在 1.20.1 里是 final）。 */
    boolean hideStationSlots;
    boolean hideFeedSlots;
    final GemSpaceFeed feed;
    final SimpleContainer feedItems;
    private final DataSlot[] synced = new DataSlot[7];
    private boolean loadingFeed = true;
    private boolean recovered;
    private int revision;
    private net.minecraft.nbt.CompoundTag lastStoreTag;
    private int lastCapacity = -1;
    View view = View.empty();
    final List<GemSpaceStore.Entry> pendingEntries = new ArrayList<>();
    int pendingRevision;

    record View(int revision, boolean recovery, int count, int capacity, int recoveredCount, int stations,
                List<GemSpaceStore.Entry> entries) {
        static View empty() {
            return new View(0, false, 0, 90, 0, 0, List.of());
        }
    }

    public GemSpaceMenu(int id, Inventory inventory, FriendlyByteBuf data) {
        this(id, inventory, data.readEnum(GemSpaceStation.class));
    }

    GemSpaceMenu(int id, Inventory inventory, GemSpaceStation extra) {
        super(GemSpace.MENU.get(), id);
        owner = inventory.player;
        station = GemSpaceStation.CRAFTING;
        this.extra = extra.isTool() ? extra : GemSpaceStation.NONE;
        stationMenu = station.create(this, inventory);
        // 注意：原版菜单会把自己的玩家背包格也加进 slots，这里只能用工位声明的格数。
        stationSlots = stationMenu == null ? 0 : station.slots;
        for (int i = 0; i < stationSlots; i++) {
            addSlot(new StationSlot(stationMenu.getSlot(i), station.x(i), station.y(i)));
        }
        extraMenu = this.extra.create(this, inventory);
        extraSlots = extraMenu == null ? 0 : this.extra.slots;
        for (int i = 0; i < extraSlots; i++) {
            addSlot(new StationSlot(extraMenu.getSlot(i), this.extra.x(i), this.extra.y(i)));
        }
        auxStart = stationSlots + extraSlots;

        // 喂食设置：白名单 8 格跟着菜单走，面板由客户端自己画。
        feed = owner instanceof ServerPlayer server ? GemSpaceFeed.read(server) : new GemSpaceFeed();
        feedItems = new SimpleContainer(GemSpaceFeed.WHITELIST_SIZE) {
            @Override
            public void setChanged() {
                super.setChanged();
                if (!loadingFeed) saveFeed();
            }
        };
        for (int i = 0; i < GemSpaceFeed.WHITELIST_SIZE; i++) {
            ItemStack stack = feed.whitelist[i];
            feedItems.setItem(i, stack == null ? ItemStack.EMPTY : stack.copy());
        }
        for (int i = 0; i < GemSpaceFeed.WHITELIST_SIZE; i++) {
            addSlot(new FoodSlot(feedItems, i, 0, 0));
        }

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, 139 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, col, 8 + col * 18, 197));

        if (extraMenu instanceof AnvilMenu anvil) {
            addDataSlot(new DataSlot() {
                @Override public int get() { return anvil.getCost(); }
                @Override public void set(int value) { anvil.setMaximumCost(value); }
            });
        }
        if (extraMenu instanceof StonecutterMenu stone) {
            addDataSlot(new DataSlot() {
                @Override public int get() { return stone.getSelectedRecipeIndex(); }
                @Override public void set(int value) {
                    // 原版子菜单的第 0 个数据槽是配方索引。产物仍由外层菜单同步。
                    stone.setData(0, value);
                }
            });
        }
        synced[DATA_ENABLED] = addDataSlot(flag(() -> feed.enabled, value -> feed.enabled = value));
        synced[DATA_THRESHOLD] = addDataSlot(new DataSlot() {
            @Override public int get() { return GemSpaceFeed.thresholdIndex(feed.threshold); }
            @Override public void set(int value) { feed.threshold = GemSpaceFeed.thresholdAt(value); }
        });
        synced[DATA_MODE] = addDataSlot(new DataSlot() {
            @Override public int get() { return feed.mode.ordinal(); }
            @Override public void set(int value) { feed.mode = cycle(GemSpaceFeed.Mode.values(), value); }
        });
        synced[DATA_PRIORITY] = addDataSlot(new DataSlot() {
            @Override public int get() { return feed.priority.ordinal(); }
            @Override public void set(int value) { feed.priority = cycle(GemSpaceFeed.Priority.values(), value); }
        });
        synced[DATA_HALF_WITCH] = addDataSlot(flag(() -> feed.blockHalfWitch, value -> feed.blockHalfWitch = value));
        synced[DATA_ATTRACT] = addDataSlot(flag(() -> feed.attractTaint, value -> feed.attractTaint = value));
        synced[DATA_TAINT] = addDataSlot(new DataSlot() {
            @Override public int get() { return feed.taintMode.ordinal(); }
            @Override public void set(int value) { feed.taintMode = cycle(GemSpaceFeed.Taint.values(), value); }
        });
        loadingFeed = false;
    }

    private static DataSlot flag(java.util.function.BooleanSupplier getter, java.util.function.Consumer<Boolean> setter) {
        return new DataSlot() {
            @Override public int get() { return getter.getAsBoolean() ? 1 : 0; }
            @Override public void set(int value) { setter.accept(value != 0); }
        };
    }

    private static <E extends Enum<E>> E cycle(E[] values, int ordinal) {
        return values[Math.floorMod(ordinal, values.length)];
    }

    /** 客户端读同步过的喂食设置。 */
    int feedValue(int index) {
        return synced[index] == null ? 0 : synced[index].get();
    }

    private void saveFeed() {
        for (int i = 0; i < GemSpaceFeed.WHITELIST_SIZE; i++) {
            ItemStack stack = feedItems.getItem(i);
            feed.whitelist[i] = stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1);
        }
        if (owner instanceof ServerPlayer server) feed.save(server);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (player != owner || !(player instanceof ServerPlayer server)) return false;
        if (!stillValid(player)) return false;
        switch (id) {
            case BUTTON_ENABLED -> feed.enabled = !feed.enabled;
            case BUTTON_THRESHOLD -> feed.threshold = GemSpaceFeed.thresholdAt(GemSpaceFeed.thresholdIndex(feed.threshold) + 1);
            case BUTTON_MODE -> feed.mode = feed.mode.next();
            case BUTTON_PRIORITY -> feed.priority = feed.priority.next();
            case BUTTON_HALF_WITCH -> feed.blockHalfWitch = !feed.blockHalfWitch;
            case BUTTON_ATTRACT -> feed.attractTaint = !feed.attractTaint;
            case BUTTON_TAINT -> feed.taintMode = feed.taintMode.next();
            default -> {
                return false;
            }
        }
        feed.save(server);
        broadcastChanges();
        return true;
    }

    void setSection(boolean recovered) {
        this.recovered = recovered;
    }

    @Override
    public boolean stillValid(Player player) {
        return player == owner && player.isAlive() && !player.isSpectator()
                && (player.level().isClientSide || GemSpacePlayerData.isContracted(player));
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (owner instanceof ServerPlayer player && player.containerMenu == this && stillValid(player)) {
            var tag = GemSpaceStore.savedTag(player);
            int capacity = GemSpaceStore.capacity(player);
            if (tag != lastStoreTag || capacity != lastCapacity || view.revision == 0) {
                syncView(player, GemSpaceStore.read(tag));
            }
        }
    }

    private void syncView(ServerPlayer player, GemSpaceStore store) {
        int capacity = GemSpaceStore.capacity(player);
        lastStoreTag = GemSpaceStore.savedTag(player);
        lastCapacity = capacity;
        List<GemSpaceStore.Entry> list = recovered ? store.recovery : store.entries;
        int stations = 0;
        for (GemSpaceStation candidate : GemSpaceStation.values()) {
            if (candidate.available(store)) stations |= 1 << candidate.ordinal();
        }
        if (view.revision != 0 && view.recovery == recovered && view.count == store.entries.size()
                && view.capacity == capacity && view.recoveredCount == store.recovery.size()
                && view.stations == stations && sameEntries(view.entries, list)) return;
        view = new View(++revision, recovered, store.entries.size(), capacity, store.recovery.size(), stations, List.copyOf(list));
        var recipient = PacketDistributor.PLAYER.with(() -> player);
        // 同步当前分区的全部条目，客户端才能用自身语言搜索整个分区。
        for (int start = 0; start < Math.max(1, list.size()); start += PAGE_SIZE) {
            int end = Math.min(start + PAGE_SIZE, list.size());
            GemSpace.CHANNEL.send(recipient, new GemSpace.Snapshot(containerId, start, end == list.size(),
                    new View(revision, recovered, view.count, capacity, view.recoveredCount, stations,
                            view.entries.subList(start, end))));
        }
    }

    private static boolean sameEntries(List<GemSpaceStore.Entry> a, List<GemSpaceStore.Entry> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            if (!GemSpaceStore.same(a.get(i).item(), b.get(i).item()) || !a.get(i).count().equals(b.get(i).count())) return false;
        }
        return true;
    }

    void use(ServerPlayer player, int version, int action, int mode) {
        if (!stillValid(player)) return;
        if (mode < 0 || mode > 2) return;
        if (action <= STONE_RECIPE) {
            int recipe = STONE_RECIPE - action;
            if (mode == 0 && extraMenu instanceof StonecutterMenu stone && stone.hasInputItem()
                    && recipe < stone.getNumRecipes()) {
                stone.clickMenuButton(player, recipe);
                broadcastChanges();
            }
            return;
        }
        GemSpaceStore store = GemSpaceStore.read(player);
        // 客户端只发送原分区下标。分区内容变化后，拒绝继续使用旧下标。
        syncView(player, store);
        if (version != revision && action >= 0) return;
        if (action >= STATION && action < STATION + GemSpaceStation.values().length) {
            GemSpaceStation selected = GemSpaceStation.values()[action - STATION];
            if (!getCarried().isEmpty() || !selected.isTool()) return;
            if (selected == extra) {
                GemSpace.open(player, GemSpaceStation.NONE, recovered);
            } else if (selected.available(store)) {
                GemSpace.open(player, selected, recovered);
            }
            return;
        }
        switch (action) {
            case RECOVERY -> recovered = !recovered;
            case DEPOSIT -> depositCarried(player, store);
            default -> {
                if (action >= 0 && action < view.entries.size()) useCell(player, store, action, mode);
            }
        }
        syncView(player, store);
        super.broadcastChanges();
    }

    private void useCell(ServerPlayer player, GemSpaceStore store, int index, int mode) {
        List<GemSpaceStore.Entry> list = recovered ? store.recovery : store.entries;
        ItemStack carried = getCarried();
        GemSpaceStore.Entry entry = list.get(index);
        if (!carried.isEmpty() && mode != 1 && !recovered && GemSpaceStore.same(carried, entry.item())) {
            depositCarried(player, store);
            return;
        }
        int max = entry.item().getMaxStackSize();
        if (mode != 2) {
            if (!carried.isEmpty() && !GemSpaceStore.same(carried, entry.item())) return;
            max = Math.min(mode == 1 ? 1 : max, max - carried.getCount());
        }
        // 浮窗开启时，给它保留一件对应工具。
        if (!recovered && extra.matches(entry.item().getItem())
                && list.stream().filter(other -> extra.matches(other.item().getItem())).count() == 1) {
            max = entry.count().subtract(BigInteger.ONE).min(BigInteger.valueOf(max)).intValue();
        }
        if (max <= 0) return;
        ItemStack taken = entry.stack(max);
        int amount = taken.getCount();
        if (mode == 2) {
            player.getInventory().add(taken);
            amount -= taken.getCount();
        } else if (carried.isEmpty()) {
            setCarried(taken);
        } else {
            carried.grow(amount);
        }
        if (amount > 0) {
            GemSpaceStore.take(list, index, amount);
            store.save(player);
        }
    }

    private void depositCarried(ServerPlayer player, GemSpaceStore store) {
        if (store.insert(getCarried(), GemSpaceStore.capacity(player))) {
            setCarried(ItemStack.EMPTY);
            store.save(player);
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (!(player instanceof ServerPlayer server) || !stillValid(player) || index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        if (index < stationSlots) return stationMenu.quickMoveStack(player, index);
        if (index < auxStart) return extraMenu.quickMoveStack(player, index - stationSlots);
        if (index < auxStart + GemSpaceFeed.WHITELIST_SIZE) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem().copy();
        GemSpaceStore store = GemSpaceStore.read(player);
        if (!store.insert(stack, GemSpaceStore.capacity(player))) return ItemStack.EMPTY;
        store.save(server);
        slot.setByPlayer(ItemStack.EMPTY);
        return stack;
    }

    @Override
    public void clicked(int index, int button, ClickType type, Player player) {
        if (!stillValid(player) || index >= slots.size()) return;
        super.clicked(index, button, type, player);
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        if (station.result >= 0 && slot.index == station.result) return false;
        return extra.result < 0 || slot.index != stationSlots + extra.result;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (stationMenu != null) stationMenu.removed(player);
        if (extraMenu != null) extraMenu.removed(player);
        if (!player.level().isClientSide) saveFeed();
    }

    void recoverOnDeath(GemSpaceStore store, int capacity) {
        if (!getCarried().isEmpty()) {
            store.recover(getCarried(), capacity);
            setCarried(ItemStack.EMPTY);
        }
        for (int i = 0; i < auxStart; i++) {
            if (i == station.result || (extra.result >= 0 && i == stationSlots + extra.result)) continue;
            Slot slot = getSlot(i);
            if (!slot.hasItem()) continue;
            store.recover(slot.getItem(), capacity);
            slot.set(ItemStack.EMPTY);
        }
    }

    List<ItemStack> detachCraftingInputs() {
        List<ItemStack> inputs = new ArrayList<>(9);
        for (int slot = 1; slot < stationSlots; slot++) {
            inputs.add(stationMenu.getSlot(slot).remove(Integer.MAX_VALUE));
        }
        return inputs;
    }

    void restoreCraftingInputs(List<ItemStack> inputs) {
        for (int index = 0; index < inputs.size(); index++) {
            if (!inputs.get(index).isEmpty()) stationMenu.getSlot(index + 1).set(inputs.get(index));
        }
        broadcastChanges();
    }

    void rename(String name) {
        if (extraMenu instanceof AnvilMenu anvil && anvil.getSlot(0).hasItem()) {
            anvil.setItemName(name);
            broadcastChanges();
        }
    }

    private final class StationSlot extends Slot {
        private final Slot delegate;

        StationSlot(Slot delegate, int x, int y) {
            super(delegate.container, delegate.getContainerSlot(), x, y);
            this.delegate = delegate;
        }

        @Override public boolean isActive() { return !hideStationSlots && delegate.isActive(); }
        @Override public ItemStack getItem() { return delegate.getItem(); }
        @Override public void set(ItemStack stack) { delegate.set(stack); }
        @Override public void setByPlayer(ItemStack stack) { delegate.setByPlayer(stack); }
        @Override public void setChanged() { delegate.setChanged(); }
        @Override public boolean mayPlace(ItemStack stack) { return delegate.mayPlace(stack); }
        @Override public boolean mayPickup(Player player) { return delegate.mayPickup(player); }
        @Override public int getMaxStackSize() { return delegate.getMaxStackSize(); }
        @Override public int getMaxStackSize(ItemStack stack) { return delegate.getMaxStackSize(stack); }
        @Override public ItemStack remove(int amount) { return delegate.remove(amount); }
        @Override public void onTake(Player player, ItemStack stack) { delegate.onTake(player, stack); }
        @Override public void onQuickCraft(ItemStack current, ItemStack previous) { delegate.onQuickCraft(current, previous); }
    }

    /** 喂食白名单格：一格一件，只收食物。 */
    private final class FoodSlot extends Slot {
        FoodSlot(Container container, int index, int x, int y) {
            super(container, index, x, y);
        }

        @Override
        public boolean isActive() {
            return !hideFeedSlots;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return stack.getItem().isEdible();
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }
    }
}
