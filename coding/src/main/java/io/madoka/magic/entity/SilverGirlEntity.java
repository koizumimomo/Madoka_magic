package io.madoka.magic.entity;

import io.madoka.magic.config.SilverGirlConfig;
import io.madoka.magic.data.PlayerMadokaData;
import io.madoka.magic.registry.ModParticles;
import io.madoka.magic.registry.ModItems;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.UUID;

/** Bei Xiaoai, nature: denial. Peaceful until hurt or a witch player enters her sight. */
public final class SilverGirlEntity extends AbstractVillager implements GeoEntity {
    private static final EntityDataAccessor<Boolean> CRYING=SynchedEntityData.defineId(SilverGirlEntity.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> TRANSFORMED=SynchedEntityData.defineId(SilverGirlEntity.class,EntityDataSerializers.BOOLEAN);
    private static final RawAnimation IDLE=RawAnimation.begin().thenLoop("animation.silver_oc.idle");
    private static final RawAnimation WALK=RawAnimation.begin().thenLoop("animation.silver_oc.walk");
    private static final RawAnimation CRY=RawAnimation.begin().thenLoop("animation.silver_oc.sit_cry");
    private final AnimatableInstanceCache cache=GeckoLibUtil.createInstanceCache(this);
    private int cryTicks, calmTicks, castCooldown;
    private UUID cryingRain;

    public SilverGirlEntity(EntityType<? extends SilverGirlEntity> type,Level level) {
        super(type,level);setPersistenceRequired();
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(SilverGirlConfig.HEALTH.get());
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(SilverGirlConfig.SPEED.get());setHealth(getMaxHealth());
    }

    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(5,new WaterAvoidingRandomStrollGoal(this,0.6) {
            @Override public boolean canUse(){return !isCrying()&&!isMagical()&&!isTrading()&&super.canUse();}
            @Override public boolean canContinueToUse(){return !isCrying()&&!isMagical()&&!isTrading()&&super.canContinueToUse();}
        });
        goalSelector.addGoal(6,new LookAtPlayerGoal(this,Player.class,8));
    }

    @Override protected void defineSynchedData(){super.defineSynchedData();entityData.define(CRYING,false);entityData.define(TRANSFORMED,false);}
    public boolean isCrying(){return entityData.get(CRYING);}
    public boolean isMagical(){return entityData.get(TRANSFORMED);}
    public Component natureName(){return Component.translatable("nature.madoka_magic.denial");}
    public boolean canTradeWith(Player player) {
        var data=PlayerMadokaData.of(player);
        return isAlive()&&!isCrying()&&!isMagical()&&data.isContracted()&&!data.isWitchPath()&&!player.isSpectator();
    }

    @Override public boolean hurt(DamageSource source,float amount) {
        boolean hurt=super.hurt(source,amount);
        if(hurt&&isAlive()&&!level().isClientSide&&amount>0) {
            cryTicks=SilverGirlConfig.CRY_TICKS.get();entityData.set(CRYING,true);
            setTarget(null);getNavigation().stop();stopTrading();
            if(level() instanceof ServerLevel server) {
                var rain=cryingRain==null?null:server.getEntity(cryingRain);
                if(rain instanceof SilverRainEntity field)field.refreshCry();
                else {
                    var field=SilverRainEntity.create(this,position(),true);
                    if(field!=null&&server.addFreshEntity(field))cryingRain=field.getUUID();
                }
            }
        }
        return hurt;
    }

    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if(isCrying()) {
            getNavigation().stop();setTarget(null);setDeltaMovement(0,getDeltaMovement().y,0);
            if(--cryTicks<=0)entityData.set(CRYING,false);
            return;
        }
        if(castCooldown>0)castCooldown--;
        ServerPlayer target=findWitch();
        setTarget(target);
        if(target==null) {
            if(calmTicks>0)calmTicks--;
            else entityData.set(TRANSFORMED,false);
            if (isTrading()) {
                var customer = getTradingPlayer();
                if (customer == null || !customer.isAlive() || !canTradeWith(customer)
                        || distanceToSqr(customer) > 64.0D) stopTrading();
                else getNavigation().stop();
            }
            return;
        }
        stopTrading();calmTicks=100;
        if(!isMagical()) {
            entityData.set(TRANSFORMED,true);
            playSound(SoundEvents.AMETHYST_BLOCK_CHIME,1,1.2F);
            ((ServerLevel)level()).sendParticles(ModParticles.DENIAL_SIGIL.get(),getX(),getY()+1,getZ(),24,.4,.7,.4,.04);
        }
        getLookControl().setLookAt(target,30,30);
        double distance=distanceTo(target),desired=SilverGirlConfig.KEEP_DISTANCE.get();
        if(tickCount%10==0) {
            if(distance<desired-2) {
                Vec3 away=DefaultRandomPos.getPosAway(this,10,4,target.position());
                if(away!=null)getNavigation().moveTo(away.x,away.y,away.z,1.15);
            } else if(distance>desired+2)getNavigation().moveTo(target,0.9);
            else getNavigation().stop();
        }
        if(castCooldown<=0) {
            var cloud=SilverRainEntity.create(this,target.position(),false);
            if(cloud!=null)level().addFreshEntity(cloud);
            castCooldown=SilverGirlConfig.CAST_INTERVAL.get();
            playSound(SoundEvents.AMETHYST_BLOCK_RESONATE,.7F,1.5F);
        }
    }

    @Nullable private ServerPlayer findWitch() {
        ServerPlayer nearest=null;double range=SilverGirlConfig.SIGHT.get(),best=range*range;
        for(var player:((ServerLevel)level()).players()) {
            double distance=distanceToSqr(player);
            if(distance<best&&player.isAlive()&&!player.isCreative()&&!player.isSpectator()
                    &&PlayerMadokaData.of(player).isWitchPath()&&hasLineOfSight(player)) {nearest=player;best=distance;}
        }
        return nearest;
    }

    @Override public InteractionResult mobInteract(Player player,InteractionHand hand) {
        if(!canTradeWith(player))return super.mobInteract(player,hand);
        if(!level().isClientSide) {
            if(getOffers().isEmpty())player.displayClientMessage(Component.translatable(
                    "message.madoka_magic.silver_girl.no_trades",getDisplayName(),natureName()),true);
            else if(!isTrading()) {getNavigation().stop();setTradingPlayer(player);openTradingScreen(player,getDisplayName(),1);}
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override protected void updateTrades() {
        getOffers().add(new MerchantOffer(new ItemStack(Items.EMERALD, SilverGirlConfig.SYRUP_PRICE.get()),
                new ItemStack(ModItems.MAPLE_SYRUP.get()), Integer.MAX_VALUE, 0, 0.0F));
    }
    @Override protected void rewardTradeXp(MerchantOffer offer) {}
    @Override public boolean showProgressBar(){return false;}
    @Nullable @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other){return null;}

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);tag.putInt("CryTicks",cryTicks);tag.putBoolean("Magical",isMagical());
        tag.putInt("CalmTicks",calmTicks);tag.putInt("CastCooldown",castCooldown);
        if(cryingRain!=null)tag.putUUID("CryingRain",cryingRain);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (!level().isClientSide) {
            // 旧存档可能保存了空交易列表。仅更新本商品，保留其他交易。
            var syrup = getOffers().stream().filter(offer -> offer.getResult().is(ModItems.MAPLE_SYRUP.get())
                    && offer.getBaseCostA().is(Items.EMERALD)).findFirst();
            syrup.ifPresentOrElse(offer -> offer.getBaseCostA().setCount(SilverGirlConfig.SYRUP_PRICE.get()),
                    this::updateTrades);
        }
        cryTicks=Math.max(0,tag.getInt("CryTicks"));entityData.set(CRYING,cryTicks>0);
        entityData.set(TRANSFORMED,tag.getBoolean("Magical"));calmTicks=Math.max(0,tag.getInt("CalmTicks"));
        castCooldown=Math.max(0,tag.getInt("CastCooldown"));cryingRain=tag.hasUUID("CryingRain")?tag.getUUID("CryingRain"):null;
    }
    @Override public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this,"body",5,state->state.setAndContinue(isCrying()?CRY:state.isMoving()?WALK:IDLE)));
    }
    @Override public AnimatableInstanceCache getAnimatableInstanceCache(){return cache;}
}
