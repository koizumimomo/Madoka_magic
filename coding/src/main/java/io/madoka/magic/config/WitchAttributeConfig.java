package io.madoka.magic.config;

import io.madoka.magic.MadokaMagic;
import io.madoka.magic.data.MadokaSavedData;
import io.madoka.magic.dimension.MadokaDimensions;
import io.madoka.magic.entity.WitchTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 魔女的生命、护甲与攻击。
 *
 * <p>数值分两层：五档（见 {@link WitchTiers}）给基础值，纯度在基础值上做百分比加成。
 * 生命与护甲在实体加入世界时一次性写进属性；装备与伤害倍率之外的部分由这里负责。</p>
 *
 * <p>攻击不走属性：灾变那几位首领的伤害写死在 AI 里，改属性对他们无效，
 * 所以纯度加成放在 {@link LivingHurtEvent} 上乘，对所有魔女一视同仁。</p>
 */
@Mod.EventBusSubscriber(modid = MadokaMagic.MODID)
public final class WitchAttributeConfig {
    public static final String FILE_NAME = "madoka_magic-witches.toml";
    public static final ForgeConfigSpec SPEC;

    private static final Map<String, Stats> PROFILES = new LinkedHashMap<>();
    private static final Stats DEFAULTS;
    /** 下标就是档位号，0 空着。 */
    private static final ForgeConfigSpec.DoubleValue[] TIER_HEALTH = new ForgeConfigSpec.DoubleValue[WitchTiers.MAX + 1];
    private static final ForgeConfigSpec.DoubleValue[] TIER_ATTACK = new ForgeConfigSpec.DoubleValue[WitchTiers.MAX + 1];
    private static final ForgeConfigSpec.DoubleValue PURITY_HEALTH_BONUS;
    private static final ForgeConfigSpec.DoubleValue PURITY_ATTACK_BONUS;

    static {
        var builder = new ForgeConfigSpec.Builder();
        DEFAULTS = profile(builder, "defaults", "普通魔女的默认属性。", 0, 0,
                "填 0 按档位基础值 × 纯度加成生成。", "默认基础护甲。");
        for (String theme : MadokaDimensions.BARRIERS) {
            register(builder, theme);
        }
        for (String theme : MadokaDimensions.EXTRA_BARRIERS) {
            register(builder, theme);
        }
        register(builder, WitchTypes.NIGHT);

        builder.comment("五档基础数值。在这里填 0 表示用内置默认值。").push("tiers");
        for (int tier = 1; tier <= WitchTiers.MAX; tier++) {
            builder.push("tier" + tier).comment(WitchTiers.displayName(tier));
            TIER_HEALTH[tier] = builder.comment("基础生命值")
                    .defineInRange("max_health", WitchTiers.defaultHealth(tier), 1.0D, 8192.0D);
            TIER_ATTACK[tier] = builder.comment("基础攻击力")
                    .defineInRange("attack_damage", WitchTiers.defaultDamage(tier), 0.0D, 1024.0D);
            builder.pop();
        }
        builder.pop();

        builder.comment("纯度加成").push("purity_scale");
        PURITY_HEALTH_BONUS = builder
                .comment("纯度 100% 时生命额外提高的比例（1.5 = +150%，即 ×2.5）")
                .defineInRange("health_bonus", 1.5D, 0.0D, 20.0D);
        PURITY_ATTACK_BONUS = builder
                .comment("纯度 100% 时攻击额外提高的比例（0.8 = +80%，即 ×1.8）")
                .defineInRange("attack_bonus", 0.8D, 0.0D, 20.0D);
        builder.pop();

        SPEC = builder.build();
    }

    private WitchAttributeConfig() {}

    private static void register(ForgeConfigSpec.Builder builder, String theme) {
        register(builder, theme, 0.0, -1.0);
    }

    private static void register(ForgeConfigSpec.Builder builder, String theme, double health, double armor) {
        PROFILES.put(theme, profile(builder, theme, displayName(theme), health, armor,
                "填 0 使用档位基础值。", "填 -1 使用默认护甲，填 0 表示没有护甲。"));
    }

    private static Stats profile(ForgeConfigSpec.Builder builder, String key, String name, double health, double armor,
                                 String healthComment, String armorComment) {
        builder.comment(name).push(key);
        var maxHealth = builder.comment(healthComment).defineInRange("max_health", health, 0.0, 8192.0);
        var armorPoints = builder.comment(armorComment).defineInRange("armor", armor, "defaults".equals(key) ? 0.0 : -1.0, 30.0);
        builder.pop();
        return new Stats(maxHealth, armorPoints);
    }

    private static String displayName(String theme) {
        return switch (theme) {
            case "sacrifice" -> "蝴蝶的魔女";
            case "take" -> "索取的魔女";
            case "atonement" -> "不幸的罪责";
            case "idol" -> "偶像的魔女";
            case WitchTypes.WITHER -> "悼亡的魔女";
            case WitchTypes.SALVATION -> "救济的魔女";
            case WitchTypes.NUTCRACKER -> "胡桃夹子的魔女";
            case "candeloro" -> "梳妆的魔女";
            case WitchTypes.MERMAID -> "人鱼的魔女";
            case WitchTypes.OPHELIA -> "武旦的魔女";
            case WitchTypes.GLUTTONY -> "变形的魔女";
            case WitchTypes.NIGHT -> "魔女之夜";
            case "brunhilde" -> "蛮勇的魔女";
            case "sieglinde" -> "悔恨的魔女";
            case "annegret" -> "甘美的魔女";
            default -> theme;
        };
    }

    // ------------------------------------------------------------ 加入世界

    @SubscribeEvent
    public static void onWitchJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof LivingEntity witch) || !witch.isAlive()) {
            return;
        }
        String theme = WitchTypes.bossTheme(witch);
        if (theme.isEmpty() || WitchTypes.WITHER.equals(theme)
                && !event.getLevel().dimension().equals(MadokaDimensions.witchLevel(theme))) {
            return;
        }
        int tier = WitchTiers.of(theme);
        double purity = ownerPurity(event.getLevel(), witch);
        double scale = 1.0D + purity / 100.0D * PURITY_HEALTH_BONUS.get();
        double attackScale = 1.0D + purity / 100.0D * PURITY_ATTACK_BONUS.get();

        var profile = PROFILES.getOrDefault(theme, DEFAULTS);
        double health = profile.health().get();
        double armor = profile.armor().get();
        if (health == 0.0) {
            // 没手填就走档位：基础值 × 纯度加成。
            health = tierHealth(tier) * scale;
        }
        if (armor < 0.0) {
            armor = purity * 0.08D;
        }

        float healthFraction = witch.getHealth() / witch.getMaxHealth();
        var maxHealth = witch.getAttribute(Attributes.MAX_HEALTH);
        double targetHealth = Math.max(1.0, Math.min(8192.0, health));
        if (maxHealth.getBaseValue() != targetHealth) {
            maxHealth.setBaseValue(targetHealth);
            witch.setHealth(healthFraction * witch.getMaxHealth());
        }
        witch.getAttribute(Attributes.ARMOR).setBaseValue(armor);
        // 自己的魔女实体吃这个基础攻击；外部首领不吃属性，靠下面的伤害倍率。
        witch.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(tierAttack(tier) * attackScale);
    }

    /** 魔女造成的伤害按纯度放大，对所有来源的魔女都生效。 */
    @SubscribeEvent
    public static void onWitchDamage(LivingHurtEvent event) {
        if (event.getAmount() <= 0.0F) return;
        if (!(event.getSource().getEntity() instanceof LivingEntity attacker)) return;
        String theme = WitchTypes.bossTheme(attacker);
        if (theme.isEmpty()) return;
        double purity = ownerPurity(attacker.level(), attacker);
        if (purity <= 0.0D) return;
        double factor = 1.0D + purity / 100.0D * PURITY_ATTACK_BONUS.get();
        event.setAmount((float) (event.getAmount() * factor));
    }

    private static double tierHealth(int tier) {
        var value = TIER_HEALTH[tier];
        return value == null || value.get() <= 0.0D ? WitchTiers.defaultHealth(tier) : value.get();
    }

    private static double tierAttack(int tier) {
        var value = TIER_ATTACK[tier];
        return value == null ? WitchTiers.defaultDamage(tier) : value.get();
    }

    /** 结界主人的灵魂宝石纯度（0–100）；主人不在线/无法解析时按 0 处理。 */
    private static double ownerPurity(Level level, LivingEntity witch) {
        UUID owner = null;
        var state = witch.getPersistentData();
        if (state.hasUUID(io.madoka.magic.faction.WitchFamiliars.ENCOUNTER_TAG)) {
            var run = MadokaSavedData.get((ServerLevel) level)
                    .getEncounter(state.getUUID(io.madoka.magic.faction.WitchFamiliars.ENCOUNTER_TAG));
            if (run != null) {
                owner = run.owner();
            }
        }
        if (owner == null && witch instanceof io.madoka.magic.entity.MadokaWitchEntity named) {
            owner = named.getOwnerId();
        }
        if (owner == null) {
            return 0.0D;
        }
        var player = level.getServer().getPlayerList().getPlayer(owner);
        return player == null ? 0.0D
                : net.minecraft.util.Mth.clamp(io.madoka.magic.util.MadokaMath.purity(player), 0.0D,
                        io.madoka.magic.util.MadokaMath.PURITY_MAX);
    }

    private record Stats(ForgeConfigSpec.DoubleValue health, ForgeConfigSpec.DoubleValue armor) {}
}
