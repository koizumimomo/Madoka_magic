package io.madoka.magic.space;

import io.madoka.magic.data.PlayerMadokaData;
import io.madoka.magic.network.MadokaNetwork;
import io.madoka.magic.registry.MadokaAttributes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/**
 * 晶匣与本体玩家数据的桥。以本体 {@link PlayerMadokaData} 的口径为准。
 *
 * <p>仓库数据挂在 {@code persistentData} 的独立键 {@code madoka_magic_gem_space} 下，
 * <b>不塞进 {@code madoka_magic} 标签</b>：{@link PlayerMadokaData#save(Player)} 会用
 * {@code serialize()} 整个替换那个标签，塞进去下一次保存就没了。</p>
 *
 * <p>同一份 {@code persistentData} 跟着玩家走，死亡重生、跨维度、23 个结界共用一套，
 * 不需要额外的克隆监听。</p>
 */
final class GemSpacePlayerData {

    private static final String ROOT_KEY = "madoka_magic_gem_space";

    private GemSpacePlayerData() {}

    /** 签约判定直接读本体数据。 */
    static boolean isContracted(Player player) {
        return PlayerMadokaData.of(player).isContracted();
    }

    /** 纯度，0-100。属性本身是 0..100000 的 RangedAttribute，容量计算会自己夹到 0-100。 */
    static float purityPercent(Player player) {
        return (float) player.getAttributeValue(MadokaAttributes.GEM_PURITY.get());
    }

    /**
     * 取仓库数据的根标签，首次访问时挂到 persistentData 上。
     *
     * <p>{@code getCompound} 在键不存在时返回游离的实例，改它不会落盘，
     * 所以先 {@code put} 一个空标签再取。</p>
     */
    static CompoundTag root(Player player) {
        CompoundTag data = player.getPersistentData();
        if (!data.contains(ROOT_KEY, Tag.TAG_COMPOUND)) {
            data.put(ROOT_KEY, new CompoundTag());
        }
        return data.getCompound(ROOT_KEY);
    }

    /**
     * 吸入污染。
     *
     * <p>半魔女化和魔女路线由本体 {@code addTaint} 自己挡掉，这里不用重复判断。
     * 实际增加量为 0 时不写盘。</p>
     */
    static void addTaint(Player player, float amount) {
        if (!(player instanceof ServerPlayer server) || amount <= 0.0F) return;
        PlayerMadokaData data = PlayerMadokaData.of(server);
        if (data.addTaint(amount) <= 0.0F) return;
        data.save(server);
        MadokaNetwork.syncTo(server);
    }

    /** 半魔女化判定，供「半魔女化时禁食」使用。 */
    static boolean isHalfWitch(Player player) {
        return PlayerMadokaData.of(player).isHalfWitch();
    }
}
