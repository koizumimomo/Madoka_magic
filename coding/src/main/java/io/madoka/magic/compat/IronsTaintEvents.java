package io.madoka.magic.compat;

import io.madoka.magic.config.MadokaConfig;
import io.madoka.magic.data.PlayerMadokaData;
import io.madoka.magic.network.MadokaNetwork;
import io.madoka.magic.util.MadokaMath;
import io.redspace.ironsspellbooks.api.events.SpellOnCastEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * 仅在安装了 Iron's Spells 'n Spellbooks 时才会被注册的监听器。
 *
 * <p>因为事件参数类型是铁魔法的类，本类<b>只有在
 * {@link IronsCompat#isPresent()} 为 true 时才允许被加载</b>，
 * 由 {@link io.madoka.magic.MadokaMagic} 在构造时按条件注册。</p>
 */
public class IronsTaintEvents {

    /**
     * 铁魔法的法术也算"施法"：签约玩家释放时按<b>法力消耗</b>叠加污染。
     *
     * <p>按次算会让入门法术和大招一个价，玩家自然只放大招；按法力算，
     * 一次 200 法力的大招约 20 点，等同于一颗悲叹之种。</p>
     */
    @SubscribeEvent
    public void onSpellCast(SpellOnCastEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        PlayerMadokaData data = PlayerMadokaData.of(player);
        if (!data.isTransformed()) {
            return;
        }
        int mana = Math.max(0, event.getManaCost());
        // 个别法术魔力消耗为 0，退回按次计费，免得白嫖。
        float base = mana > 0
                ? mana * MadokaConfig.TAINT_PER_IRONS_MANA.get().floatValue()
                : MadokaConfig.TAINT_PER_CAST.get().floatValue();
        float amount = base * MadokaMath.taintRate(player);
        if (amount > 0.0F) {
            data.addTaint(amount);
            data.save(player);
            MadokaNetwork.syncTo(player);
        }
    }
}
