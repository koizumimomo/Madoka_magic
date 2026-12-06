package io.madoka.magic.space;

import java.util.Iterator;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.GameRules;
import net.minecraft.stats.Stats;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public final class GemSpaceEvents {
    private GemSpaceEvents() {}

    @SubscribeEvent
    public static void attract(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || !player.isAlive() || player.isSpectator() || player.tickCount % 5 != 0
                || !GemSpacePlayerData.isContracted(player)) return;
        GemSpaceStore store = null;
        int capacity = GemSpaceStore.capacity(player);
        boolean changed = false;
        int attracted = 0;
        for (ItemEntity item : player.level().getEntitiesOfClass(ItemEntity.class,
                player.getBoundingBox().inflate(6), entity -> entity.isAlive() && !entity.hasPickUpDelay()
                        && player.distanceToSqr(entity) <= 36)) {
            // 保留掉落物原有的拾取归属限制。
            CompoundTag data = item.saveWithoutId(new CompoundTag());
            UUID target = data.hasUUID("Owner") ? data.getUUID("Owner") : null;
            if (target != null && !target.equals(player.getUUID())) continue;
            if (store == null) store = GemSpaceStore.read(player);
            if (!store.canInsert(item.getItem(), capacity) || ForgeEventFactory.onItemPickup(item, player) != 0
                    || !item.isAlive() || item.hasPickUpDelay()) continue;
            if (store.insert(item.getItem(), capacity)) {
                int count = item.getItem().getCount();
                player.take(item, count);
                player.awardStat(Stats.ITEM_PICKED_UP.get(item.getItem().getItem()), count);
                item.discard();
                changed = true;
                attracted += count;
            }
        }
        if (changed) store.save(player);
        if (attracted > 0) GemSpaceFeed.onAttracted(player, attracted);
    }

    /** 自动进食，节流在 GemSpaceFeed.tick 里。 */
    @SubscribeEvent
    public static void autoEat(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        GemSpaceFeed.tick(player);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void recover(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !GemSpacePlayerData.isContracted(player)) return;
        GemSpaceMenu menu = player.containerMenu instanceof GemSpaceMenu space ? space : null;
        if (event.getDrops().isEmpty() && (menu == null
                || player.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY))) return;
        GemSpaceStore store = GemSpaceStore.read(player);
        int capacity = GemSpaceStore.capacity(player);
        Iterator<ItemEntity> drops = event.getDrops().iterator();
        while (drops.hasNext()) {
            ItemEntity item = drops.next();
            if (item.getItem().isEmpty()) continue;
            store.recover(item.getItem(), capacity);
            drops.remove();
        }
        if (menu != null && !player.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) {
            menu.recoverOnDeath(store, capacity);
        }
        store.save(player);
    }
}
