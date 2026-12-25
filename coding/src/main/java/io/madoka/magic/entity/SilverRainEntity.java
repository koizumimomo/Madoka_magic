package io.madoka.magic.entity;

import io.madoka.magic.config.SilverGirlConfig;
import io.madoka.magic.registry.ModEntities;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

import java.util.UUID;

/** A stationary, owner-attributed rain volume. Rendering and damage share the same radius and height. */
public final class SilverRainEntity extends Entity {
    private static final EntityDataAccessor<Float> RADIUS=SynchedEntityData.defineId(SilverRainEntity.class,EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> HEIGHT=SynchedEntityData.defineId(SilverRainEntity.class,EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Long> START=SynchedEntityData.defineId(SilverRainEntity.class,EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Integer> WARMUP=SynchedEntityData.defineId(SilverRainEntity.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DURATION=SynchedEntityData.defineId(SilverRainEntity.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> CRY=SynchedEntityData.defineId(SilverRainEntity.class,EntityDataSerializers.BOOLEAN);
    private UUID ownerId;
    private float damage;
    private int pulseInterval=20;

    public SilverRainEntity(EntityType<? extends SilverRainEntity> type,Level level) {super(type,level);noPhysics=true;}

    public static SilverRainEntity create(SilverGirlEntity owner,Vec3 center,boolean cry) {
        var rain=ModEntities.SILVER_RAIN.get().create(owner.level());
        if(rain==null)return null;
        rain.ownerId=owner.getUUID();rain.setPos(center);
        rain.entityData.set(RADIUS,(cry?SilverGirlConfig.CRY_RADIUS:SilverGirlConfig.CLOUD_RADIUS).get().floatValue());
        rain.entityData.set(HEIGHT,SilverGirlConfig.CLOUD_HEIGHT.get().floatValue());
        rain.entityData.set(START,owner.level().getGameTime());
        rain.entityData.set(WARMUP,cry?0:SilverGirlConfig.CLOUD_WARMUP.get());
        rain.entityData.set(DURATION,cry?SilverGirlConfig.CRY_TICKS.get():SilverGirlConfig.CLOUD_DURATION.get());
        rain.entityData.set(CRY,cry);
        rain.damage=(cry?SilverGirlConfig.CRY_DAMAGE:SilverGirlConfig.CLOUD_DAMAGE).get().floatValue();
        rain.pulseInterval=SilverGirlConfig.PULSE_INTERVAL.get();
        return rain;
    }

    public float radius(){return entityData.get(RADIUS);}
    public float cloudHeight(){return entityData.get(HEIGHT);}
    public boolean isCryingRain(){return entityData.get(CRY);}
    public long age(){return Math.max(0,level().getGameTime()-entityData.get(START));}
    public int warmup(){return entityData.get(WARMUP);}
    public boolean raining(){return age()>=warmup();}
    public void refreshCry() {entityData.set(START,level().getGameTime());}

    @Override protected void defineSynchedData() {
        entityData.define(RADIUS,2.0F);entityData.define(HEIGHT,4.0F);entityData.define(START,0L);
        entityData.define(WARMUP,20);entityData.define(DURATION,100);entityData.define(CRY,false);
    }

    @Override public void tick() {
        super.tick();
        if(level().isClientSide) {particles();return;}
        if(!(level() instanceof ServerLevel server))return;
        var owner=ownerId==null?null:server.getEntity(ownerId);
        if(!(owner instanceof SilverGirlEntity girl)||!girl.isAlive()
                ||isCryingRain()&&!girl.isCrying()||age()>=warmup()+entityData.get(DURATION)) {discard();return;}
        if(isCryingRain())setPos(girl.position());
        if(raining()&&(age()-warmup())%pulseInterval==0&&damage>0) {
            for(var victim:server.getEntitiesOfClass(LivingEntity.class,damageBounds(),e->canHurt(e,girl))) {
                if(contains(victim.position()))victim.hurt(damageSources().indirectMagic(this,girl),damage);
            }
        }
    }

    private boolean canHurt(LivingEntity victim,SilverGirlEntity owner) {
        return victim!=owner&&victim.isAlive()&&!(victim instanceof SilverGirlEntity)
                &&!(victim instanceof Player p&&(p.isCreative()||p.isSpectator()));
    }

    public boolean contains(Vec3 point) {
        double dx=point.x-getX(),dz=point.z-getZ(),dy=point.y-getY();
        return dx*dx+dz*dz<=radius()*radius()&&dy>=-0.5&&dy<=cloudHeight();
    }

    private AABB damageBounds(){return new AABB(getX()-radius(),getY()-0.5,getZ()-radius(),getX()+radius(),getY()+cloudHeight(),getZ()+radius());}
    @Override public AABB getBoundingBoxForCulling(){return damageBounds().inflate(1);}
    @Override public boolean shouldRenderAtSqrDistance(double distance){return distance<96.0*96.0;}

    private void particles() {
        if(level().getNearestPlayer(getX(),getY(),getZ(),48,false)==null)return;
        int count=isCryingRain()?18:8;
        for(int i=0;i<count;i++) {
            double angle=random.nextDouble()*Math.PI*2,r=Math.sqrt(random.nextDouble())*radius();
            double x=getX()+Math.cos(angle)*r,z=getZ()+Math.sin(angle)*r;
            if(raining())level().addParticle(ParticleTypes.RAIN,x,getY()+cloudHeight()-0.15,z,0,-0.4,0);
            if(i%4==0&&tickCount%3==0)level().addParticle(ParticleTypes.CLOUD,x,getY()+cloudHeight()+0.1,z,0,0,0);
        }
    }

    @Override protected void addAdditionalSaveData(CompoundTag tag) {
        if(ownerId!=null)tag.putUUID("Owner",ownerId);
        tag.putFloat("Radius",radius());tag.putFloat("Height",cloudHeight());tag.putLong("Start",entityData.get(START));
        tag.putInt("Warmup",warmup());tag.putInt("Duration",entityData.get(DURATION));tag.putBoolean("Cry",isCryingRain());
        tag.putFloat("Damage",damage);tag.putInt("PulseInterval",pulseInterval);
    }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {
        ownerId=tag.hasUUID("Owner")?tag.getUUID("Owner"):null;
        entityData.set(RADIUS,net.minecraft.util.Mth.clamp(tag.getFloat("Radius"),0.5F,32));
        entityData.set(HEIGHT,net.minecraft.util.Mth.clamp(tag.getFloat("Height"),2,12));
        entityData.set(START,tag.getLong("Start"));entityData.set(WARMUP,Math.max(0,tag.getInt("Warmup")));
        entityData.set(DURATION,Math.max(1,tag.getInt("Duration")));entityData.set(CRY,tag.getBoolean("Cry"));
        damage=Math.max(0,tag.getFloat("Damage"));pulseInterval=Math.max(1,tag.getInt("PulseInterval"));
    }
    @Override public Packet<ClientGamePacketListener> getAddEntityPacket(){return NetworkHooks.getEntitySpawningPacket(this);}
}
