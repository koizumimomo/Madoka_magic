package io.madoka.magic.registry;

import io.madoka.magic.MadokaMagic;
import io.madoka.magic.entity.WitchTypes;
import io.madoka.magic.item.ContractItem;
import io.madoka.magic.item.ContractWeapon;
import io.madoka.magic.item.ContractWeaponItem;
import io.madoka.magic.item.CreativeTestItem;
import io.madoka.magic.item.SoulGemItem;
import io.madoka.magic.item.GriefSeedItem;
import io.madoka.magic.item.IdolMicrophoneItem;
import io.madoka.magic.item.MapleSyrupItem;
import io.madoka.magic.item.WishMaterialItem;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * 物品注册表。
 *
 * <ul>
 *   <li>{@code contract} 契约 —— 由祭坛仪式产出，右键后确认成为魔法少女</li>
 *   <li>{@code grief_seed} 悲叹之种 —— 净化污染值</li>
 * </ul>
 */
public final class ModItems {

    // The item registry is populated before the common config is loaded.
    private static final int GRIEF_SEED_DURABILITY = 24;

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, MadokaMagic.MODID);

    public static final RegistryObject<Item> CONTRACT =
            ITEMS.register("contract", () -> new ContractItem(new Item.Properties().stacksTo(1)));

    // Legacy registration keeps old inventory and chest stacks readable.
    public static final RegistryObject<Item> SOUL_GEM =
            ITEMS.register("soul_gem", () -> new SoulGemItem(new Item.Properties().stacksTo(1).fireResistant()));

    public static final RegistryObject<Item> MAPLE_SYRUP = ITEMS.register("maple_syrup", MapleSyrupItem::new);

    public static final Map<String, RegistryObject<Item>> CONTRACTS = registerVariants("contract_",
            List.of("sacrifice", "take", "atonement", "idol"),
            theme -> new ContractItem(new Item.Properties().stacksTo(1), theme));

    /** 彩蛋：用枫糖浆在书桌换来的装饰性契约，致敬《憧憬成为魔法少女》的「魔法枫糖」，不能缔结。 */
    public static final RegistryObject<Item> CONTRACT_MAGIA_BAISER = ITEMS.register("contract_magia_baiser",
            () -> new Item(new Item.Properties().stacksTo(1)) {
                @Override public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
                    super.appendHoverText(stack, level, tooltip, flag);
                    tooltip.add(Component.translatable("lore.madoka_magic.contract.magia_baiser.first")
                            .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
                    tooltip.add(Component.translatable("lore.madoka_magic.contract.magia_baiser.second")
                            .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
                    tooltip.add(Component.translatable("tooltip.madoka_magic.contract.magia_baiser.egg")
                            .withStyle(ChatFormatting.DARK_AQUA));
                }
            });

    /** Curios 是可选前置：没装就跳过咒具注册，避免 ICurioItem 类加载失败。 */
    private static final boolean CURIOS_LOADED = net.minecraftforge.fml.ModList.get().isLoaded("curios");

    public static final Map<String, RegistryObject<Item>> CURSE_WEAPONS = registerCurseWeapons();

    private static Map<String, RegistryObject<Item>> registerCurseWeapons() {
        if (!CURIOS_LOADED) {
            return Collections.emptyMap();
        }
        return io.madoka.magic.compat.CuriosSlotRegistration.registerItems(ITEMS);
    }

    public static final Map<ContractWeapon, RegistryObject<Item>> CONTRACT_WEAPONS = registerContractWeapons();

    private static Map<ContractWeapon, RegistryObject<Item>> registerContractWeapons() {
        var weapons = new EnumMap<ContractWeapon, RegistryObject<Item>>(ContractWeapon.class);
        for (ContractWeapon weapon : ContractWeapon.values()) {
            ContractWeapon entry = weapon;
            weapons.put(entry, ITEMS.register(entry.id, () -> entry == ContractWeapon.IDOL
                    ? new IdolMicrophoneItem(new Item.Properties().stacksTo(1))
                    : new ContractWeaponItem(new Item.Properties().stacksTo(1))));
        }
        return Collections.unmodifiableMap(weapons);
    }

    /** 偶像麦克风即偶像的契约武器，保留独立引用名方便取用。 */
    public static final RegistryObject<Item> IDOL_MICROPHONE = CONTRACT_WEAPONS.get(ContractWeapon.IDOL);

    public static final RegistryObject<Item> WISH_BLACK_TULIP = ITEMS.register("wish_black_tulip", WishMaterialItem::new);
    public static final RegistryObject<Item> WISH_HONEY_BOTTLE = ITEMS.register("wish_honey_bottle", WishMaterialItem::new);
    public static final RegistryObject<Item> WISH_ERYNGIUM = ITEMS.register("wish_eryngium", WishMaterialItem::new);
    public static final RegistryObject<Item> WISH_RED_ROSE = ITEMS.register("wish_red_rose", WishMaterialItem::new);

    public static final Map<String, RegistryObject<Item>> GRIEF_SEEDS = registerVariants("grief_seed_",
            List.of("sacrifice", "take", "atonement", "homulilly",
                    "candeloro", "oktavia", "ophelia", "walpurgisnacht", "wither", WitchTypes.GLUTTONY,
                    "kriemhild_gretchen", "brunhilde", "sieglinde", "annegret",
                    "netherite_monstrosity", "ignis", "ender_guardian", "the_harbinger", "the_leviathan",
                    "amethyst_crab", "ancient_remnant", "maledictus", "scylla", "idol"),
            theme -> new GriefSeedItem(new Item.Properties().durability(GRIEF_SEED_DURABILITY), theme));

    private static Map<String, RegistryObject<Item>> registerVariants(String prefix, List<String> themes,
                                                                     Function<String, Item> factory) {
        Map<String, RegistryObject<Item>> variants = new LinkedHashMap<>();
        for (String theme : themes) {
            variants.put(theme, ITEMS.register(prefix + theme, () -> factory.apply(theme)));
        }
        return Collections.unmodifiableMap(variants);
    }

    /** 首次击败对应种类魔女的收藏纪念品。 */
    public static final RegistryObject<Item> WITCH_KISS =
            ITEMS.register("witch_kiss", () -> new io.madoka.magic.item.WitchKissItem(new Item.Properties().stacksTo(16)));

    /** 黑色郁金香：献身系的契约材料。 */
    public static final RegistryObject<Item> BLACK_TULIP =
            ITEMS.register("black_tulip", () -> new BlockItem(ModBlocks.BLACK_TULIP.get(), new Item.Properties()));

    /** 蜂蜜瓶：索取系的契约材料。 */
    public static final RegistryObject<Item> HONEY_BOTTLE =
            ITEMS.register("honey_bottle", () -> new io.madoka.magic.item.HoneyBottleItem(new Item.Properties().stacksTo(16)));

    /** 蓝刺芹：赎罪系（蓝刺芹系魔法少女）的契约材料。 */
    public static final RegistryObject<Item> ERYNGIUM =
            ITEMS.register("eryngium", () -> new BlockItem(ModBlocks.ERYNGIUM.get(), new Item.Properties()));

    public static final RegistryObject<Item> ALTAR_ITEM = ITEMS.register("altar",
            () -> new BlockItem(ModBlocks.ALTAR.get(), new Item.Properties()));

    public static final RegistryObject<Item> DISPLAY_RING = ITEMS.register("display_ring",
            () -> new BlockItem(ModBlocks.DISPLAY_RING.get(), new Item.Properties()));

    public static final RegistryObject<Item> SILVER_GIRL_SPAWN_EGG = ITEMS.register("silver_girl_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(ModEntities.SILVER_GIRL,0xD8D6E7,0x424052,new Item.Properties()) {
                @Override public void appendHoverText(ItemStack stack,Level level,List<Component> tooltip,TooltipFlag flag) {
                    super.appendHoverText(stack,level,tooltip,flag);
                    tooltip.add(Component.translatable("tooltip.madoka_magic.npc_nature",
                            Component.translatable("nature.madoka_magic.denial")).withStyle(ChatFormatting.LIGHT_PURPLE));
                }
            });

    public static final RegistryObject<Item> TEST_RELEASE_CONTRACT = ITEMS.register("test_release_contract",
            () -> new CreativeTestItem(CreativeTestItem.Action.RELEASE_CONTRACT));
    public static final RegistryObject<Item> TEST_MAX_PURITY = ITEMS.register("test_max_purity",
            () -> new CreativeTestItem(CreativeTestItem.Action.MAX_PURITY));
    public static final RegistryObject<Item> TEST_WITCH_PORTAL = ITEMS.register("test_witch_portal",
            () -> new io.madoka.magic.item.WitchPortalTestItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> TEST_WITCH_FORM = ITEMS.register("test_witch_form",
            () -> new io.madoka.magic.item.WitchFormTestItem());
    public static final RegistryObject<Item> TEST_RAISE_TAINT = ITEMS.register("test_raise_taint",
            () -> new io.madoka.magic.item.TaintTestItem());

    private ModItems() {
    }

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
    }
}
