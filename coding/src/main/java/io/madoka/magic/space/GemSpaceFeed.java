package io.madoka.magic.space;

import java.math.BigInteger;
import java.util.Arrays;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;

/**
 * 灵魂晶匣的喂食设置与自动进食。
 *
 * <p>设置存在玩家 NBT 的 {@code GemSpaceFeed} 键下，<b>不放进 {@code GemSpace} 标签</b>，
 * 因为 {@link GemSpaceStore#save} 每次都会重建整个 {@code GemSpace} 标签，
 * 放进去会被覆盖。</p>
 */
final class GemSpaceFeed {

    static final int WHITELIST_SIZE = 8;
    /** 每吸入这么多件物品涨 1 点污染。 */
    static final int ATTRACT_PER_TAINT = 16;
    /** 单次吸入最多涨这么多点，避免一次爆炸式拾取瞬间见底。 */
    static final int MAX_TAINT_PER_BATCH = 2;
    private static final int EAT_INTERVAL = 10;
    private static final int[] THRESHOLDS = {4, 8, 14, 20};
    private static final String KEY = "GemSpaceFeed";

    enum Mode {
        ALL, WHITELIST, BLACKLIST;

        Mode next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    enum Priority {
        BEST, MOST, FIRST;

        Priority next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    /** 污染计入范围。OFF 不算，BARRIER 只在结界维度算，ALWAYS 到处算。 */
    enum Taint {
        OFF, BARRIER, ALWAYS;

        Taint next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    boolean enabled;
    int threshold = 14;
    Mode mode = Mode.WHITELIST;
    Priority priority = Priority.BEST;
    boolean blockHalfWitch = true;
    boolean attractTaint = true;
    Taint taintMode = Taint.BARRIER;
    final ItemStack[] whitelist = new ItemStack[WHITELIST_SIZE];
    int attractCounter;

    GemSpaceFeed() {
        Arrays.fill(whitelist, ItemStack.EMPTY);
    }

    // ---------------------------------------------------------------- 存取

    static GemSpaceFeed read(ServerPlayer player) {
        GemSpaceFeed feed = new GemSpaceFeed();
        CompoundTag tag = GemSpacePlayerData.root(player).getCompound(KEY);
        if (tag.isEmpty()) return feed;
        feed.enabled = tag.getBoolean("Enabled");
        feed.threshold = tag.contains("Threshold") ? tag.getInt("Threshold") : 14;
        feed.mode = readEnum(tag, "Mode", Mode.WHITELIST);
        feed.priority = readEnum(tag, "Priority", Priority.BEST);
        feed.blockHalfWitch = !tag.contains("BlockHalfWitch") || tag.getBoolean("BlockHalfWitch");
        feed.attractTaint = !tag.contains("AttractTaint") || tag.getBoolean("AttractTaint");
        feed.taintMode = readEnum(tag, "TaintMode", Taint.BARRIER);
        feed.attractCounter = Math.max(0, tag.getInt("AttractCounter"));
        ListTag list = tag.getList("Whitelist", Tag.TAG_COMPOUND);
        for (int i = 0; i < Math.min(list.size(), WHITELIST_SIZE); i++) {
            ItemStack stack = ItemStack.of(list.getCompound(i));
            if (!stack.isEmpty()) feed.whitelist[i] = stack.copyWithCount(1);
        }
        return feed;
    }

    void save(ServerPlayer player) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("Enabled", enabled);
        tag.putInt("Threshold", threshold);
        tag.putString("Mode", mode.name());
        tag.putString("Priority", priority.name());
        tag.putBoolean("BlockHalfWitch", blockHalfWitch);
        tag.putBoolean("AttractTaint", attractTaint);
        tag.putString("TaintMode", taintMode.name());
        tag.putInt("AttractCounter", attractCounter);
        ListTag list = new ListTag();
        for (ItemStack stack : whitelist) list.add(stack.isEmpty() ? new CompoundTag() : stack.copyWithCount(1).save(new CompoundTag()));
        tag.put("Whitelist", list);
        GemSpacePlayerData.root(player).put(KEY, tag);
    }

    private static <E extends Enum<E>> E readEnum(CompoundTag tag, String key, E fallback) {
        try {
            return Enum.valueOf(fallback.getDeclaringClass(), tag.getString(key));
        } catch (IllegalArgumentException ignored) {
            return fallback;
        }
    }

    // ---------------------------------------------------------------- 吸入污染

    /** 因果吸引吸进东西后调用。只看件数，不看种类。 */
    static void onAttracted(ServerPlayer player, int count) {
        if (count <= 0) return;
        GemSpaceFeed feed = read(player);
        if (!feed.attractTaint || feed.taintMode == Taint.OFF) return;
        if (feed.taintMode == Taint.BARRIER && !inBarrier(player)) return;
        feed.attractCounter += count;
        int hits = feed.attractCounter / ATTRACT_PER_TAINT;
        if (hits <= 0) {
            feed.save(player);
            return;
        }
        feed.attractCounter -= hits * ATTRACT_PER_TAINT;
        feed.save(player);
        GemSpacePlayerData.addTaint(player, Math.min(hits, MAX_TAINT_PER_BATCH));
    }

    /** 结界维度一律是 madoka_magic:witch_*, 主世界的 key 不是。 */
    private static boolean inBarrier(ServerPlayer player) {
        var key = player.level().dimension().location();
        return "madoka_magic".equals(key.getNamespace()) && key.getPath().startsWith("witch_");
    }

    // ---------------------------------------------------------------- 自动进食

    /** 由 GemSpaceEvents 每 tick 调一次，内部自己节流。 */
    static void tick(ServerPlayer player) {
        if (player.tickCount % EAT_INTERVAL != 0) return;
        if (!player.isAlive() || player.isSpectator() || player.getAbilities().invulnerable) return;
        if (!GemSpacePlayerData.isContracted(player)) return;
        GemSpaceFeed feed = read(player);
        if (!feed.enabled) return;
        if (feed.blockHalfWitch && GemSpacePlayerData.isHalfWitch(player)) return;
        if (player.getFoodData().getFoodLevel() > feed.threshold) return;

        GemSpaceStore store = GemSpaceStore.read(player);
        int index = feed.findFood(store, player);
        if (index < 0) return;

        var entry = store.entries.get(index);
        // 必须只取 1 个：对 count > 1 的堆调用 finishUsingItem 不会消耗物品。
        ItemStack one = entry.item().copyWithCount(1);
        GemSpaceStore.take(store.entries, index, 1);
        ItemStack left = one.finishUsingItem(player.level(), player);
        if (!left.isEmpty()) store.insert(left, GemSpaceStore.capacity(player));
        store.save(player);
    }

    private int findFood(GemSpaceStore store, ServerPlayer player) {
        int best = -1;
        int bestNutrition = -1;
        BigInteger bestCount = BigInteger.ZERO;
        for (int i = 0; i < store.entries.size(); i++) {
            var entry = store.entries.get(i);
            FoodProperties props = entry.item().getFoodProperties(player);
            if (props == null || harmful(props) || !allowed(entry.item())) continue;
            if (priority == Priority.FIRST) return i;
            if (priority == Priority.MOST) {
                if (entry.count().compareTo(bestCount) > 0) {
                    bestCount = entry.count();
                    best = i;
                }
                continue;
            }
            int score = props.getNutrition() * 10 + (int) (props.getSaturationModifier() * 100.0F);
            if (score > bestNutrition) {
                bestNutrition = score;
                best = i;
            }
        }
        return best;
    }

    /** 带负面效果的食物一律跳过，免得自动吃掉腐肉、蜘蛛眼和河豚。 */
    private static boolean harmful(FoodProperties props) {
        for (var pair : props.getEffects()) {
            if (pair.getFirst().getEffect().getCategory() == MobEffectCategory.HARMFUL) return true;
        }
        return false;
    }

    private boolean allowed(ItemStack stack) {
        if (mode == Mode.ALL) return true;
        boolean listed = false;
        for (ItemStack filter : whitelist) {
            if (!filter.isEmpty() && GemSpaceStore.same(filter, stack)) {
                listed = true;
                break;
            }
        }
        return mode == Mode.WHITELIST ? listed : !listed;
    }

    // ---------------------------------------------------------------- 客户端显示

    static int thresholdIndex(int threshold) {
        for (int i = 0; i < THRESHOLDS.length; i++) {
            if (THRESHOLDS[i] == threshold) return i;
        }
        return 2;
    }

    static int thresholdAt(int index) {
        return THRESHOLDS[Math.floorMod(index, THRESHOLDS.length)];
    }
}
