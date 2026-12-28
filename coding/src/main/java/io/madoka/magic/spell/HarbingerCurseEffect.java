package io.madoka.magic.spell;

import io.madoka.magic.data.CurseStackProfiles;
import io.madoka.magic.faction.Faction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;

/** Resolves the astrolabe's star strike after the triggering hit finishes. */
public final class HarbingerCurseEffect {
    private HarbingerCurseEffect() {}

    public static boolean isStarStrike(DamageSource source) {
        return source instanceof StarStrike;
    }

    public static void release(ServerPlayer player, LivingEntity primary, int rank,
                               CurseStackProfiles.Profile profile, float damage) {
        ServerLevel level = player.serverLevel();
        Vec3 origin = primary.position();
        double height = primary.getBbHeight();
        var server = level.getServer();
        // Do not call hurt on the primary from inside its own LivingDamageEvent.
        server.tell(new TickTask(server.getTickCount(), () -> {
            if (player.isAlive() && player.level() == level) {
                strike(level, player, primary, origin, height, rank, profile, damage);
            }
        }));
    }

    private static void strike(ServerLevel level, ServerPlayer player, LivingEntity primary, Vec3 origin,
                               double height, int rank, CurseStackProfiles.Profile profile, float damage) {
        Vec3 impact = origin.add(0, height * 0.5, 0);
        pillar(level, impact);
        level.playSound(null, BlockPos.containing(impact), SoundEvents.AMETHYST_BLOCK_CHIME,
                SoundSource.PLAYERS, 0.8f, 1.1f);
        var source = new StarStrike(player);
        if (primary.level() == level && SpellCasting.canAffect(player, primary)) primary.hurt(source, damage);

        double radius = profile.chainRadius();
        if (rank < 3 || radius <= 0 || profile.chainMaxTargets() <= 1) return;
        var targets = level.getEntitiesOfClass(LivingEntity.class, new AABB(origin, origin).inflate(radius),
                target -> target != primary && target.distanceToSqr(origin) <= radius * radius
                        && Faction.isFamiliar(target) && SpellCasting.canAffect(player, target)
                        && !player.isAlliedTo(target) && !target.isAlliedTo(player)
                        && !(target instanceof OwnableEntity pet && player.getUUID().equals(pet.getOwnerUUID())));
        targets.sort(Comparator.comparingDouble((LivingEntity target) -> target.distanceToSqr(origin))
                .thenComparingInt(LivingEntity::getId));
        for (int i = 0; i < Math.min(targets.size(), profile.chainMaxTargets() - 1); i++) {
            LivingEntity target = targets.get(i);
            if (!SpellCasting.canAffect(player, target)) continue;
            Vec3 end = target.position().add(0, target.getBbHeight() * 0.5, 0);
            for (int step = 1; step < 8; step++) {
                Vec3 point = impact.lerp(end, step / 8.0);
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, point.x, point.y, point.z,
                        1, 0.03, 0.03, 0.03, 0.01);
            }
            pillar(level, end);
            target.hurt(source, damage);
        }
    }

    private static void pillar(ServerLevel level, Vec3 point) {
        for (int i = 0; i < 8; i++) {
            level.sendParticles(ParticleTypes.END_ROD, point.x, point.y + i * 0.45, point.z,
                    1, 0.06, 0.02, 0.06, 0.006);
        }
        level.sendParticles(ParticleTypes.ENCHANT, point.x, point.y, point.z, 12, 0.35, 0.4, 0.35, 0.1);
    }

    /** Retain player kill credit without letting the strike replenish omen stacks. */
    private static final class StarStrike extends DamageSource {
        private StarStrike(ServerPlayer player) {
            super(player.serverLevel().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                    .getHolderOrThrow(MadokaDamage.MAGIC_BURST), player, player);
        }
    }
}
