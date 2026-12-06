package io.madoka.magic.config;

import io.madoka.magic.entity.WitchTypes;

/**
 * 魔女分档。档位决定基础生命与攻击，纯度在基础值上做百分比加成。
 *
 * <ul>
 *   <li>一档：契约三位（蝴蝶 / 索取 / 不幸的罪责）</li>
 *   <li>二档：胡桃夹子 / 梳妆 / 人鱼 / 武旦 / 救济</li>
 *   <li>三档：蛮勇 / 悔恨 / 甘美</li>
 *   <li>四档：灾变九位</li>
 *   <li>论外：悼亡 / 变形</li>
 *   <li>最终：魔女之夜</li>
 * </ul>
 */
public final class WitchTiers {

    public static final int TIER_1 = 1;
    public static final int TIER_2 = 2;
    public static final int TIER_3 = 3;
    public static final int TIER_4 = 4;
    public static final int TIER_EXTRA = 5;
    public static final int TIER_FINAL = 6;
    public static final int MAX = 6;

    private WitchTiers() {
    }

    public static int of(String theme) {
        if (theme == null || theme.isEmpty()) {
            return TIER_1;
        }
        return switch (theme) {
            case "sacrifice", "take", "atonement" -> TIER_1;
            case WitchTypes.NUTCRACKER, "candeloro", WitchTypes.MERMAID, WitchTypes.OPHELIA,
                    WitchTypes.SALVATION -> TIER_2;
            case "brunhilde", "sieglinde", "annegret" -> TIER_3;
            case WitchTypes.WITHER, WitchTypes.GLUTTONY -> TIER_EXTRA;
            case WitchTypes.NIGHT -> TIER_FINAL;
            default -> TIER_4;
        };
    }

    /** 内置基础生命值，配置里填 0 时按这里的值。 */
    public static double defaultHealth(int tier) {
        return switch (tier) {
            case TIER_1 -> 250.0D;
            case TIER_2 -> 400.0D;
            case TIER_3 -> 600.0D;
            case TIER_4 -> 900.0D;
            case TIER_EXTRA -> 200.0D;
            default -> 2000.0D;
        };
    }

    /** 内置基础攻击力。 */
    public static double defaultDamage(int tier) {
        return switch (tier) {
            case TIER_1 -> 6.0D;
            case TIER_2 -> 9.0D;
            case TIER_3 -> 12.0D;
            case TIER_4 -> 16.0D;
            case TIER_EXTRA -> 8.0D;
            default -> 30.0D;
        };
    }

    public static String displayName(int tier) {
        return switch (tier) {
            case TIER_1 -> "一档";
            case TIER_2 -> "二档";
            case TIER_3 -> "三档";
            case TIER_4 -> "四档";
            case TIER_EXTRA -> "论外";
            default -> "最终";
        };
    }
}
