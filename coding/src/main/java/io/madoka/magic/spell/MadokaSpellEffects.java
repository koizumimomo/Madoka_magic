package io.madoka.magic.spell;

import io.madoka.magic.data.PlayerMadokaData;
import io.madoka.magic.faction.Faction;
import io.madoka.magic.registry.ModParticles.Atonement;
import io.madoka.magic.registry.ModParticles.Devotion;
import io.madoka.magic.util.MadokaMath;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.DoubleConsumer;

/**
 * 内置技能的**效果实现**（代码侧）。
 *
 * <p>元数据（名字 / 图标 / 冷却 / 魔力消耗 / 解锁等级）在
 * {@code data/madoka_magic/spells/*.json}；这里只写行为。</p>
 *
 * <p>要加新技能：写一份 JSON，再在这里注册一个实现即可。
 * 新行为类型用 {@code SpellCasting.registerEffect("madoka_magic:xxx", ...)} 注册，
 * JSON 里用 {@code "type": "madoka_magic:xxx"} 指向它。</p>
 *
 * <p>主动效果返回 {@link SpellCasting#RESULT_SUCCESS}/{@link SpellCasting#RESULT_NO_TARGET}/
 * {@link SpellCasting#RESULT_NOT_READY}：非 0 时施法方不扣资源、不进冷却。</p>
 */
public final class MadokaSpellEffects {

    /** 前缀：JSON 里的 type 默认带这个前缀。 */
    public static final String TYPE_PREFIX = "madoka_magic:";

    /** 花粉：每 0.5 秒一跳的持续伤害，共 8 秒。 */
    public static final int POLLEN_INTERVAL_TICKS = 10;
    public static final int POLLEN_DURATION_TICKS = 160;
    static final float POLLEN_TICK_DAMAGE = 1.0F;
    static final double BEE_STING_RANGE = 6.0D;
    static final double TULIP_DAMAGE = 5.0D;
    static final double BEE_STING_DAMAGE = 1.2D;

    /** 凋零：范围半径与基础伤害（花落爆炸复用）。 */
    public static final double WITHER_RADIUS = 4.0D;
    public static final double WITHER_BASE_DAMAGE = 10.0D;

    /** 赎罪之刃：锁定罪责最高敌人的搜索半径。 */
    public static final double REDEMPTION_RANGE = 16.0D;
    /** 赎罪之刃：基础伤害。 */
    public static final double REDEMPTION_BASE_DAMAGE = 6.0D;
    /** 赎罪之刃：每点罪责追加的伤害（"倍率随消耗的罪责量提升"）。 */
    public static final double REDEMPTION_DAMAGE_PER_GUILT = 1.0D;
    /** 赎罪之刃：低于这个罪责的目标不构成"处刑"条件。 */
    public static final float REDEMPTION_MIN_GUILT = 1.0F;
    /** 赎罪之刃：反噬比例（消耗罪责的 20%）。 */
    public static final float REDEMPTION_RECOIL_RATIO = 0.2F;

    private MadokaSpellEffects() {
    }

    /** 注册全部内置效果。 */
    public static void bootstrap() {
        WitchPlayerSpells.register();
        IdolSpells.registerEffects();
        SpellCasting.registerEffect(TYPE_PREFIX + "butterfly_slash", MadokaSpellEffects::butterflySlash);
        SpellCasting.registerEffect(TYPE_PREFIX + "blossom", MadokaSpellEffects::blossom);
        SpellCasting.registerEffect(TYPE_PREFIX + "bee_sting", MadokaSpellEffects::beeSting);
        TakeSpells.registerEffects();
        SpellCasting.registerEffect(TYPE_PREFIX + "thorn_embrace", MadokaSpellEffects::thornEmbrace);
        SpellCasting.registerEffect(TYPE_PREFIX + "redemption_blade", MadokaSpellEffects::redemptionBlade);

        SpellEffects.registerPassive(TYPE_PREFIX + "devotion_wing", MadokaPassives.DEVOTION_WING);
        SpellEffects.registerPassive(TYPE_PREFIX + "pollen", MadokaPassives.POLLEN);
        SpellEffects.registerPassive(TYPE_PREFIX + "obsession", MadokaPassives.OBSESSION);
        SpellEffects.registerPassive(TYPE_PREFIX + "ember", MadokaPassives.EMBER);
        SpellEffects.registerPassive(TYPE_PREFIX + "sin_mark", AtonementPassives.SIN_MARK);
        SpellEffects.registerPassive(TYPE_PREFIX + "atonement_repay", AtonementPassives.REPAY);
    }

    // ------------------------------------------------------------ 献身系 · 主动技能

    /**
     * 蝶翼斩：向前横扫，命中时回复少量生命。
     * <p>命中后由「献身之翼」被动挂上蝴蝶标记。</p>
     */
    private static int butterflySlash(ServerPlayer caster, SpellDefinition definition, DoubleConsumer reward) {
        ServerLevel level = caster.serverLevel();
        double range = SpellCasting.range(definition.parameter("range"));
        double halfAngle = Math.toRadians(Math.min(180.0D, definition.parameter("angle_degrees")) / 2.0D);
        double vertical = SpellCasting.range(definition.parameter("vertical_reach"));
        double yaw = Math.toRadians(caster.getYRot());
        Vec3 forward = new Vec3(-Math.sin(yaw), 0.0D, Math.cos(yaw));
        double cosine = Math.cos(halfAngle);
        float damage = (float) MadokaMath.finalDamage(caster, definition.parameter("damage"));
        boolean hit = false;
        AABB bounds = caster.getBoundingBox().inflate(range, vertical, range);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, bounds,
                e -> !(e instanceof Player) && SpellCasting.canAffect(caster, e))) {
            Vec3 offset = target.position().subtract(caster.position()).multiply(1.0D, 0.0D, 1.0D);
            double distance = offset.length();
            if (distance <= range && forward.dot(offset) >= distance * cosine && caster.hasLineOfSight(target)) {
                hit |= target.hurt(MadokaDamage.magicBurst(caster), damage);
            }
        }
        if (hit) {
            caster.heal(1.0F);
        }
        DevotionVisuals.slash(caster, forward, range, halfAngle);
        level.playSound(null, caster.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP,
                SoundSource.PLAYERS, 0.8F, 1.4F);
        return SpellCasting.RESULT_SUCCESS;
    }

    /**
     * 花落爆炸：原郁金香爆 + 凋零的合并。
     * 在 {@link BlossomState#enterFall} 切到花落之前调用，享受当前绽放加成。
     */
    static void flowerFallExplosion(ServerPlayer caster, SpellCasting.Cast cast) {
        ServerLevel level = caster.serverLevel();
        SpellDefinition blossom = SpellRegistry.get("blossom");
        double base = blossom != null ? blossom.parameter("explosion_damage") : TULIP_DAMAGE + WITHER_BASE_DAMAGE;
        double radius = blossom != null && blossom.parameter("explosion_radius") > 0.0D
                ? blossom.parameter("explosion_radius") : WITHER_RADIUS;
        double fall = blossom != null && blossom.parameter("explosion_fall_multiplier") > 0.0D
                ? blossom.parameter("explosion_fall_multiplier") : 1.5D;
        long gameTime = level.getGameTime();
        AABB box = caster.getBoundingBox().inflate(SpellCasting.range(radius));
        for (LivingEntity mob : level.getEntitiesOfClass(LivingEntity.class, box,
                e -> Faction.isFamiliar(e) && SpellCasting.canAffect(caster, e))) {
            double mark = ButterflyMark.getDamageMultiplier(mob, gameTime);
            mob.hurt(MadokaDamage.magicBurst(caster, cast),
                    (float) MadokaMath.finalDamage(caster, base * fall * mark));
        }
        level.playSound(null, caster.blockPosition(), SoundEvents.GENERIC_EXPLODE,
                SoundSource.PLAYERS, 0.9F, 1.4F);
        DevotionVisuals.tulips(caster);
        DevotionVisuals.wither(caster, false, true);
    }

    /**
     * 花期：开启绽放状态。
     * <p>真正的结算在 {@link BlossomState#tick(ServerPlayer)}，这里只负责开启。</p>
     */
    private static int blossom(ServerPlayer caster) {
        ServerLevel level = caster.serverLevel();
        if (!BlossomState.start(caster)) {
            return SpellCasting.RESULT_NOT_READY;
        }
        level.playSound(null, caster.blockPosition(), SoundEvents.BEACON_ACTIVATE,
                SoundSource.PLAYERS, 0.8F, 1.5F);
        DevotionVisuals.blossom(caster, Devotion.BLOOM);
        return SpellCasting.RESULT_SUCCESS;
    }

    // ------------------------------------------------------------ 赎罪系 · 主动技能

    /**
     * 荆棘之拥：在周围生成深蓝荆棘，束缚范围内的敌人。
     * <p>定身、每秒持续伤害与反刺由 {@link ThornTracker} 结算。</p>
     */
    private static int thornEmbrace(ServerPlayer caster) {
        ServerLevel level = caster.serverLevel();
        long gameTime = level.getGameTime();
        int count = ThornTracker.apply(caster, gameTime);
        if (count <= 0) {
            return SpellCasting.RESULT_NO_TARGET;
        }
        level.playSound(null, caster.blockPosition(), SoundEvents.SOUL_ESCAPE,
                SoundSource.PLAYERS, 0.8F, 0.7F);
        level.sendParticles(Atonement.THORN.get(PlayerMadokaData.of(caster).usesDarkPalette()),
                caster.getX(), caster.getY() + 0.6D, caster.getZ(),
                50, SpellCasting.range(1.6D), SpellCasting.range(0.6D), SpellCasting.range(1.6D), 0.03D);
        return SpellCasting.RESULT_SUCCESS;
    }

    /**
     * 赎罪之刃：锁定<b>罪责最高</b>的敌人，消费它的罪责打出一次爆发。
     *
     * <p>设计要点：</p>
     * <ul>
     *   <li>目标自动锁定"欠她最多的那个"（{@link GuiltMark#findHighest}）。</li>
     *   <li>伤害倍率随消费的罪责量提升。</li>
     *   <li><b>处刑</b>：无视同阵营 50% 减免（跨阵营结算），用 {@link DamageContext} 标记。</li>
     *   <li><b>反噬</b>：玩家自身承受消费量 20% 的真实伤害（"用罪责攻击也要付代价"）。</li>
     * </ul>
     */
    private static int redemptionBlade(ServerPlayer caster) {
        ServerLevel level = caster.serverLevel();
        LivingEntity target = redemptionTarget(caster);
        if (target == null) {
            return SpellCasting.RESULT_NO_TARGET;
        }
        float guilt = GuiltMark.consume(target, caster.getUUID());
        if (guilt <= 0.0F) {
            return SpellCasting.RESULT_NOT_READY;
        }
        float damage = (float) MadokaMath.finalDamage(caster, redemptionDamage(guilt));

        // 处刑：无视同阵营减免（目标现在基本都是眷属，本就跨阵营；这是给未来留的语义）
        DamageContext.runBypassingSameFaction(() ->
                target.hurt(MadokaDamage.magicBurst(caster), damage));

        // 银白色刀刃自下而上贯穿
        boolean dark = PlayerMadokaData.of(caster).usesDarkPalette();
        level.sendParticles(Atonement.BLADE.get(dark),
                target.getX(), target.getY() + 0.2D, target.getZ(),
                8, 0.1D, 0.1D, 0.1D, 0.02D);
        level.sendParticles(Atonement.BLADE.get(dark),
                target.getX(), target.getY() + target.getBbHeight() * 0.6D, target.getZ(),
                24, SpellCasting.range(0.25D), SpellCasting.range(0.6D), SpellCasting.range(0.25D), 0.04D);
        level.playSound(null, target.blockPosition(), SoundEvents.PLAYER_ATTACK_CRIT,
                SoundSource.PLAYERS, 1.0F, 0.7F);

        // 反噬：真的会掉血
        float recoil = guilt * REDEMPTION_RECOIL_RATIO;
        if (recoil > 0.0F) {
            caster.hurt(level.damageSources().magic(), recoil);
        }
        return SpellCasting.RESULT_SUCCESS;
    }

    static double redemptionDamage(float guilt) {
        return REDEMPTION_BASE_DAMAGE + guilt * REDEMPTION_DAMAGE_PER_GUILT;
    }

    static LivingEntity redemptionTarget(ServerPlayer caster) {
        return GuiltMark.findHighest(caster, SpellCasting.range(REDEMPTION_RANGE), REDEMPTION_MIN_GUILT);
    }

    // ------------------------------------------------------------ 其它系的主动技能

    /**
     * 蜂刺：伤害 + 中毒 + 注射（抽血/回魔 + 被索取）；无目标也可空放。
     */
    private static int beeSting(ServerPlayer caster, SpellDefinition definition, DoubleConsumer reward) {
        ServerLevel level = caster.serverLevel();
        double range = SpellCasting.range(definition.parameter("range") > 0.0D
                ? definition.parameter("range") : BEE_STING_RANGE);
        LivingEntity target = SpellCasting.aimedMob(caster, range,
                e -> Faction.isFamiliar(e) && SpellCasting.canAffect(caster, e));
        if (target != null) {
            float before = target.getHealth();
            double base = definition.parameter("damage") > 0.0D
                    ? definition.parameter("damage") : BEE_STING_DAMAGE;
            boolean hit = target.hurt(MadokaDamage.magicBurst(caster),
                    (float) MadokaMath.finalDamage(caster, base));
            float healthLost = before - target.getHealth();
            if (hit && healthLost > 0.0F) {
                double healRatio = definition.parameter("heal_ratio");
                if (target instanceof Mob mob && TakeSpells.isCoated(level, mob)) {
                    healRatio += definition.parameter("honey_heal_bonus");
                }
                caster.heal((float) (healthLost * healRatio));
                reward.accept(definition.parameter("mana_return"));
                boolean dark = PlayerMadokaData.of(caster).usesDarkPalette();
                if (target instanceof Mob mob) {
                    long now = level.getGameTime();
                    TakeSpells.honeyHit(level, mob, now, dark);
                    TakeSpells.drainHit(level, mob, caster, now);
                }
                TakeVisuals.burst(level, target.getBoundingBox().getCenter(), 8, 0.22D, dark);
            }
            target.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 0));
        } else {
            TakeVisuals.sting(caster, caster.getEyePosition()
                    .add(caster.getLookAngle().scale(range)));
        }
        level.playSound(null, caster.blockPosition(), SoundEvents.SPIDER_AMBIENT,
                SoundSource.PLAYERS, 0.6F, 1.8F);
        return SpellCasting.RESULT_SUCCESS;
    }

}
