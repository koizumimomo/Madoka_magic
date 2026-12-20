package io.madoka.magic.client;

import io.madoka.magic.spell.SpellDefinition;
import net.minecraft.network.chat.Component;

import java.util.Set;

/** 偶像专属技能的英文/日文曲名切换。 */
public final class SkillNames {
    private static final Set<String> IDOL_KEYS = Set.of(
            "spell.madoka_magic.idol_spotlight",
            "spell.madoka_magic.idol_gaze",
            "spell.madoka_magic.idol_cheer",
            "spell.madoka_magic.idol_cadenza",
            "spell.madoka_magic.idol_finale");

    private SkillNames() {
    }

    public static String nameKey(String baseKey) {
        return ClientIdolState.japaneseTitles() && IDOL_KEYS.contains(baseKey) ? baseKey + ".jp" : baseKey;
    }

    public static Component of(SpellDefinition spell) {
        return Component.translatable(nameKey(spell.nameKey()));
    }
}
