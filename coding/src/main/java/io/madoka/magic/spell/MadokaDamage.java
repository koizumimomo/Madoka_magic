package io.madoka.magic.spell;

import io.madoka.magic.MadokaMagic;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;

/**
 * 魔法少女技能共用的伤害类型「魔力冲击」。
 *
 * <p>通过 {@code minecraft:bypasses_cooldown} 无视原版受击无敌帧，
 * 高频多段技能不会被无敌帧吞掉后续伤害；普通近战攻击仍走原版 playerAttack。</p>
 */
public final class MadokaDamage {
    public static final ResourceKey<DamageType> MAGIC_BURST = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(MadokaMagic.MODID, "magic_burst"));

    private MadokaDamage() {
    }

    public static DamageSource magicBurst(ServerPlayer caster) {
        return magicBurst(caster, SpellCasting.executing(caster));
    }

    static DamageSource magicBurst(ServerPlayer caster, SpellCasting.Cast cast) {
        var type = caster.serverLevel().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(MAGIC_BURST);
        return cast == null ? new DamageSource(type, caster, caster) : new SpellHit(type, caster, cast);
    }

    static void discountSpell(DamageSource source, ServerPlayer caster, double ratio, int cap) {
        if (source instanceof SpellHit hit && hit.getEntity() == caster) {
            SpellCasting.discount(caster, hit.cast, ratio, cap);
        }
    }

    private static final class SpellHit extends DamageSource {
        final SpellCasting.Cast cast;

        SpellHit(net.minecraft.core.Holder<DamageType> type, ServerPlayer caster, SpellCasting.Cast cast) {
            super(type, caster, caster);
            this.cast = cast;
        }
    }
}
