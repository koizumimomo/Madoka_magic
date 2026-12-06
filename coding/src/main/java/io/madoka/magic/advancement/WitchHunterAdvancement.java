package io.madoka.magic.advancement;

import io.madoka.magic.MadokaMagic;
import io.madoka.magic.data.PlayerMadokaData;
import io.madoka.magic.dimension.MadokaDimensions;
import io.madoka.magic.entity.WitchTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** 按魔女主题 ID 检查「魔女猎手」，不把联动魔女算入本体名单。 */
public final class WitchHunterAdvancement {
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(MadokaMagic.MODID, "witch_hunter");
    private static final String CRITERION = "granted";
    // BARRIERS 是本体结界名单，含玩家魔女化才能开启的结界；魔女之夜在主世界登场。
    private static final Set<String> REQUIRED_WITCHES = Stream.concat(MadokaDimensions.BARRIERS.stream(), Stream.of(WitchTypes.NIGHT))
            .collect(Collectors.toUnmodifiableSet());

    private WitchHunterAdvancement() {}

    public static void onLogin(ServerPlayer player, PlayerMadokaData data) {
        if (grantIfComplete(player, data)) {
            return;
        }
        // 清掉旧版按数量误发的成就，保留所有真实击杀记录。
        var advancement = player.serverLevel().getServer().getAdvancements().getAdvancement(ID);
        if (advancement != null && player.getAdvancements().getOrStartProgress(advancement).isDone()) {
            player.getAdvancements().revoke(advancement, CRITERION);
        }
    }

    public static void onFirstDefeat(ServerPlayer player, PlayerMadokaData data, String theme) {
        if (REQUIRED_WITCHES.contains(theme)) {
            grantIfComplete(player, data);
        }
    }

    private static boolean grantIfComplete(ServerPlayer player, PlayerMadokaData data) {
        if (!data.hasDefeatedAllWitches(REQUIRED_WITCHES)) {
            return false;
        }
        MadokaCriteria.WITCH_HUNTER.grant(player);
        return true;
    }
}
