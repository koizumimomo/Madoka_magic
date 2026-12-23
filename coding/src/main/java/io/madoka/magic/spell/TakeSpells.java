package io.madoka.magic.spell;

import io.madoka.magic.MadokaMagic;
import io.madoka.magic.data.PlayerMadokaData;
import io.madoka.magic.faction.Faction;
import io.madoka.magic.registry.ModParticles.Take;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.DoubleConsumer;

/**
 * 索取系：蜂刺 + 蜂群两个主动。
 *
 * <p>蜂蜜并入蜂群命中，注射并入蜂刺；迷幻与蒲公英改为被动。</p>
 */
@Mod.EventBusSubscriber(modid = MadokaMagic.MODID)
public final class TakeSpells {
    private static final String HONEY = "honey";
    private static final String ILLUSION = "illusion";
    private static final String DANDELION = "dandelion_drift";
    private static final String BEE_STING = "bee_sting";
    private static final UUID HONEY_SLOW = UUID.fromString("8663a359-8fba-418b-854b-d2569bfc7ee2");
    private static final DustParticleOptions AMBER = new DustParticleOptions(
            new Vector3f(0.91F, 0.64F, 0.24F), 0.8F);
    private static final Map<ServerLevel, FieldState> FIELDS = new HashMap<>();
    private static final Map<UUID, Long> DANDELION_READY = new HashMap<>();

    private TakeSpells() {
    }

    static void registerEffects() {
        SpellCasting.registerEffect(MadokaMagic.MODID + ":swarm_call", HoneySwarm::summon);
        SpellEffects.registerPassive(MadokaMagic.MODID + ":illusion", ILLUSION_PASSIVE);
        SpellEffects.registerPassive(MadokaMagic.MODID + ":dandelion_drift", DANDELION_PASSIVE);
    }

    private static final class Coating {
        final SpellDefinition definition;
        final Map<UUID, Long> layers = new HashMap<>();
        boolean dark;

        Coating(SpellDefinition definition, boolean dark) {
            this.definition = definition;
            this.dark = dark;
        }
    }

    private record Illusion(Mob target, SpellDefinition definition, long end, boolean dark) {
    }

    private record Drain(UUID owner, int stacks, long end) {
    }

    private static final class FieldState {
        final Map<Mob, Coating> coatings = new HashMap<>();
        final Map<Mob, Illusion> illusions = new HashMap<>();
        final Map<Mob, Drain> drains = new HashMap<>();

        boolean isEmpty() {
            return coatings.isEmpty() && illusions.isEmpty() && drains.isEmpty();
        }
    }

    private static FieldState state(ServerLevel level) {
        return FIELDS.computeIfAbsent(level, key -> new FieldState());
    }

    private static void coat(FieldState state, Mob mob, UUID cast, SpellDefinition definition, long now,
                             boolean dark) {
        Coating coating = state.coatings.computeIfAbsent(mob, key -> new Coating(definition, dark));
        coating.dark = dark;
        coating.layers.put(cast, now + definition.ticks("linger_seconds"));
        applySlow(mob, coating);
    }

    /** 蜜蜂/蜂刺命中时挂一层蜂蜜（减速/黏滞）。 */
    static void honeyHit(ServerLevel level, Mob mob, long now, boolean dark) {
        SpellDefinition honey = SpellRegistry.get(HONEY);
        if (honey != null) {
            coat(state(level), mob, UUID.randomUUID(), honey, now, dark);
        }
    }

    static boolean isCoated(ServerLevel level, Mob mob) {
        FieldState state = FIELDS.get(level);
        return state != null && state.coatings.containsKey(mob);
    }

    /** 蜂刺/蜂群命中时叠“被索取”：目标受到的来自该玩家的伤害提高。 */
    static void drainHit(ServerLevel level, Mob mob, ServerPlayer owner, long now) {
        SpellDefinition definition = SpellRegistry.get(BEE_STING);
        if (definition == null) {
            return;
        }
        FieldState state = state(level);
        Drain old = state.drains.get(mob);
        int gain = Math.max(1, (int) definition.parameter("drain_stacks"));
        int max = Math.max(gain, (int) definition.parameter("drain_max_stacks"));
        int stacks = old != null && old.owner().equals(owner.getUUID()) && now < old.end()
                ? Math.min(max, old.stacks() + gain) : gain;
        state.drains.put(mob, new Drain(owner.getUUID(), stacks,
                now + definition.ticks("drain_duration_seconds")));
    }

    /** 迷幻被动：蜜蜂命中时概率让目标短暂攻击附近的同伴。 */
    static final SpellEffects.PassiveEffect ILLUSION_PASSIVE = new SpellEffects.PassiveEffect() {
        @Override
        public void onDealDamage(ServerPlayer caster, LivingEntity target, float amount) {
            if (!(target instanceof Mob mob) || !(caster.level() instanceof ServerLevel level)) {
                return;
            }
            SpellDefinition definition = SpellRegistry.get(ILLUSION);
            if (definition == null || caster.getRandom().nextDouble() >= definition.parameter("trigger_chance")) {
                return;
            }
            applyIllusion(level, mob, definition, level.getGameTime(),
                    PlayerMadokaData.of(caster).usesDarkPalette());
        }
    };

    /** 蒲公英被动：低血量受击时一次逃生，长冷却。 */
    static final SpellEffects.PassiveEffect DANDELION_PASSIVE = new SpellEffects.PassiveEffect() {
        @Override
        public void onTakeDamage(ServerPlayer victim, LivingEntity attacker, float amount) {
            if (!(victim.level() instanceof ServerLevel level)) {
                return;
            }
            SpellDefinition definition = SpellRegistry.get(DANDELION);
            if (definition == null) {
                return;
            }
            float projected = victim.getHealth() - amount;
            if (projected > victim.getMaxHealth() * definition.parameter("trigger_health")) {
                return;
            }
            long now = level.getGameTime();
            if (now < DANDELION_READY.getOrDefault(victim.getUUID(), 0L)) {
                return;
            }
            DANDELION_READY.put(victim.getUUID(), now + definition.ticks("cooldown_seconds"));
            Vec3 motion = victim.getDeltaMovement();
            victim.setDeltaMovement(motion.x, definition.parameter("launch_up"), motion.z);
            victim.hurtMarked = true;
            victim.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING,
                    definition.ticks("slow_falling_seconds"), 0));
            victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED,
                    definition.ticks("speed_seconds"), 1));
            boolean dark = PlayerMadokaData.of(victim).usesDarkPalette();
            level.sendParticles(dark ? TakeVisuals.amber(true) : AMBER,
                    victim.getX(), victim.getY() + 1.0D, victim.getZ(),
                    14, 0.4D, 0.4D, 0.4D, 0.03D);
            TakeVisuals.burst(level, victim.getBoundingBox().getCenter(), 12, 0.3D, dark);
            level.playSound(null, victim.blockPosition(), SoundEvents.BEE_LOOP,
                    SoundSource.PLAYERS, 0.6F, 1.6F);
        }
    };

    private static boolean applyIllusion(ServerLevel level, Mob mob, SpellDefinition definition, long now,
                                         boolean dark) {
        double radius = SpellCasting.range(definition.parameter("radius"));
        List<Mob> nearby = familiars(level, mob.getBoundingBox().inflate(radius)).stream()
                .filter(other -> other != mob && mob.canAttack(other) && mob.hasLineOfSight(other))
                .toList();
        Mob other = nearby.stream().min(Comparator.comparingDouble(mob::distanceToSqr)).orElse(null);
        if (other == null) {
            return false;
        }
        state(level).illusions.put(mob, new Illusion(other, definition,
                now + definition.ticks("duration_seconds"), dark));
        mob.setTarget(other);
        TakeVisuals.illusion(level, mob, now, dark);
        return true;
    }

    /** “被索取”增伤：只对同一索取玩家的伤害生效。 */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onHurt(LivingHurtEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)
                || !(event.getEntity() instanceof Mob mob)
                || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        FieldState state = FIELDS.get(level);
        if (state == null) {
            return;
        }
        Drain drain = state.drains.get(mob);
        if (drain == null || !drain.owner().equals(player.getUUID()) || level.getGameTime() >= drain.end()) {
            return;
        }
        SpellDefinition definition = SpellRegistry.get(BEE_STING);
        double perStack = definition == null ? 0.05D : definition.parameter("drain_damage_per_stack");
        event.setAmount((float) (event.getAmount() * (1.0D + drain.stacks() * perStack)));
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) {
            return;
        }
        FieldState state = FIELDS.get(level);
        if (state == null) {
            return;
        }
        long now = level.getGameTime();
        tickCoatings(level, state, now);
        state.illusions.entrySet().removeIf(entry -> tickIllusion(level, entry.getKey(), entry.getValue(), now));
        state.drains.entrySet().removeIf(entry -> !entry.getKey().isAlive()
                || entry.getKey().level() != level || now >= entry.getValue().end());
        if (state.isEmpty()) {
            FIELDS.remove(level);
        }
    }

    @SubscribeEvent
    public static void onUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            FIELDS.remove(level);
        }
    }

    @SubscribeEvent
    public static void onChangeTarget(LivingChangeTargetEvent event) {
        if (!(event.getEntity() instanceof Mob mob) || !(mob.level() instanceof ServerLevel level)) {
            return;
        }
        FieldState state = FIELDS.get(level);
        Illusion illusion = state == null ? null : state.illusions.get(mob);
        if (illusion != null && isValidIllusion(level, mob, illusion, level.getGameTime())) {
            event.setNewTarget(illusion.target());
        }
    }

    private static void tickCoatings(ServerLevel level, FieldState state, long now) {
        for (Iterator<Map.Entry<Mob, Coating>> iterator = state.coatings.entrySet().iterator(); iterator.hasNext();) {
            var entry = iterator.next();
            Mob mob = entry.getKey();
            Coating coating = entry.getValue();
            boolean changed = coating.layers.values().removeIf(end -> now >= end);
            if (!mob.isAlive() || mob.level() != level || coating.layers.isEmpty()) {
                AttributeInstance speed = mob.getAttribute(Attributes.MOVEMENT_SPEED);
                if (speed != null) {
                    speed.removeModifier(HONEY_SLOW);
                }
                iterator.remove();
            } else {
                if (changed) {
                    applySlow(mob, coating);
                }
                if (now % 10L == 0L) {
                    level.sendParticles(coating.dark ? TakeVisuals.amber(true) : AMBER,
                            mob.getX(), mob.getY() + 0.08D, mob.getZ(),
                            3, 0.17D, 0.02D, 0.17D, 0.0D);
                    TakeVisuals.mote(level, Take.HONEY, mob.position().add(0.0D, 0.20D, 0.0D),
                            Vec3.ZERO, coating.dark);
                }
            }
        }
    }

    private static void applySlow(Mob mob, Coating coating) {
        AttributeInstance speed = mob.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) {
            return;
        }
        int layers = Math.min(coating.layers.size(), (int) coating.definition.parameter("max_layers"));
        double slow = Math.min(1.0D, layers * coating.definition.parameter("slow_per_layer"));
        AttributeModifier existing = speed.getModifier(HONEY_SLOW);
        if (existing == null || existing.getAmount() != -slow) {
            speed.removeModifier(HONEY_SLOW);
            speed.addTransientModifier(new AttributeModifier(HONEY_SLOW, "Madoka honey", -slow,
                    AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
    }

    private static boolean tickIllusion(ServerLevel level, Mob mob, Illusion illusion, long now) {
        Mob target = illusion.target();
        if (!isValidIllusion(level, mob, illusion, now)) {
            if (mob.isAlive() && mob.getTarget() == target) {
                mob.setTarget(null);
            }
            return true;
        }
        if (mob.getTarget() != target) {
            mob.setTarget(target);
        }
        if ((now + mob.getId()) % 8L == 0L) {
            TakeVisuals.illusion(level, mob, now, illusion.dark());
        }
        if (mob instanceof Slime) {
            tickConfusedSlime(level, mob, illusion, now);
        }
        return false;
    }

    private static void tickConfusedSlime(ServerLevel level, Mob slime, Illusion illusion, long now) {
        Mob target = illusion.target();
        Vec3 toward = target.position().subtract(slime.position());
        double reach = (slime.getBbWidth() + target.getBbWidth()) * 0.5D + 0.55D;
        if (toward.lengthSqr() <= reach * reach && slime.hasLineOfSight(target)) {
            int interval = Math.max(1, illusion.definition().ticks("slime_strike_interval"));
            if ((now + slime.getId()) % interval == 0) {
                target.hurt(level.damageSources().mobAttack(slime),
                        (float) illusion.definition().parameter("slime_strike_damage"));
            }
        } else if (slime.onGround() && (now + slime.getId()) % 9L == 0L) {
            Vec3 step = toward.multiply(1, 0, 1).normalize().scale(0.30D);
            slime.setDeltaMovement(step.x, 0.34D, step.z);
        }
    }

    private static boolean isValidIllusion(ServerLevel level, Mob mob, Illusion illusion, long now) {
        Mob target = illusion.target();
        return now < illusion.end() && mob.isAlive() && target.isAlive()
                && mob.level() == level && target.level() == level && mob.canAttack(target);
    }

    private static List<Mob> familiars(ServerLevel level, AABB bounds) {
        return level.getEntitiesOfClass(Mob.class, bounds, mob -> mob.isAlive() && Faction.isFamiliar(mob));
    }
}
