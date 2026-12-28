package io.madoka.magic.entity;

import io.madoka.magic.registry.ModEntities;
import io.madoka.magic.spell.MidgameCurseEffects;
import net.minecraft.core.Rotations;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeableLeatherItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

import java.util.Comparator;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** 复用原版小盔甲架外观；装备仅供渲染，兵偶不存盘、不可交互。 */
public final class ParadeSoldierEntity extends ArmorStand {
    private UUID owner;
    private long end;
    private long nextAttack;
    private int slot;
    private int swingTicks;
    private LivingEntity target;

    public ParadeSoldierEntity(EntityType<? extends ArmorStand> type, Level level) {
        super(type, level);
        setMaxUpStep(0.6f);
    }

    public static ParadeSoldierEntity spawn(ServerPlayer player, int slot, long end) {
        ServerLevel level = player.serverLevel();
        var soldier = ModEntities.PARADE_SOLDIER.get().create(level);
        if (soldier == null) return null;
        soldier.owner = player.getUUID();
        soldier.slot = slot;
        soldier.end = end;
        var pose = new CompoundTag();
        pose.putBoolean("Small", true);
        pose.putBoolean("ShowArms", true);
        pose.putBoolean("NoBasePlate", true);
        soldier.readAdditionalSaveData(pose);
        soldier.setItemSlot(EquipmentSlot.HEAD, dyed(Items.LEATHER_HELMET.getDefaultInstance(), 0x442448));
        soldier.setItemSlot(EquipmentSlot.CHEST, dyed(Items.LEATHER_CHESTPLATE.getDefaultInstance(), 0xa32f45));
        soldier.setItemSlot(EquipmentSlot.MAINHAND, Items.WOODEN_SWORD.getDefaultInstance());
        soldier.setRightArmPose(new Rotations(-31, 0, 10));
        soldier.setSilent(true);
        soldier.setInvulnerable(true);
        double angle = Math.toRadians(player.getYRot()) + slot * Math.PI / 2;
        soldier.setPos(player.position().add(Math.cos(angle) * 0.85, 0, Math.sin(angle) * 0.85));
        if (level.getBlockCollisions(soldier, soldier.getBoundingBox()).iterator().hasNext()) soldier.setPos(player.position());
        if (level.getBlockCollisions(soldier, soldier.getBoundingBox()).iterator().hasNext() || !level.addFreshEntity(soldier)) return null;
        level.sendParticles(ParticleTypes.POOF, soldier.getX(), soldier.getY() + 0.35, soldier.getZ(), 6, .2, .18, .2, .02);
        level.playSound(null, soldier.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER, SoundSource.PLAYERS, 0.5f, 1.55f);
        return soldier;
    }

    private static ItemStack dyed(ItemStack item, int color) {
        ((DyeableLeatherItem) item.getItem()).setColor(item, color);
        return item;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level)) return;
        ServerPlayer player = owner == null ? null : level.getServer().getPlayerList().getPlayer(owner);
        if (player == null || player.level() != level || distanceToSqr(player) > 32 * 32) {
            discard();
            return;
        }
        if (swingTicks > 0 && --swingTicks == 0) setRightArmPose(new Rotations(-31, 0, 10));
        MidgameCurseEffects.tickSoldier(player, this, level.getGameTime() >= end);
    }

    public void patrol(ServerPlayer player, double radius, int attackInterval, Predicate<LivingEntity> eligible,
                       Consumer<LivingEntity> attack) {
        var level = player.serverLevel();
        long tick = level.getGameTime();
        if (target != null && (!eligible.test(target) || !target.isAlive() || !hasLineOfSight(target)
                || player.distanceToSqr(target) > radius * radius)) target = null;
        if (radius > 0 && (tickCount + slot) % 5 == 0) {
            target = level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(radius),
                    mob -> player.distanceToSqr(mob) <= radius * radius && eligible.test(mob) && hasLineOfSight(mob))
                    .stream().min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
        }
        var foe = target;
        if (foe != null && distanceToSqr(foe) <= 1.65 * 1.65) {
            face(foe.position().subtract(position()));
            if (tick >= nextAttack) {
                nextAttack = tick + attackInterval;
                swingTicks = 5;
                setRightArmPose(new Rotations(-105, 0, 14));
                attack.accept(foe);
            }
            return;
        }
        double angle = Math.toRadians(player.getYRot()) + slot * Math.PI / 2;
        Vec3 aim = foe == null ? player.position().add(Math.cos(angle) * 1.15, 0, Math.sin(angle) * 1.15) : foe.position();
        Vec3 step = aim.subtract(position()).multiply(1, 0, 1);
        if (step.lengthSqr() > 0.12 * 0.12) {
            face(step);
            move(MoverType.SELF, step.normalize().scale(Math.min(0.24, step.length())));
            float stride = 25 * Mth.sin(tickCount * 0.55f);
            setLeftLegPose(new Rotations(stride, 0, 0));
            setRightLegPose(new Rotations(-stride, 0, 0));
        } else {
            setLeftLegPose(new Rotations(0, 0, 0));
            setRightLegPose(new Rotations(0, 0, 0));
        }
    }

    private void face(Vec3 toward) {
        float yaw = (float) (Mth.atan2(-toward.x, toward.z) * Mth.RAD_TO_DEG);
        setYRot(yaw);
        setYHeadRot(yaw);
        setYBodyRot(yaw);
    }

    public int paradeSlot() { return slot; }

    @Override public boolean isPickable() { return false; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean hurt(DamageSource source, float amount) { return false; }
    @Override public void kill() { discard(); }
    @Override public ItemStack getPickResult() { return ItemStack.EMPTY; }
    @Override public InteractionResult interactAt(Player player, Vec3 hit, InteractionHand hand) { return InteractionResult.PASS; }
    @Override public Packet<ClientGamePacketListener> getAddEntityPacket() { return NetworkHooks.getEntitySpawningPacket(this); }
}
