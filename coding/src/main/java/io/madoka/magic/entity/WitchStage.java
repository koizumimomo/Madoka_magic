package io.madoka.magic.entity;

import io.madoka.magic.compat.AlexCavesCompat;
import io.madoka.magic.compat.CataclysmCompat;
import net.minecraft.network.chat.Component;

import java.util.List;

/** 阶段顺序同时用于存档、书桌仪式、入口权重与面板。支线不占主线进度。 */
public enum WitchStage {
    SIDE("side", "", List.of(WitchTypes.WITHER, WitchTypes.GLUTTONY)),
    CONTRACT("stage_1", "Ⅰ", List.of("sacrifice", "take", "atonement", "idol")),
    QUINTET("stage_2", "Ⅱ", List.of("candeloro", WitchTypes.MERMAID, WitchTypes.OPHELIA,
            WitchTypes.NUTCRACKER, WitchTypes.SALVATION)),
    CAVES("stage_3", "Ⅲ", List.of("annegret", "sieglinde", "brunhilde")),
    CATACLYSM("stage_4", "Ⅳ", List.of("amethyst_crab", "ancient_remnant", "netherite_monstrosity",
            "scylla", "ignis", "ender_guardian", "the_harbinger", "the_leviathan", "maledictus")),
    FINALE("stage_5", "Ⅴ", List.of(WitchTypes.NIGHT));

    private final String key;
    private final String numeral;
    private final List<String> themes;

    WitchStage(String key, String numeral, List<String> themes) {
        this.key = key;
        this.numeral = numeral;
        this.themes = List.copyOf(themes);
    }

    public String key() { return key; }
    public List<String> themes() { return themes; }

    /** 展示用固定顺序：主线 Ⅰ→Ⅴ，最后支线。 */
    public static List<String> displayOrder() {
        var order = new java.util.ArrayList<String>();
        for (WitchStage stage : new WitchStage[]{CONTRACT, QUINTET, CAVES, CATACLYSM, FINALE, SIDE}) {
            order.addAll(stage.themes);
        }
        return List.copyOf(order);
    }
    public Component prefix() {
        return this == SIDE ? label() : Component.literal(numeral);
    }
    public Component label() {
        return Component.translatable("stage.madoka_magic." + key, numeral);
    }

    public static WitchStage forTheme(String theme) {
        if (theme != null) {
            for (var stage : values()) if (stage.themes.contains(theme)) return stage;
        }
        return SIDE;
    }

    public static WitchStage fromSave(int number) {
        if (number < CONTRACT.ordinal() || number > FINALE.ordinal()) return CONTRACT;
        var stage = values()[number];
        // 移除联动模组后，旧存档也不能卡在无法取得魔女之吻的阶段。
        if (stage == CAVES && !AlexCavesCompat.isPresent()) stage = CATACLYSM;
        if (stage == CATACLYSM && !CataclysmCompat.isPresent()) stage = FINALE;
        return stage;
    }

    public WitchStage next() {
        return this == FINALE ? FINALE : fromSave(ordinal() + 1);
    }

    /** 当前主题权重 10，旧主题 1，支线常驻 2。终局为独立的主世界事件。 */
    public int portalWeight(String theme) {
        WitchStage stage = forTheme(theme);
        if (stage == SIDE) return 2;
        if (stage == FINALE || stage.ordinal() > ordinal()) return 0;
        return stage == this ? 10 : 1;
    }
}
