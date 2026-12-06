package io.madoka.magic.space;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.network.PacketDistributor;

/** 晶匣直合：真实工作格不动，所有扣料与入库均在服务端计算。 */
final class GemSpaceCrafting {
    private GemSpaceCrafting() {}

    static boolean supports(CraftingRecipe recipe) {
        if (recipe.isSpecial() || !recipe.canCraftInDimensions(3, 3)) return false;
        var ingredients = recipe.getIngredients();
        if (recipe instanceof ShapedRecipe shaped) {
            if (shaped.getWidth() < 1 || shaped.getWidth() > 3 || shaped.getHeight() < 1 || shaped.getHeight() > 3
                    || ingredients.size() != shaped.getWidth() * shaped.getHeight()) return false;
        } else if (!(recipe instanceof ShapelessRecipe) || ingredients.size() > 9) {
            return false;
        }
        return ingredients.stream().anyMatch(ingredient -> !ingredient.isEmpty());
    }

    static void craft(ServerPlayer player, GemSpaceMenu menu, ResourceLocation recipeId, boolean toStorage, int requested) {
        var level = player.serverLevel();
        var resolved = level.getRecipeManager().byKey(recipeId).orElse(null);
        if (!(resolved instanceof CraftingRecipe recipe) || recipe.getType() != RecipeType.CRAFTING || !supports(recipe)) {
            feedback(player, menu, "unsupported");
            return;
        }
        int limit = Math.max(1, Math.min(64, requested));
        int crafted = 0;
        long total = 0;
        ItemStack result = ItemStack.EMPTY;
        String failure = "missing";
        PathSearch paths = new PathSearch(player, menu);
        for (int attempt = 0; attempt < limit; attempt++) {
            CraftOutcome outcome = craftOnce(player, menu, recipe, toStorage, paths);
            if (!outcome.success()) {
                failure = outcome.failure();
                break;
            }
            crafted++;
            result = outcome.result();
            total += result.getCount();
        }
        if (crafted == 0) {
            feedback(player, menu, failure);
        } else if (crafted == 1 && limit == 1) {
            feedback(player, menu, toStorage ? "stored" : "given", result.getHoverName(), result.getCount());
        } else {
            String key = crafted < limit
                    ? (toStorage ? "batch_stored_partial" : "batch_given_partial")
                    : (toStorage ? "batch_stored" : "batch_given");
            feedback(player, menu, key, crafted, limit, result.getHoverName(), total);
        }
    }

    private static CraftOutcome craftOnce(ServerPlayer player, GemSpaceMenu menu, CraftingRecipe recipe,
                                          boolean toStorage, PathSearch paths) {
        if (!paths.allowed(recipe)) return CraftOutcome.failure("locked");

        GemSpaceStore store = GemSpaceStore.read(player);
        paths.startRound();
        Plan plan = paths.plan(recipe, store.entries);
        if (plan == null) return CraftOutcome.failure(paths.exhausted ? "path_limit" : "missing");
        if (plan == Plan.INVALID) return CraftOutcome.failure("unsupported");

        ItemStack result = plan.step.result();
        Inventory inventory = player.getInventory();
        List<ItemStack> inventoryPlan = new ArrayList<>();
        if (!toStorage) {
            for (ItemStack item : inventory.items) inventoryPlan.add(item.copy());
            if (!planInventoryInsert(inventoryPlan, result, inventory.getMaxStackSize())) {
                return CraftOutcome.failure("inventory_full");
            }
        }
        // 临时中间产物可跨过满仓；仅检查最终留下的库存、成品和配方返还物。
        int capacity = GemSpaceStore.capacity(player);
        if (plan.stock.size() > Math.max(capacity, store.entries.size())
                || (plan.stock.size() > capacity && plan.stock.stream().anyMatch(entry ->
                        store.entries.stream().noneMatch(old -> GemSpaceStore.same(old.item(), entry.item()))))) {
            return CraftOutcome.failure("remainder_full");
        }
        store.entries.clear();
        store.entries.addAll(plan.stock);
        if (toStorage && !store.insert(result, capacity)) return CraftOutcome.failure("storage_full");

        store.save(player);
        if (!toStorage) {
            for (int i = 0; i < inventoryPlan.size(); i++) {
                ItemStack after = inventoryPlan.get(i);
                if (!ItemStack.matches(inventory.getItem(i), after)) inventory.setItem(i, after);
            }
            inventory.setChanged();
        }
        for (CraftStep step : plan.steps) {
            step.result().copy().onCraftedBy(player.serverLevel(), player, step.result().getCount());
            ResultContainer recipeUse = new ResultContainer();
            recipeUse.setRecipeUsed(step.recipe());
            recipeUse.awardUsedRecipes(player, step.grid().getItems());
            ForgeEventFactory.firePlayerCraftingEvent(player, step.result().copy(), step.grid());
        }
        menu.broadcastChanges();
        return CraftOutcome.success(result);
    }

    private record CraftStep(CraftingRecipe recipe, TransientCraftingContainer grid, ItemStack result) {}

    private record Plan(List<GemSpaceStore.Entry> stock, List<CraftStep> steps, CraftStep step) {
        private static final Plan INVALID = new Plan(List.of(), List.of(), null);
    }

    /** 只给缺口找上游普通工作台配方。分支使用私有库存，直到整轮成功才落盘。 */
    private static final class PathSearch {
        private static final int MAX_DEPTH = 6;
        private static final int MAX_INTERMEDIATES = 32;
        private static final int ROUND_BUDGET = 384;
        private static final int REQUEST_BUDGET = 4096;
        private final ServerPlayer player;
        private final GemSpaceMenu menu;
        private final net.minecraft.server.level.ServerLevel level;
        private final Map<Ingredient, List<CraftingRecipe>> candidates = new HashMap<>();
        private Map<Item, List<CraftingRecipe>> producers;
        private int requestBudget = REQUEST_BUDGET;
        private int roundBudget;
        private boolean exhausted;

        PathSearch(ServerPlayer player, GemSpaceMenu menu) {
            this.player = player;
            this.menu = menu;
            this.level = player.serverLevel();
        }

        boolean allowed(CraftingRecipe recipe) {
            return new ResultContainer().setRecipeUsed(level, player, recipe);
        }

        void startRound() {
            roundBudget = ROUND_BUDGET;
            exhausted = false;
        }

        Plan plan(CraftingRecipe recipe, List<GemSpaceStore.Entry> stock) {
            Set<ResourceLocation> active = new HashSet<>();
            active.add(recipe.getId());
            return fill(recipe, stock, List.of(), active, MAX_DEPTH);
        }

        private Plan fill(CraftingRecipe recipe, List<GemSpaceStore.Entry> stock, List<CraftStep> earlier,
                          Set<ResourceLocation> active, int depth) {
            Set<Integer> missing = new LinkedHashSet<>();
            Plan direct = direct(recipe, stock, earlier, missing);
            if (direct != null || missing.isEmpty()) return direct;
            if (depth == 0 || earlier.size() >= MAX_INTERMEDIATES) {
                exhausted = true;
                return null;
            }

            // 先找现有原料能直接做出的中间产物，再深入探索其他路径。
            Map<CraftingRecipe, Ingredient> needMore = new LinkedHashMap<>();
            Set<CraftingRecipe> tried = new HashSet<>();
            for (int slot : missing) {
                Ingredient ingredient = recipe.getIngredients().get(slot);
                for (CraftingRecipe producer : candidates.computeIfAbsent(ingredient, this::findProducers)) {
                    if (active.contains(producer.getId()) || !tried.add(producer)) continue;
                    if (!spend()) return null;
                    if (!allowed(producer)) continue;
                    Set<Integer> producerMissing = new LinkedHashSet<>();
                    Plan made = direct(producer, stock, earlier, producerMissing);
                    if (made == null && !producerMissing.isEmpty()) needMore.put(producer, ingredient);
                    Plan solved = resume(recipe, made, ingredient, active, depth);
                    if (solved != null && solved != Plan.INVALID) return solved;
                }
            }
            for (var upstream : needMore.entrySet()) {
                if (!spend()) return null;
                CraftingRecipe producer = upstream.getKey();
                active.add(producer.getId());
                Plan made;
                try {
                    made = fill(producer, stock, earlier, active, depth - 1);
                } finally {
                    active.remove(producer.getId());
                }
                Plan solved = resume(recipe, made, upstream.getValue(), active, depth);
                if (solved != null && solved != Plan.INVALID) return solved;
            }
            return null;
        }

        private boolean spend() {
            if (requestBudget == 0 || roundBudget == 0) {
                exhausted = true;
                return false;
            }
            requestBudget--;
            roundBudget--;
            return true;
        }

        private Plan resume(CraftingRecipe recipe, Plan made, Ingredient needed,
                            Set<ResourceLocation> active, int depth) {
            if (made == null || made == Plan.INVALID || !needed.test(made.step.result())) return null;
            if (made.steps.size() > MAX_INTERMEDIATES) {
                exhausted = true;
                return null;
            }
            addTemporary(made.stock, made.step.result());
            return fill(recipe, made.stock, made.steps, active, depth);
        }

        private Plan direct(CraftingRecipe recipe, List<GemSpaceStore.Entry> stock, List<CraftStep> earlier, Set<Integer> missing) {
            var gridItems = NonNullList.withSize(9, ItemStack.EMPTY);
            int[] taken = select(recipe, stock, menu.extra, gridItems, missing);
            if (taken == null) return null;
            var grid = new TransientCraftingContainer(menu, 3, 3, gridItems);
            if (!recipe.matches(grid, level)) return Plan.INVALID;
            ItemStack result = recipe.assemble(grid, level.registryAccess());
            if (result.isEmpty() || !result.isItemEnabled(level.enabledFeatures())) return Plan.INVALID;
            List<GemSpaceStore.Entry> after = new ArrayList<>(stock);
            for (int i = taken.length - 1; i >= 0; i--) {
                if (taken[i] > 0) GemSpaceStore.take(after, i, taken[i]);
            }
            var previousCrafter = ForgeHooks.getCraftingPlayer();
            ForgeHooks.setCraftingPlayer(player);
            try {
                for (ItemStack stack : recipe.getRemainingItems(grid)) {
                    if (!stack.isEmpty()) addTemporary(after, stack);
                }
            } finally {
                ForgeHooks.setCraftingPlayer(previousCrafter);
            }
            CraftStep step = new CraftStep(recipe, grid, result);
            List<CraftStep> steps = new ArrayList<>(earlier);
            steps.add(step);
            return new Plan(after, steps, step);
        }

        private List<CraftingRecipe> findProducers(Ingredient ingredient) {
            if (producers == null) {
                producers = new HashMap<>();
                for (CraftingRecipe recipe : level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
                    if (!supports(recipe)) continue;
                    ItemStack output = recipe.getResultItem(level.registryAccess());
                    if (!output.isEmpty() && output.isItemEnabled(level.enabledFeatures())) {
                        producers.computeIfAbsent(output.getItem(), ignored -> new ArrayList<>()).add(recipe);
                    }
                }
            }
            Set<CraftingRecipe> matches = new LinkedHashSet<>();
            for (ItemStack example : ingredient.getItems()) {
                for (CraftingRecipe recipe : producers.getOrDefault(example.getItem(), List.of())) {
                    if (ingredient.test(recipe.getResultItem(level.registryAccess()))) matches.add(recipe);
                }
            }
            return matches.stream().sorted(Comparator.comparingInt((CraftingRecipe recipe) -> recipe.getIngredients().size())
                    .thenComparing(CraftingRecipe::getId)).toList();
        }
    }

    private static void addTemporary(List<GemSpaceStore.Entry> stock, ItemStack stack) {
        BigInteger count = BigInteger.valueOf(stack.getCount());
        for (int i = 0; i < stock.size(); i++) {
            GemSpaceStore.Entry entry = stock.get(i);
            if (GemSpaceStore.same(entry.item(), stack)) {
                stock.set(i, new GemSpaceStore.Entry(entry.item(), entry.count().add(count)));
                return;
            }
        }
        stock.add(new GemSpaceStore.Entry(stack.copyWithCount(1), count));
    }

    private record CraftOutcome(boolean success, String failure, ItemStack result) {
        static CraftOutcome success(ItemStack result) { return new CraftOutcome(true, "", result); }
        static CraftOutcome failure(String failure) { return new CraftOutcome(false, failure, ItemStack.EMPTY); }
    }

    /** 客户端 JEI 预览使用：按一次配方时列出主仓中缺少的材料。 */
    static List<Component> missingSummary(CraftingRecipe recipe, List<GemSpaceStore.Entry> entries, GemSpaceStation extra) {
        if (!supports(recipe)) return List.of();
        var ingredients = recipe.getIngredients();
        int reserve = ingredients.size();
        boolean hasTool = extra.isTool() && entries.stream().anyMatch(entry -> extra.matches(entry.item().getItem()));
        int demands = ingredients.size() + (hasTool ? 1 : 0);
        int[] stock = new int[entries.size() * Math.max(1, demands)];
        int size = 0;
        for (int i = 0; i < entries.size(); i++) {
            int copies = entries.get(i).count().min(BigInteger.valueOf(demands)).intValue();
            Arrays.fill(stock, size, size + copies, i);
            size += copies;
        }
        boolean[][] edges = new boolean[demands][size];
        int[] owner = new int[size];
        Arrays.fill(owner, -1);
        for (int i = 0; i < demands; i++) {
            Ingredient ingredient = i == reserve ? Ingredient.EMPTY : ingredients.get(i);
            if (i != reserve && ingredient.isEmpty()) continue;
            for (int unit = 0; unit < size; ) {
                int source = stock[unit];
                boolean matches = i == reserve ? extra.matches(entries.get(source).item().getItem())
                        : ingredient.test(entries.get(source).item());
                do { edges[i][unit++] = matches; } while (unit < size && stock[unit] == source);
            }
            assign(i, edges, owner, new boolean[size]);
        }
        Map<String, MissingMaterial> missing = new LinkedHashMap<>();
        for (int i = 0; i < ingredients.size(); i++) {
            boolean found = false;
            for (int unit = 0; unit < size; unit++) if (owner[unit] == i) { found = true; break; }
            if (found) continue;
            ItemStack[] options = ingredients.get(i).getItems();
            Component label = options.length == 0
                    ? Component.translatable("gui.madoka_magic.gem_space.craft.unknown_material")
                    : options[0].getHoverName();
            String key = label.getString();
            MissingMaterial old = missing.get(key);
            missing.put(key, old == null ? new MissingMaterial(label, 1) : new MissingMaterial(label, old.amount + 1));
        }
        List<Component> result = new ArrayList<>();
        for (MissingMaterial material : missing.values()) {
            result.add(Component.translatable("gui.madoka_magic.gem_space.craft.missing_line",
                    material.item, material.amount));
        }
        return result;
    }

    private record MissingMaterial(Component item, int amount) {}

    private static boolean planInventoryInsert(List<ItemStack> slots, ItemStack item, int slotLimit) {
        int remaining = item.getCount();
        for (int i = 0; i < slots.size() && remaining > 0; i++) {
            ItemStack stack = slots.get(i);
            if (stack.isEmpty() || !stack.isStackable() || !GemSpaceStore.same(stack, item)) continue;
            int move = Math.min(remaining, Math.min(stack.getMaxStackSize(), slotLimit) - stack.getCount());
            if (move <= 0) continue;
            stack.grow(move);
            remaining -= move;
        }
        for (int i = 0; i < slots.size() && remaining > 0; i++) {
            if (!slots.get(i).isEmpty()) continue;
            int move = Math.min(remaining, Math.min(item.getMaxStackSize(), slotLimit));
            slots.set(i, item.copyWithCount(move));
            remaining -= move;
        }
        return remaining == 0;
    }

    /** 增广匹配：宽泛的标签材料不能抢走后续格位唯一可用的那件材料。 */
    private static int[] select(CraftingRecipe recipe, List<GemSpaceStore.Entry> entries, GemSpaceStation extra,
                                NonNullList<ItemStack> grid, Set<Integer> missing) {
        var ingredients = recipe.getIngredients();
        int width = recipe instanceof ShapedRecipe shaped ? shaped.getWidth() : 3;
        int reserve = ingredients.size();
        boolean hasTool = extra.isTool() && entries.stream().anyMatch(entry -> extra.matches(entry.item().getItem()));
        int demands = ingredients.size() + (hasTool ? 1 : 0);
        // 最多需要九件材料加一个预留工位。仓库总量不会扩大匹配图。
        int[] stock = new int[entries.size() * demands];
        int size = 0;
        for (int i = 0; i < entries.size(); i++) {
            int copies = entries.get(i).count().min(BigInteger.valueOf(demands)).intValueExact();
            Arrays.fill(stock, size, size + copies, i);
            size += copies;
        }
        boolean[][] edges = new boolean[demands][size];
        int[] owner = new int[size];
        Arrays.fill(owner, -1);
        for (int i = 0; i < demands; i++) {
            Ingredient ingredient = i == reserve ? Ingredient.EMPTY : ingredients.get(i);
            if (i != reserve && ingredient.isEmpty()) continue;
            for (int unit = 0; unit < size; ) {
                int source = stock[unit];
                ItemStack item = entries.get(source).item();
                boolean matches = i == reserve ? extra.matches(item.getItem()) : ingredient.test(item);
                do {
                    edges[i][unit++] = matches;
                } while (unit < size && stock[unit] == source);
            }
            boolean[] visited = new boolean[size];
            if (!assign(i, edges, owner, visited)) {
                if (i != reserve) missing.add(i);
                // 补一个被争用的格位也能给当前缺口腾出材料；不会为预留工位本身补造物品。
                for (int unit = 0; unit < size; unit++) {
                    if (visited[unit] && owner[unit] >= 0) missing.add(owner[unit]);
                }
                return null;
            }
        }
        int[] taken = new int[entries.size()];
        for (int unit = 0; unit < size; unit++) {
            int ingredient = owner[unit];
            if (ingredient < 0 || ingredient == reserve) continue;
            int source = stock[unit];
            taken[source]++;
            grid.set(ingredient / width * 3 + ingredient % width, entries.get(source).stack(1));
        }
        return taken;
    }

    private static boolean assign(int ingredient, boolean[][] edges, int[] owner, boolean[] visited) {
        for (int unit = 0; unit < owner.length; unit++) {
            if (visited[unit] || !edges[ingredient][unit]) continue;
            visited[unit] = true;
            if (owner[unit] < 0 || assign(owner[unit], edges, owner, visited)) {
                owner[unit] = ingredient;
                return true;
            }
        }
        return false;
    }

    private static void feedback(ServerPlayer player, GemSpaceMenu menu, String key, Object... args) {
        GemSpace.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new GemSpace.CraftFeedback(menu.containerId,
                Component.translatable("gui.madoka_magic.gem_space.craft." + key, args)));
    }
}
