package io.madoka.magic.item;

import io.madoka.magic.data.PlayerMadokaData;
import io.madoka.magic.entity.IdolNoteEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 偶像专属契约武器「Last Stardust」：右键发射音符，音高随演唱旋律推进。 */
public class IdolMicrophoneItem extends Item {
    /** 发射音高按半音走的演唱旋律；魔法少女用明亮大调，魔女/半魔女化用低沉小调。 */
    private static final int[] LIGHT_MELODY = {4, 7, 9, 12, 9, 7, 4, 7, 9, 7, 5, 4, 2, 4, 7, 2};
    private static final int[] DARK_MELODY = {0, 3, 5, 7, 10, 7, 5, 3, 0, 2, 3, 5, 7, 5, 3, 2};
    private static final float LIGHT_BASE_PITCH = 0.95F;
    private static final float DARK_BASE_PITCH = 0.85F;
    private static final Map<UUID, Integer> MELODY_STEP = new HashMap<>();

    public IdolMicrophoneItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.pass(stack);
        }
        if (!(player instanceof ServerPlayer caster)) {
            return InteractionResultHolder.sidedSuccess(stack, true);
        }
        PlayerMadokaData data = PlayerMadokaData.of(caster);
        boolean dark = data.isWitchPath() || data.isHalfWitch();
        if (!IdolNoteEntity.fire(caster.serverLevel(), caster, dark)) {
            return InteractionResultHolder.pass(stack);
        }
        caster.getCooldowns().addCooldown(this, 16);
        caster.swing(hand, true);
        int[] melody = dark ? DARK_MELODY : LIGHT_MELODY;
        int step = MELODY_STEP.getOrDefault(caster.getUUID(), 0);
        int semitone = melody[Math.floorMod(step, melody.length)];
        float pitch = (dark ? DARK_BASE_PITCH : LIGHT_BASE_PITCH)
                * (float) Math.pow(2.0D, semitone / 12.0D);
        MELODY_STEP.put(caster.getUUID(), step + 1);
        caster.level().playSound(null, caster.blockPosition(), SoundEvents.NOTE_BLOCK_HARP.value(),
                SoundSource.PLAYERS, 0.75F, pitch);
        return InteractionResultHolder.consume(stack);
    }
}
