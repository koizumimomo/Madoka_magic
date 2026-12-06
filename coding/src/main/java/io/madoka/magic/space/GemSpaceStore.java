package io.madoka.magic.space;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

final class GemSpaceStore {
    static final int MAX_SLOTS = 135;
    private static final String KEY = "GemSpace";
    private static final int BASE_SLOTS = 90;
    final List<Entry> entries = new ArrayList<>();
    final List<Entry> recovery = new ArrayList<>();
    /** 上次用的工作台，打开界面时优先恢复。 */
    String station = "";

    record Entry(ItemStack item, BigInteger count) {
        ItemStack stack(int limit) {
            return item.copyWithCount(count.min(BigInteger.valueOf(limit)).intValueExact());
        }
    }

    static int capacity(Player player) {
        float purity = Math.max(0, Math.min(100, GemSpacePlayerData.purityPercent(player)));
        return BASE_SLOTS + 9 * (int) (purity / 20);
    }

    static CompoundTag savedTag(Player player) {
        return GemSpacePlayerData.root(player).get(KEY) instanceof CompoundTag tag ? tag : null;
    }

    static GemSpaceStore read(Player player) {
        return read(savedTag(player));
    }

    static GemSpaceStore read(CompoundTag tag) {
        GemSpaceStore store = new GemSpaceStore();
        if (tag == null) return store;
        readEntries(tag.getList("Items", Tag.TAG_COMPOUND), store.entries);
        readEntries(tag.getList("Recovered", Tag.TAG_COMPOUND), store.recovery);
        store.station = tag.getString("Station");
        return store;
    }

    private static void readEntries(ListTag tags, List<Entry> target) {
        for (Tag raw : tags) {
            CompoundTag tag = (CompoundTag) raw;
            ItemStack item = ItemStack.of(tag.getCompound("Item"));
            if (item.isEmpty()) continue;
            try {
                BigInteger count = new BigInteger(tag.getString("Amount"));
                if (count.signum() > 0) target.add(new Entry(item.copyWithCount(1), count));
            } catch (NumberFormatException ignored) {
                // 忽略单个损坏的数量字段。
            }
        }
    }

    void save(Player player) {
        CompoundTag tag = new CompoundTag();
        tag.put("Items", writeEntries(entries));
        tag.put("Recovered", writeEntries(recovery));
        if (!station.isEmpty()) tag.putString("Station", station);
        GemSpacePlayerData.root(player).put(KEY, tag);
    }

    private static ListTag writeEntries(List<Entry> entries) {
        ListTag list = new ListTag();
        for (Entry entry : entries) {
            CompoundTag tag = new CompoundTag();
            tag.put("Item", entry.item.save(new CompoundTag()));
            tag.putString("Amount", entry.count.toString());
            list.add(tag);
        }
        return list;
    }

    boolean canInsert(ItemStack stack, int capacity) {
        return !stack.isEmpty() && (entries.size() < capacity
                || entries.stream().anyMatch(entry -> same(entry.item, stack)));
    }

    boolean insert(ItemStack stack, int capacity) {
        if (stack.isEmpty()) return false;
        if (merge(entries, stack)) return true;
        if (entries.size() >= capacity) return false;
        entries.add(entry(stack));
        return true;
    }

    void recover(ItemStack stack, int capacity) {
        if (!insert(stack, capacity) && !merge(recovery, stack)) recovery.add(entry(stack));
    }

    private static Entry entry(ItemStack stack) {
        return new Entry(stack.copyWithCount(1), BigInteger.valueOf(stack.getCount()));
    }

    private static boolean merge(List<Entry> list, ItemStack stack) {
        for (int i = 0; i < list.size(); i++) {
            Entry entry = list.get(i);
            if (same(entry.item, stack)) {
                list.set(i, new Entry(entry.item, entry.count.add(BigInteger.valueOf(stack.getCount()))));
                return true;
            }
        }
        return false;
    }

    static boolean same(ItemStack a, ItemStack b) {
        return ItemStack.isSameItemSameTags(a, b) && a.areCapsCompatible(b);
    }

    static void take(List<Entry> list, int index, int amount) {
        Entry entry = list.get(index);
        BigInteger left = entry.count.subtract(BigInteger.valueOf(amount));
        if (left.signum() > 0) list.set(index, new Entry(entry.item, left));
        else list.remove(index);
    }
}
