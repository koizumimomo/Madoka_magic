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
import java.util.function.Predicate;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmithingRecipe;
import net.minecraft.world.item.crafting.SmithingTrimRecipe;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.event.ForgeEventFactory;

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

    static final int MAX_AMOUNT = 64;

    static boolean supports(Recipe<?> recipe) {
        return recipe instanceof CraftingRecipe crafting && recipe.getType() == RecipeType.CRAFTING && supports(crafting)
                || recipe instanceof SmithingRecipe && recipe.getType() == RecipeType.SMITHING && !recipe.isIncomplete();
    }

    record Missing(int smithingSlot, ItemStack example) {}

    record Batch(String failure, List<Missing> missing, List<GemSpaceStore.Entry> original,
                 List<GemSpaceStore.Entry> remainder, List<GemSpaceStore.Entry> finalStock,
                 List<ItemStack> beforeInventory, List<ItemStack> afterInventory, int capacity,
                 List<CraftStep> steps, List<ItemStack> results, int produced) {
        static Batch failed(String reason, List<Missing> missing) {
            return new Batch(reason, missing, List.of(), List.of(), List.of(), List.of(), List.of(), 0,
                    List.of(), List.of(), 0);
        }
    }

    static Batch preview(ServerPlayer player, GemSpaceMenu menu, ResourceLocation recipeId, boolean toStorage, int amount,
                         ResourceLocation trimBase, ResourceLocation trimAddition) {
        var level = player.serverLevel();
        var recipe = level.getRecipeManager().byKey(recipeId).orElse(null);
        if (!supports(recipe)) return Batch.failed("unsupported", List.of());
        var store = GemSpaceStore.read(player);
        if (recipe instanceof SmithingRecipe && !GemSpaceStation.SMITHING.available(store)) {
            return Batch.failed("smithing_required", List.of());
        }
        boolean trim = recipe instanceof SmithingTrimRecipe;
        PathSearch paths = new PathSearch(player, menu, recipe instanceof SmithingRecipe,
                trim ? trimBase : null, trim ? trimAddition : null);
        if (!paths.allowed(recipe)) return Batch.failed("locked", List.of());

        var stock = store.entries;
        var steps = new ArrayList<CraftStep>();
        var results = new ArrayList<ItemStack>();
        int produced = 0;
        // 数字指成品件数。按原版每次产量向上取整，不拆分或丢掉同一批的产物。
        while (produced < amount) {
            paths.startRound();
            Plan plan = paths.plan(recipe, stock);
            if (plan == null) return Batch.failed(paths.exhausted ? "path_limit" : "missing",
                    paths.missingExamples(recipe, stock));
            if (plan == Plan.INVALID) return Batch.failed("unsupported", List.of());
            stock = plan.stock;
            steps.addAll(plan.steps);
            ItemStack result = plan.step.result();
            results.add(result);
            produced += result.getCount();
        }

        int capacity = GemSpaceStore.capacity(player);
        var finalStock = new ArrayList<>(stock);
        Inventory inventory = player.getInventory();
        var before = new ArrayList<ItemStack>();
        var after = new ArrayList<ItemStack>();
        String failure = "";
        // 只检查全部工序完成后留下的条目；同一批的成品不回流当中间料。
        if (stock.size() > Math.max(capacity, store.entries.size())
                || (stock.size() > capacity && stock.stream().anyMatch(entry ->
                        store.entries.stream().noneMatch(old -> GemSpaceStore.same(old.item(), entry.item()))))) {
            failure = "remainder_full";
        } else if (toStorage) {
            for (ItemStack result : results) {
                if (finalStock.size() >= capacity && finalStock.stream().noneMatch(entry -> GemSpaceStore.same(entry.item(), result))) {
                    failure = "storage_full";
                    break;
                }
                addTemporary(finalStock, result);
            }
        } else {
            for (ItemStack item : inventory.items) {
                before.add(item.copy());
                after.add(item.copy());
            }
            for (ItemStack result : results) {
                if (!planInventoryInsert(after, result, inventory.getMaxStackSize())) {
                    failure = "inventory_full";
                    break;
                }
            }
        }
        return new Batch(failure, List.of(), store.entries, stock, finalStock, before, after, capacity, steps, results, produced);
    }

    static boolean commit(ServerPlayer player, GemSpaceMenu menu, Batch batch, boolean toStorage) {
        if (!batch.failure.isEmpty() || batch.steps.isEmpty() || batch.capacity != GemSpaceStore.capacity(player)) return false;
        var store = GemSpaceStore.read(player);
        if (!GemSpaceMenu.sameEntries(batch.original, store.entries)) return false;
        var level = player.serverLevel();
        var paths = new PathSearch(player, menu, false, null, null);
        for (CraftStep step : batch.steps) {
            if (level.getRecipeManager().byKey(step.recipe.getId()).orElse(null) != step.recipe
                    || !paths.allowed(step.recipe) || !step.result.isItemEnabled(level.enabledFeatures())) return false;
        }
        Inventory inventory = player.getInventory();
        if (!toStorage) {
            for (int i = 0; i < batch.beforeInventory.size(); i++) {
                var actual = inventory.getItem(i);
                var expected = batch.beforeInventory.get(i);
                if (!ItemStack.matches(actual, expected) || !actual.areCapsCompatible(expected)) return false;
            }
        }
        store.entries.clear();
        store.entries.addAll(batch.finalStock);
        store.save(player);
        if (!toStorage) {
            for (int i = 0; i < batch.afterInventory.size(); i++) {
                if (!ItemStack.matches(batch.beforeInventory.get(i), batch.afterInventory.get(i))) {
                    inventory.setItem(i, batch.afterInventory.get(i));
                }
            }
            inventory.setChanged();
        }
        for (CraftStep step : batch.steps) {
            step.result.copy().onCraftedBy(level, player, step.result.getCount());
            ResultContainer recipeUse = new ResultContainer();
            recipeUse.setRecipeUsed(step.recipe);
            recipeUse.awardUsedRecipes(player, step.inputs);
            if (step.grid instanceof TransientCraftingContainer grid) {
                ForgeEventFactory.firePlayerCraftingEvent(player, step.result.copy(), grid);
            }
        }
        menu.broadcastChanges();
        return true;
    }

    record CraftStep(Recipe<?> recipe, Container grid, List<ItemStack> inputs, ItemStack result) {}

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
        private final boolean smithing;
        private final ResourceLocation trimBase;
        private final ResourceLocation trimAddition;
        private final net.minecraft.server.level.ServerLevel level;
        private final Map<Recipe<?>, List<Demand>> demandCache = new HashMap<>();
        private final Map<Demand, List<CraftingRecipe>> candidates = new HashMap<>();
        private Map<Item, List<CraftingRecipe>> producers;
        private int requestBudget = REQUEST_BUDGET;
        private int roundBudget;
        private boolean exhausted;

        PathSearch(ServerPlayer player, GemSpaceMenu menu, boolean smithing, ResourceLocation trimBase, ResourceLocation trimAddition) {
            this.player = player;
            this.menu = menu;
            this.smithing = smithing;
            this.trimBase = trimBase;
            this.trimAddition = trimAddition;
            this.level = player.serverLevel();
        }

        boolean allowed(Recipe<?> recipe) {
            return recipe instanceof SmithingRecipe || new ResultContainer().setRecipeUsed(level, player, recipe);
        }

        private static boolean acceptsTrimItem(ItemStack stack, ResourceLocation expected) {
            return expected == null || expected.equals(ForgeRegistries.ITEMS.getKey(stack.getItem()));
        }

        private List<Demand> demands(Recipe<?> recipe) {
            return demandCache.computeIfAbsent(recipe, key -> {
                if (key instanceof SmithingRecipe smith) {
                    return List.of(new Demand(0, smith::isTemplateIngredient, null),
                            new Demand(1, stack -> acceptsTrimItem(stack, trimBase) && smith.isBaseIngredient(stack), null),
                            new Demand(2, stack -> acceptsTrimItem(stack, trimAddition) && smith.isAdditionIngredient(stack), null));
                }
                int width = key instanceof ShapedRecipe shaped ? shaped.getWidth() : 3;
                var inputs = new ArrayList<Demand>();
                var ingredients = key.getIngredients();
                for (int i = 0; i < ingredients.size(); i++) {
                    Ingredient ingredient = ingredients.get(i);
                    if (!ingredient.isEmpty()) inputs.add(new Demand(i / width * 3 + i % width, ingredient::test, ingredient));
                }
                return inputs;
            });
        }

        private List<GemSpaceStation> reserves(List<GemSpaceStore.Entry> stock) {
            var reserves = new ArrayList<GemSpaceStation>();
            if (menu.extra.isTool() && stock.stream().anyMatch(e -> menu.extra.matches(e.item().getItem()))) reserves.add(menu.extra);
            if (smithing && !reserves.contains(GemSpaceStation.SMITHING)) reserves.add(GemSpaceStation.SMITHING);
            return reserves;
        }

        List<Missing> missingExamples(Recipe<?> recipe, List<GemSpaceStore.Entry> stock) {
            var missing = new LinkedHashSet<Integer>();
            var inputs = demands(recipe);
            select(inputs, stock, reserves(stock), null, missing);
            var examples = new ArrayList<Missing>();
            for (int index : missing) {
                var demand = inputs.get(index);
                ItemStack[] options = demand.ingredient == null ? new ItemStack[0] : demand.ingredient.getItems();
                examples.add(new Missing(recipe instanceof SmithingRecipe ? demand.slot + 1 : 0,
                        options.length == 0 ? ItemStack.EMPTY : options[0].copyWithCount(1)));
            }
            return examples;
        }

        void startRound() {
            roundBudget = ROUND_BUDGET;
            exhausted = false;
        }

        Plan plan(Recipe<?> recipe, List<GemSpaceStore.Entry> stock) {
            Set<ResourceLocation> active = new HashSet<>();
            active.add(recipe.getId());
            return fill(recipe, stock, List.of(), active, MAX_DEPTH);
        }

        private Plan fill(Recipe<?> recipe, List<GemSpaceStore.Entry> stock, List<CraftStep> earlier,
                          Set<ResourceLocation> active, int depth) {
            if (!spend()) return null;
            Set<Integer> missing = new LinkedHashSet<>();
            Plan direct = direct(recipe, stock, earlier, missing);
            if (direct != null || missing.isEmpty()) return direct;
            if (depth == 0 || earlier.size() >= MAX_INTERMEDIATES) {
                exhausted = true;
                return null;
            }

            // 先找现有原料能直接做出的中间产物，再深入探索其他路径。
            Map<CraftingRecipe, Demand> needMore = new LinkedHashMap<>();
            Set<CraftingRecipe> tried = new HashSet<>();
            for (int slot : missing) {
                Demand ingredient = demands(recipe).get(slot);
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

        private Plan resume(Recipe<?> recipe, Plan made, Demand needed,
                            Set<ResourceLocation> active, int depth) {
            if (made == null || made == Plan.INVALID || !needed.test(made.step.result())) return null;
            if (made.steps.size() > MAX_INTERMEDIATES) {
                exhausted = true;
                return null;
            }
            addTemporary(made.stock, made.step.result());
            return fill(recipe, made.stock, made.steps, active, depth);
        }

        private Plan direct(Recipe<?> recipe, List<GemSpaceStore.Entry> stock, List<CraftStep> earlier, Set<Integer> missing) {
            var gridItems = NonNullList.withSize(recipe instanceof SmithingRecipe ? 3 : 9, ItemStack.EMPTY);
            int[] taken = select(demands(recipe), stock, reserves(stock), gridItems, missing);
            if (taken == null) return null;
            if (recipe instanceof SmithingRecipe smith) {
                return assemble(smith, new SimpleContainer(gridItems.toArray(ItemStack[]::new)), gridItems, taken, stock, earlier);
            }
            return assemble((CraftingRecipe) recipe, new TransientCraftingContainer(menu, 3, 3, gridItems), gridItems,
                    taken, stock, earlier);
        }

        private <C extends Container> Plan assemble(Recipe<C> recipe, C grid, List<ItemStack> inputs, int[] taken,
                                                   List<GemSpaceStore.Entry> stock, List<CraftStep> earlier) {
            if (!recipe.matches(grid, level)) return Plan.INVALID;
            ItemStack result = recipe.assemble(grid, level.registryAccess());
            if (result.isEmpty() || result.getCount() > 64 || !result.isItemEnabled(level.enabledFeatures())) return Plan.INVALID;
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
            CraftStep step = new CraftStep(recipe, grid, List.copyOf(inputs), result);
            List<CraftStep> steps = new ArrayList<>(earlier);
            steps.add(step);
            return new Plan(after, steps, step);
        }

        private List<CraftingRecipe> findProducers(Demand demand) {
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
            if (demand.ingredient == null) {
                for (var recipes : producers.values()) {
                    for (CraftingRecipe recipe : recipes) {
                        if (demand.test(recipe.getResultItem(level.registryAccess()))) matches.add(recipe);
                    }
                }
            } else {
                for (ItemStack example : demand.ingredient.getItems()) {
                    for (CraftingRecipe recipe : producers.getOrDefault(example.getItem(), List.of())) {
                        if (demand.test(recipe.getResultItem(level.registryAccess()))) matches.add(recipe);
                    }
                }
            }
            return matches.stream().sorted(Comparator.comparingInt((CraftingRecipe recipe) -> recipe.getIngredients().size())
                    .thenComparing(CraftingRecipe::getId)).toList();
        }
    }

    private record Demand(int slot, Predicate<ItemStack> matcher, Ingredient ingredient) {
        boolean test(ItemStack stack) { return matcher.test(stack); }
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
            if (ingredients.get(i).isEmpty()) continue;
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
    private static int[] select(List<Demand> demands, List<GemSpaceStore.Entry> entries, List<GemSpaceStation> reserves,
                                List<ItemStack> grid, Set<Integer> missing) {
        int base = reserves.size();
        int count = demands.size() + base;
        // 仓库总量不会扩大匹配图；先给工位留位，再匹配材料。
        int[] stock = new int[entries.size() * count];
        int size = 0;
        for (int i = 0; i < entries.size(); i++) {
            int copies = entries.get(i).count().min(BigInteger.valueOf(count)).intValueExact();
            Arrays.fill(stock, size, size + copies, i);
            size += copies;
        }
        boolean[][] edges = new boolean[count][size];
        int[] owner = new int[size];
        Arrays.fill(owner, -1);
        boolean failed = false;
        for (int i = 0; i < count; i++) {
            for (int unit = 0; unit < size; ) {
                int source = stock[unit];
                ItemStack item = entries.get(source).item();
                boolean matches = i < base ? reserves.get(i).matches(item.getItem()) : demands.get(i - base).test(item);
                do {
                    edges[i][unit++] = matches;
                } while (unit < size && stock[unit] == source);
            }
            boolean[] visited = new boolean[size];
            if (!assign(i, edges, owner, visited)) {
                if (i < base) return null;
                failed = true;
                missing.add(i - base);
                // 规划时也尝试补被争用的材料；缺料展示只列实际未匹配的格位。
                if (grid != null) {
                    for (int unit = 0; unit < size; unit++) {
                        if (visited[unit] && owner[unit] >= base) missing.add(owner[unit] - base);
                    }
                }
            }
        }
        if (failed || grid == null) return null;
        int[] taken = new int[entries.size()];
        for (int unit = 0; unit < size; unit++) {
            int ingredient = owner[unit] - base;
            if (ingredient < 0) continue;
            int source = stock[unit];
            taken[source]++;
            grid.set(demands.get(ingredient).slot, entries.get(source).stack(1));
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

}
