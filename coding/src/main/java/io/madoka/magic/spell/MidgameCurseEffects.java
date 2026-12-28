package io.madoka.magic.spell;

import io.madoka.magic.MadokaMagic;
import io.madoka.magic.data.PlayerMadokaData;
import io.madoka.magic.entity.ParadeSoldierEntity;
import io.madoka.magic.entity.WitchCombat;
import io.madoka.magic.faction.Faction;
import io.madoka.magic.network.MadokaNetwork;
import io.madoka.magic.network.SalvationWardFx;
import io.madoka.magic.registry.MadokaAttributes;
import io.madoka.magic.util.MadokaMath;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** 阶段二咒具的服务端运行状态；只有救济冷却跨装备、维度及重登保留。 */
@Mod.EventBusSubscriber(modid = MadokaMagic.MODID)
public final class MidgameCurseEffects {
    public static final String SALVATION_COOLDOWN = "curse:salvation_ward";
    private static final String WARD_UNTIL = "madoka_salvation_cooldown";
    private static final String WARD_LENGTH = "madoka_salvation_cooldown_length";
    private static final UUID TIDE_SPEED = UUID.fromString("444961d4-01a8-4e96-904e-9ca678bd5d7c");
    private static final UUID SALVATION_POWER = UUID.fromString("d593cdf4-a8cb-40ed-86a5-f23437d74513");
    private static final double STILL_DISTANCE_SQR = 0.025 * 0.025;
    private static final Map<ServerPlayer, State> STATES = new WeakHashMap<>();

    private static final class State {
        final ServerLevel level;
        final String session;
        final int rank;
        final String kind;
        final List<ParadeSoldierEntity> soldiers = new ArrayList<>();
        Vec3 stillAt;
        Vec3 lastStep;
        long teaAt;
        long teaPulse;
        long chargeUntil;
        boolean sprinting;
        boolean sprintSpent;
        long shieldUntil;
        long shieldVisualStart;
        long shieldVisualEnd;

        State(ServerPlayer player, OriginalCurseEffects.Active relic) {
            level = player.serverLevel();
            session = relic.session();
            rank = relic.rank();
            kind = relic.definition().kind();
            stillAt = lastStep = player.position();
            teaAt = now(player) + ticks(relic, "still_ticks");
        }
    }

    private MidgameCurseEffects() {}

    private static boolean supported(String kind) {
        return switch (kind) {
            case "tea_party", "tidal_conch", "dueling_ribbon", "parade_soldier", "salvation_ring" -> true;
            default -> false;
        };
    }

    private static long now(ServerPlayer player) {
        return player.serverLevel().getServer().overworld().getGameTime();
    }

    private static double value(OriginalCurseEffects.Active relic, String name) {
        return relic.definition().value(name, relic.rank());
    }

    private static double scaled(OriginalCurseEffects.Active relic, String name) {
        return value(relic, name) * relic.matching();
    }

    private static int ticks(OriginalCurseEffects.Active relic, String name) {
        return Math.max(1, (int) Math.round(value(relic, name)));
    }

    private static OriginalCurseEffects.Active equipped(ServerPlayer player) {
        var relic = OriginalCurseEffects.active(player);
        return relic != null && supported(relic.definition().kind()) ? relic : null;
    }

    private static State state(ServerPlayer player, OriginalCurseEffects.Active relic) {
        var old = STATES.get(player);
        if (relic == null) {
            if (old != null) clear(player);
            return null;
        }
        if (old != null && old.level == player.level() && old.rank == relic.rank()
                && old.kind.equals(relic.definition().kind()) && old.session.equals(relic.session())) return old;
        if (old != null) clear(player);
        var next = new State(player, relic);
        STATES.put(player, next);
        return next;
    }

    private static void clear(ServerPlayer player) {
        var state = STATES.remove(player);
        if (state == null) return;
        state.soldiers.forEach(ParadeSoldierEntity::discard);
        if (state.kind.equals("tidal_conch")) setTideSpeed(player, 0);
        if (state.kind.equals("salvation_ring")) {
            if (state.level == player.level() && state.shieldUntil > now(player)) SalvationWardFx.clear(player);
            modifier(player.getAttribute(MadokaAttributes.MAGIC_POWER.get()), SALVATION_POWER,
                    "salvation_power", 0, AttributeModifier.Operation.ADDITION);
        }
    }

    private static void modifier(AttributeInstance attribute, UUID id, String name, double amount,
                                 AttributeModifier.Operation operation) {
        if (attribute == null) return;
        var existing = attribute.getModifier(id);
        if (existing != null && existing.getAmount() == amount) return;
        attribute.removeModifier(id);
        if (amount != 0) attribute.addTransientModifier(new AttributeModifier(id, name, amount, operation));
    }

    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        var relic = equipped(player);
        var state = state(player, relic);
        if (state == null) return;
        long tick = now(player);
        switch (state.kind) {
            case "tea_party" -> tickTea(player, relic, state, tick);
            case "tidal_conch" -> tickTide(player, relic);
            case "dueling_ribbon" -> ribbonStep(player, relic, state, tick);
            case "parade_soldier" -> state.soldiers.removeIf(ParadeSoldierEntity::isRemoved);
            case "salvation_ring" -> tickSalvation(player, relic, state, tick);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void drown(LivingAttackEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !event.getSource().is(DamageTypes.DROWN)) return;
        var relic = equipped(player);
        if (relic != null && relic.definition().kind().equals("tidal_conch") && value(relic, "drown_immunity") > 0) {
            player.setAirSupply(player.getMaxAirSupply());
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void defend(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !reducible(event.getSource())
                || !positive(event.getAmount())) return;
        var relic = equipped(player);
        var state = state(player, relic);
        if (state == null) return;
        double reduction = 0;
        if (state.kind.equals("tea_party")) {
            long tick = now(player);
            if (value(relic, "hit_interrupts") > 0) resetTea(player, relic, state, tick);
            else if (teaReady(player, relic, state, tick)) reduction = scaled(relic, "damage_reduction");
        } else if (state.kind.equals("parade_soldier") && state.soldiers.stream().anyMatch(s -> s.isAlive())) {
            reduction = scaled(relic, "damage_reduction");
        }
        if (reduction > 0) event.setAmount((float) (event.getAmount() * (1 - Math.min(1, reduction))));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void damage(LivingDamageEvent event) {
        var source = event.getSource();
        if (!positive(event.getAmount()) || !reducible(source)) return;
        var victim = event.getEntity();
        if (source.getEntity() instanceof ServerPlayer attacker && validHit(attacker, victim) && !(source instanceof ParadeHit)) {
            var relic = equipped(attacker);
            var state = state(attacker, relic);
            if (state != null) {
                long tick = now(attacker);
                switch (state.kind) {
                    case "tidal_conch" -> splash(attacker, victim, relic, event);
                    case "dueling_ribbon" -> ribbonHit(attacker, victim, relic, state, tick, event);
                    case "salvation_ring" -> {
                        if (state.shieldUntil > tick) amplify(event, scaled(relic, "ward_damage_bonus"));
                    }
                }
            }
        }
        if (victim instanceof ServerPlayer player) {
            var relic = equipped(player);
            if (relic != null && relic.definition().kind().equals("salvation_ring")) {
                var state = state(player, relic);
                long tick = now(player);
                if (belowThreshold(player, relic) && state.shieldUntil <= tick) raiseShield(player, relic, state, tick);
                if (state.shieldUntil > tick && event.getAmount() >= player.getHealth()) {
                    state.shieldUntil = 0;
                    event.setAmount(0);
                    SalvationWardFx.shatter(player, wardImpactAngle(player, source));
                    player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.GLASS_BREAK,
                            SoundSource.PLAYERS, 0.7f, 1.25f);
                }
            }
        }
    }

    private static boolean positive(float amount) {
        return Float.isFinite(amount) && amount > 0;
    }

    private static boolean reducible(DamageSource source) {
        return !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && !source.is(WitchCombat.FAMILIAR_LINK)
                && !OriginalCurseEffects.isSettlement(source);
    }

    private static boolean validHit(ServerPlayer owner, LivingEntity target) {
        return owner.level() == target.level() && SpellCasting.canAffect(owner, target) && !allied(owner, target);
    }

    private static boolean allied(ServerPlayer owner, LivingEntity target) {
        return owner == target || owner.isAlliedTo(target) || target.isAlliedTo(owner)
                || target instanceof OwnableEntity pet && owner.getUUID().equals(pet.getOwnerUUID());
    }

    static boolean soldierTarget(ServerPlayer owner, LivingEntity target) {
        return Faction.isFamiliar(target) && validHit(owner, target);
    }

    private static void amplify(LivingDamageEvent event, double bonus) {
        if (bonus > 0) event.setAmount((float) (event.getAmount() * (1 + bonus)));
    }

    private static void resetTea(ServerPlayer p, OriginalCurseEffects.Active relic, State state, long tick) {
        state.stillAt = p.position();
        state.teaAt = tick + ticks(relic, "still_ticks");
        state.teaPulse = 0;
    }

    private static boolean teaReady(ServerPlayer p, OriginalCurseEffects.Active relic, State state, long tick) {
        if (state.stillAt.distanceToSqr(p.position()) > STILL_DISTANCE_SQR) resetTea(p, relic, state, tick);
        return tick >= state.teaAt;
    }

    private static void tickTea(ServerPlayer p, OriginalCurseEffects.Active relic, State state, long tick) {
        if (!teaReady(p, relic, state, tick) || tick < state.teaPulse) return;
        if (state.teaPulse == 0) {
            p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                    SoundSource.PLAYERS, 0.6f, 1.4f);
        }
        state.teaPulse = tick + 20;
        if (p.getHealth() < p.getMaxHealth()) p.heal((float) (p.getMaxHealth() * scaled(relic, "health_per_second")));
        var data = PlayerMadokaData.of(p);
        double max = MadokaMath.manaMax(p);
        if (data.getMana() < max) {
            data.setMana(Math.min(max, data.getMana() + max * scaled(relic, "mana_per_second")));
            data.save(p);
            MadokaNetwork.syncTo(p);
        }
        particles(p, ParticleTypes.HAPPY_VILLAGER, 5);
    }

    private static void setTideSpeed(ServerPlayer p, double speed) {
        modifier(p.getAttribute(Attributes.MOVEMENT_SPEED), TIDE_SPEED, "tidal_speed", speed,
                AttributeModifier.Operation.MULTIPLY_TOTAL);
        modifier(p.getAttribute(ForgeMod.SWIM_SPEED.get()), TIDE_SPEED, "tidal_swim_speed", speed,
                AttributeModifier.Operation.MULTIPLY_TOTAL);
    }

    private static void tickTide(ServerPlayer p, OriginalCurseEffects.Active relic) {
        boolean wet = p.isInWaterOrRain();
        setTideSpeed(p, wet ? scaled(relic, "speed_bonus") : 0);
        if (p.isUnderWater() && value(relic, "drown_immunity") > 0 && p.getAirSupply() < p.getMaxAirSupply()) {
            p.setAirSupply(p.getMaxAirSupply());
        }
    }

    private static void splash(ServerPlayer p, LivingEntity victim, OriginalCurseEffects.Active relic, LivingDamageEvent event) {
        boolean submergedHit = p.isInWater() && value(relic, "water_damage_bonus") > 0;
        double terrain = p.isInWaterOrRain() ? 1 : value(relic, "land_multiplier");
        double bonus = terrain * scaled(relic, submergedHit ? "water_damage_bonus" : "splash_bonus");
        if (bonus <= 0) return;
        // 水伤附于这次有效命中，沿用该命中的护甲、护盾和归属；不对同一目标再次调用 hurt。
        amplify(event, bonus);
        int slow = (int) Math.round(terrain * scaled(relic, submergedHit ? "water_slow_ticks" : "slow_ticks"));
        if (slow > 0) victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, slow), p);
        particles(victim, ParticleTypes.SPLASH, 9);
    }

    private static void ribbonStep(ServerPlayer p, OriginalCurseEffects.Active relic, State state, long tick) {
        boolean sprint = p.isSprinting() && !p.isPassenger();
        if (!sprint) state.sprintSpent = false;
        Vec3 step = p.position().subtract(state.lastStep);
        if (sprint && !state.sprintSpent && step.horizontalDistanceSqr() > 0.0004 && step.lengthSqr() <= 4) {
            state.chargeUntil = tick + ticks(relic, "window_ticks");
        }
        state.lastStep = p.position();
        state.sprinting = sprint;
    }

    private static void ribbonHit(ServerPlayer p, LivingEntity victim, OriginalCurseEffects.Active relic,
                                  State state, long tick, LivingDamageEvent event) {
        ribbonStep(p, relic, state, tick);
        if (state.chargeUntil <= tick) return;
        state.chargeUntil = 0;
        state.sprintSpent = state.sprinting;
        amplify(event, scaled(relic, "damage_bonus"));
        particles(victim, ParticleTypes.CRIT, 12);
        p.serverLevel().playSound(null, victim.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP,
                SoundSource.PLAYERS, 0.65f, 1.3f);
        if (value(relic, "cooldown_ratio") > 0) {
            MadokaDamage.discountSpell(event.getSource(), p, scaled(relic, "cooldown_ratio"),
                    ticks(relic, "cooldown_cap_ticks"));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void kill(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer dead) clear(dead);
        var source = event.getSource();
        if (!(source.getEntity() instanceof ServerPlayer owner) || source instanceof ParadeHit
                || !reducible(source) || !owner.isAlive() || event.getEntity() instanceof ArmorStand
                || allied(owner, event.getEntity())) return;
        var relic = equipped(owner);
        if (relic == null || !relic.definition().kind().equals("parade_soldier")) return;
        var state = state(owner, relic);
        state.soldiers.removeIf(ParadeSoldierEntity::isRemoved);
        int limit = Math.min(4, (int) value(relic, "max_soldiers"));
        if (state.soldiers.size() >= limit) return;
        int occupied = 0;
        for (var existing : state.soldiers) occupied |= 1 << existing.paradeSlot();
        int slot = Integer.numberOfTrailingZeros(~occupied);
        var soldier = ParadeSoldierEntity.spawn(owner, slot,
                owner.level().getGameTime() + Math.max(1, Math.round(scaled(relic, "lifetime_ticks"))));
        if (soldier != null) state.soldiers.add(soldier);
    }

    public static void tickSoldier(ServerPlayer owner, ParadeSoldierEntity soldier, boolean expired) {
        var relic = equipped(owner);
        var state = state(owner, relic);
        if (state == null || !state.soldiers.contains(soldier)) {
            soldier.discard();
            return;
        }
        if (expired) {
            state.soldiers.remove(soldier);
            soldier.discard();
            double radius = Math.min(12, value(relic, "blast_radius"));
            if (radius <= 0) return;
            var level = owner.serverLevel();
            var point = soldier.position();
            level.sendParticles(ParticleTypes.EXPLOSION, point.x, point.y + 0.5, point.z, 1, 0, 0, 0, 0);
            level.playSound(null, soldier.blockPosition(), SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.PLAYERS, 0.65f, 1);
            for (var mob : level.getEntitiesOfClass(LivingEntity.class, soldier.getBoundingBox().inflate(radius),
                    target -> target.distanceToSqr(point) <= radius * radius && soldierTarget(owner, target)
                            && soldier.hasLineOfSight(target))) {
                soldierDamage(owner, soldier, mob, scaled(relic, "blast_damage"));
            }
        } else {
            soldier.patrol(owner, Math.min(24, value(relic, "search_radius")), ticks(relic, "attack_interval_ticks"),
                    target -> soldierTarget(owner, target), target -> soldierDamage(owner, soldier, target, scaled(relic, "hit_damage")));
        }
    }

    private static void soldierDamage(ServerPlayer owner, ParadeSoldierEntity soldier, LivingEntity target, double base) {
        float damage = (float) MadokaMath.finalDamage(owner, base);
        if (positive(damage)) target.hurt(new ParadeHit(owner, soldier), damage);
    }

    /** 保留玩家的击杀归属，但兵偶的伤害不能消耗缎带充能或再召唤兵偶。 */
    private static final class ParadeHit extends DamageSource {
        ParadeHit(ServerPlayer owner, ParadeSoldierEntity soldier) {
            super(MadokaDamage.magicBurst(owner).typeHolder(), soldier, owner);
        }
    }

    private static boolean belowThreshold(ServerPlayer player, OriginalCurseEffects.Active relic) {
        return player.getHealth() < player.getMaxHealth() * value(relic, "ward_threshold");
    }

    private static void tickSalvation(ServerPlayer p, OriginalCurseEffects.Active relic, State state, long tick) {
        double step = value(relic, "missing_health_step");
        double missing = 1.0 - p.getHealth() / (double) p.getMaxHealth();
        int layers = step > 0 ? (int) Math.floor(Math.max(0, missing + 1e-7) / step) : 0;
        modifier(p.getAttribute(MadokaAttributes.MAGIC_POWER.get()), SALVATION_POWER, "salvation_power",
                layers * scaled(relic, "power_per_step"), AttributeModifier.Operation.ADDITION);
        if (state.shieldUntil <= tick && belowThreshold(p, relic)) raiseShield(p, relic, state, tick);
    }

    private static float wardImpactAngle(ServerPlayer player, DamageSource source) {
        if (source.getDirectEntity() instanceof Projectile projectile) {
            var movement = projectile.getDeltaMovement();
            if (movement.horizontalDistanceSqr() > 1e-5) {
                return (float) Math.atan2(-movement.z, -movement.x);
            }
        }
        Vec3 origin = source.getSourcePosition();
        Vec3 offset = origin == null ? Vec3.ZERO : origin.subtract(player.position());
        if (offset.horizontalDistanceSqr() <= 1e-5 && source.getEntity() != null) {
            offset = source.getEntity().position().subtract(player.position());
        }
        // 摔落等没有水平来向的伤害，从正面花瓣起裂。
        return offset.horizontalDistanceSqr() > 1e-5 ? (float) Math.atan2(offset.z, offset.x)
                : (float) Math.toRadians(player.yBodyRot + 90);
    }

    private static void raiseShield(ServerPlayer p, OriginalCurseEffects.Active relic, State state, long tick) {
        var data = p.getPersistentData();
        if (tick < data.getLong(WARD_UNTIL)) return;
        int cooldown = ticks(relic, "ward_cooldown_ticks");
        long duration = Math.max(1, Math.round(scaled(relic, "ward_duration_ticks")));
        state.shieldUntil = tick + duration;
        state.shieldVisualStart = p.serverLevel().getGameTime();
        state.shieldVisualEnd = state.shieldVisualStart + duration;
        data.putLong(WARD_UNTIL, tick + cooldown);
        data.putInt(WARD_LENGTH, cooldown);
        SalvationWardFx.open(p, null, state.shieldVisualStart, state.shieldVisualEnd);
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                SoundSource.PLAYERS, 0.8f, 0.85f);
        MadokaNetwork.syncTo(p);
    }

    private static void particles(LivingEntity entity, net.minecraft.core.particles.ParticleOptions type, int count) {
        if (entity.level() instanceof ServerLevel level) {
            level.sendParticles(type, entity.getX(), entity.getY() + entity.getBbHeight() * 0.55, entity.getZ(),
                    count, 0.28, 0.25, 0.28, 0.04);
        }
    }

    public static void addCooldowns(ServerPlayer p, CompoundTag result) {
        var relic = equipped(p);
        if (relic == null || !relic.definition().kind().equals("salvation_ring")) return;
        var state = p.getPersistentData();
        long remaining = state.getLong(WARD_UNTIL) - now(p);
        if (remaining <= 0) return;
        var cd = new CompoundTag();
        cd.putLong("remaining", remaining);
        cd.putInt("total", state.getInt(WARD_LENGTH));
        result.put(SALVATION_COOLDOWN, cd);
    }

    @SubscribeEvent
    public static void clone(PlayerEvent.Clone event) {
        var old = event.getOriginal().getPersistentData();
        if (!old.contains(WARD_UNTIL)) return;
        var next = event.getEntity().getPersistentData();
        next.putLong(WARD_UNTIL, old.getLong(WARD_UNTIL));
        next.putInt(WARD_LENGTH, old.getInt(WARD_LENGTH));
    }

    @SubscribeEvent
    public static void startTracking(PlayerEvent.StartTracking event) {
        if (!(event.getEntity() instanceof ServerPlayer watcher) || !(event.getTarget() instanceof ServerPlayer owner)) return;
        var state = STATES.get(owner);
        if (state != null && state.level == owner.level() && state.shieldUntil > now(owner)) {
            SalvationWardFx.open(owner, watcher, state.shieldVisualStart, state.shieldVisualEnd);
        }
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) clear(player);
    }
}
