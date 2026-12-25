package io.madoka.magic.item;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import io.madoka.magic.registry.MadokaAttributes;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.capability.ICurioItem;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * 咒具：把一颗没净化过的悲叹之种炼成、装备在 Curios 咒具栏的饰品。
 *
 * <p>和净化共用同一颗种子：净化会掉耐久，满耐久才保留完整的诅咒，才能炼成咒具。</p>
 */
public final class CurseWeaponItem extends Item implements ICurioItem, CurseRelic {

    /** Curios 槽位 id，与 {@code data/madoka_magic/curios/slots/curse.json} 对应。 */
    public static final String SLOT = "curse";
    private static final String ATTRIBUTE_SNAPSHOT = "madoka_curse_attributes";

    private final String theme;
    public CurseWeaponItem(String theme) {
        super(new Properties().stacksTo(1));
        this.theme = theme;
    }

    public String theme() {
        return theme;
    }

    @Override
    public boolean canEquip(SlotContext slot, ItemStack stack) {
        return SLOT.equals(slot.identifier());
    }

    @Override
    public void curioTick(SlotContext slot, ItemStack stack) {
        if (!(slot.entity() instanceof Player player) || player.level().isClientSide) return;
        var definition = io.madoka.magic.data.OriginalCurseDefinitions.get(theme);
        if (definition == null) {
            stack.removeTagKey(ATTRIBUTE_SNAPSHOT);
            return;
        }
        boolean active = player.isAlive() && !player.isSpectator()
                && io.madoka.magic.data.PlayerMadokaData.of(player).isTransformed();
        var current = stack.getOrCreateTag().getCompound(ATTRIBUTE_SNAPSHOT);
        var next = new CompoundTag();
        for (String key : List.of("attack", "armor", "power")) next.putDouble(key, active ? definition.attribute(key) : 0);
        // Curios compares the previous stack after this callback. Keep old amounts on that copy so
        // form changes and data reloads remove exactly the modifiers that were originally applied.
        if (!current.equals(next)) stack.getTag().put(ATTRIBUTE_SNAPSHOT, next);
    }

    @Override
    public Multimap<Attribute, AttributeModifier> getAttributeModifiers(SlotContext slot, UUID uuid, ItemStack stack) {
        if (!canEquip(slot, stack)) {
            return ImmutableMultimap.of();
        }
        var builder = ImmutableMultimap.<Attribute, AttributeModifier>builder();
        // 创造物品栏构建搜索索引等场景 entity 为 null，按客户端处理。
        var entity = slot.entity();
        boolean clientSide = entity == null || entity.level().isClientSide;
        var profile = clientSide ? io.madoka.magic.data.OriginalCurseDefinitions.client(theme)
                : io.madoka.magic.data.OriginalCurseDefinitions.get(theme);
        double effectiveAttack = profile == null ? 0 : profile.attribute("attack");
        double effectiveArmor = profile == null ? 0 : profile.attribute("armor");
        double effectivePower = profile == null ? 0 : profile.attribute("power");
        if (!clientSide && stack.hasTag() && stack.getTag().contains(ATTRIBUTE_SNAPSHOT)) {
            var previous = stack.getTag().getCompound(ATTRIBUTE_SNAPSHOT);
            effectiveAttack = previous.getDouble("attack");
            effectiveArmor = previous.getDouble("armor");
            effectivePower = previous.getDouble("power");
        }
        add(builder, uuid, Attributes.ATTACK_DAMAGE, "attack", effectiveAttack);
        add(builder, uuid, Attributes.ARMOR, "armor", effectiveArmor);
        var magic = MadokaAttributes.MAGIC_POWER.get();
        if (magic != null && effectivePower != 0.0D) {
            builder.put(magic, new AttributeModifier(uuid, "curse_power", effectivePower,
                    AttributeModifier.Operation.ADDITION));
        }
        return builder.build();
    }

    private static void add(ImmutableMultimap.Builder<Attribute, AttributeModifier> builder, UUID uuid,
                            Attribute attribute, String name, double amount) {
        if (attribute != null && amount != 0.0D) {
            builder.put(attribute, new AttributeModifier(uuid, "curse_" + name, amount,
                    AttributeModifier.Operation.ADDITION));
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.madoka_magic.curse.slot")
                .withStyle(ChatFormatting.DARK_BLUE));
        tooltip.add(Component.translatable("tooltip.madoka_magic.curse.pristine")
                .withStyle(ChatFormatting.AQUA));
        int rank = CurseRelic.level(stack);
        tooltip.add(Component.translatable("tooltip.madoka_magic.curse.level", rank)
                .withStyle(ChatFormatting.GOLD));
        var definition = level != null && !level.isClientSide ? io.madoka.magic.data.OriginalCurseDefinitions.get(theme)
                : io.madoka.magic.data.OriginalCurseDefinitions.client(theme);
        if (definition != null) {
            Component effect = switch (definition.kind()) {
                case "butterfly" -> Component.translatable("tooltip.madoka_magic.curse.effect.butterfly",
                        number(definition.value("mark_ticks",rank)/20),number(definition.value("echo_ratio",rank)*100));
                case "honey" -> Component.translatable("tooltip.madoka_magic.curse.effect.honey",
                        number(definition.value("heal_fraction",rank)*100));
                default -> Component.translatable("tooltip.madoka_magic.curse.effect.debt",
                        number(definition.deferredFraction(rank)*100),number(definition.value("delay_ticks",rank)/20));
            };
            tooltip.add(effect.copy().withStyle(ChatFormatting.AQUA));
            if (definition.value("splash_ratio",rank)>0) tooltip.add(Component.translatable("tooltip.madoka_magic.curse.splash",
                    number(definition.value("splash_radius",rank)),number(definition.value("splash_ratio",rank)*100))
                    .withStyle(ChatFormatting.AQUA));
            if (definition.kind().equals("honey")) tooltip.add(Component.translatable("tooltip.madoka_magic.curse.honey_overflow",
                    number(definition.value("overflow_mana_ratio",rank))).withStyle(ChatFormatting.AQUA));
            if (definition.value("regeneration_ticks",rank)>0) tooltip.add(Component.translatable("tooltip.madoka_magic.curse.regen",
                    number(definition.value("regeneration_ticks",rank)/20)).withStyle(ChatFormatting.AQUA));
            if (definition.kind().equals("debt")) {
                tooltip.add(Component.translatable("tooltip.madoka_magic.curse.clear_debt",
                        number(Math.min(1,definition.value("kill_clear_fraction",rank))*100)).withStyle(ChatFormatting.AQUA));
                int unlock=(int)Math.max(1,definition.value("ward_level",rank));
                int wardRank=Math.max(rank,unlock);
                String duration=number(definition.value("ward_ticks",wardRank)/20);
                String cooldown=number(definition.value("ward_cooldown_ticks",wardRank)/20);
                tooltip.add(rank>=unlock
                        ? Component.translatable("tooltip.madoka_magic.curse.ward_active",duration,cooldown).withStyle(ChatFormatting.AQUA)
                        : Component.translatable("tooltip.madoka_magic.curse.ward_locked",unlock,duration,cooldown).withStyle(ChatFormatting.GRAY));
                tooltip.add(Component.translatable("tooltip.madoka_magic.curse.debt_persists").withStyle(ChatFormatting.DARK_GRAY));
            }
            tooltip.add(Component.translatable("tooltip.madoka_magic.curse.matching",Math.round((definition.matching()-1)*100))
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
            tooltip.add(Component.translatable("tooltip.madoka_magic.curse.upgrade")
                    .withStyle(ChatFormatting.BLUE));
        }
    }

    private static String number(double value) {
        return java.math.BigDecimal.valueOf(value).setScale(4, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }
}
