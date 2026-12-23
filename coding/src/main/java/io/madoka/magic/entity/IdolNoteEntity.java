package io.madoka.magic.entity;

import io.madoka.magic.registry.ModEntities;
import io.madoka.magic.spell.IdolSpells;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.network.NetworkHooks;

/** 偶像麦克风右键射出的音符弹，命中后炸开一圈小音波并短暂停留播绽放帧。 */
public final class IdolNoteEntity extends Projectile {
    private static final int MAX_LIFE = 18;
    public static final int BURST_TICKS = 8;
    private static final EntityDataAccessor<Boolean> DARK = SynchedEntityData.defineId(
            IdolNoteEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> PHASE = SynchedEntityData.defineId(
            IdolNoteEntity.class, EntityDataSerializers.INT);

    private boolean impacted;
    private int flightAge;

    public IdolNoteEntity(EntityType<? extends IdolNoteEntity> type, Level level) {
        super(type, level);
    }

    public static boolean fire(ServerLevel level, ServerPlayer caster, boolean dark) {
        var note = ModEntities.IDOL_NOTE.get().create(level);
        if (note == null) {
            return false;
        }
        note.setOwner(caster);
        note.entityData.set(DARK, dark);
        Vec3 look = caster.getLookAngle();
        note.moveTo(caster.getX() + look.x * 0.6D, caster.getEyeY() - 0.25D + look.y * 0.6D,
                caster.getZ() + look.z * 0.6D, caster.getYRot(), caster.getXRot());
        note.setDeltaMovement(look.scale(1.15D));
        return level.addFreshEntity(note);
    }

    public boolean dark() {
        return entityData.get(DARK);
    }

    public int phase() {
        return entityData.get(PHASE);
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(DARK, false);
        entityData.define(PHASE, 0);
    }

    @Override
    public void tick() {
        super.tick();
        if (level() instanceof ServerLevel server) {
            if (!impacted) {
                flightAge++;
                var hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
                if (hit.getType() != HitResult.Type.MISS && !ForgeEventFactory.onProjectileImpact(this, hit)) {
                    LivingEntity direct = hit instanceof EntityHitResult entityHit
                            && entityHit.getEntity() instanceof LivingEntity living ? living : null;
                    impact(server, hit.getLocation(), direct);
                } else if (flightAge >= MAX_LIFE) {
                    impact(server, position(), null);
                }
            } else {
                int next = phase() + 1;
                if (next > BURST_TICKS) {
                    discard();
                    return;
                }
                entityData.set(PHASE, next);
            }
        }
        if (!impacted && phase() == 0) {
            Vec3 motion = getDeltaMovement();
            setPos(getX() + motion.x, getY() + motion.y, getZ() + motion.z);
        }
    }

    private void impact(ServerLevel server, Vec3 point, LivingEntity direct) {
        impacted = true;
        setDeltaMovement(Vec3.ZERO);
        setPos(point.x, point.y, point.z);
        entityData.set(PHASE, 1);
        if (getOwner() instanceof ServerPlayer caster) {
            IdolSpells.noteImpact(server, caster, point, direct);
            server.playSound(null, point.x, point.y, point.z, SoundEvents.NOTE_BLOCK_CHIME.value(),
                    SoundSource.PLAYERS, 0.9F, dark() ? 0.95F : 1.35F);
        }
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        return target instanceof LivingEntity living && getOwner() instanceof ServerPlayer caster
                && IdolSpells.isNoteTarget(caster, living) && super.canHitEntity(target);
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
