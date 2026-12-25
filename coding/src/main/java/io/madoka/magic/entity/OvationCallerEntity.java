package io.madoka.magic.entity;

import io.madoka.magic.faction.WitchFamiliars;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** A stationary paper familiar. A valid hit folds its fan instead of killing a farmable mob. */
public final class OvationCallerEntity extends Mob {
    public static final int CLOSED = 0, OPEN = 1, STOLEN = 2;
    private static final EntityDataAccessor<Integer> FAN =
            SynchedEntityData.defineId(OvationCallerEntity.class, EntityDataSerializers.INT);
    private MadokaWitchEntity owner;
    private int slot;
    private Vec3 anchor;

    public OvationCallerEntity(EntityType<? extends OvationCallerEntity> type, Level level) {
        super(type,level);
        setNoAi(true);
        setNoGravity(true);
        setPersistenceRequired();
    }

    void bind(MadokaWitchEntity boss, int index, Vec3 position) {
        owner = boss;
        slot = index;
        anchor = position;
        var tag = boss.getPersistentData();
        if (tag.hasUUID(WitchFamiliars.ENCOUNTER_TAG)) {
            getPersistentData().putUUID(WitchFamiliars.ENCOUNTER_TAG,tag.getUUID(WitchFamiliars.ENCOUNTER_TAG));
        }
        moveTo(position.x, position.y, position.z, index * 90F, 0);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(FAN,CLOSED);
    }

    public int fan() {
        return entityData.get(FAN);
    }

    void face(int state, Vec3 target) {
        entityData.set(FAN,state);
        float yaw = (float) Math.toDegrees(Math.atan2(getX()-target.x, target.z-getZ()));
        if (state == STOLEN) yaw += 180;
        setYRot(yaw);
        setYHeadRot(yaw);
        setYBodyRot(yaw);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;
        if (owner == null || !owner.isAlive() || !owner.isOvation() || owner.level() != level()) {
            discard();
            return;
        }
        setDeltaMovement(Vec3.ZERO);
        if (position().distanceToSqr(anchor) > 0.0001) setPos(anchor);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (owner == null || !owner.isAlive() || fan() == CLOSED || amount <= 0 || isInvulnerableTo(source)
                || !(source.getEntity() instanceof ServerPlayer player)) return false;
        return owner.ovation().fold(slot, player);
    }

    @Override public boolean isPushable() { return false; }
    @Override public boolean isPickable() { return fan() != CLOSED && super.isPickable(); }
    @Override public boolean isAttackable() { return fan() != CLOSED; }
}
