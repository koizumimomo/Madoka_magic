package io.madoka.magic.item;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import io.madoka.magic.data.OriginalCurseDefinitions;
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
        var definition = OriginalCurseDefinitions.get(theme);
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
        var profile = clientSide ? OriginalCurseDefinitions.client(theme)
                : OriginalCurseDefinitions.get(theme);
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
        var definition = level != null && !level.isClientSide ? OriginalCurseDefinitions.get(theme)
                : OriginalCurseDefinitions.client(theme);
        if (definition != null && definition.kind().equals("omen")) {
            tooltip.add(Component.translatable("tooltip.madoka_magic.curse.effect.omen").withStyle(ChatFormatting.AQUA));
            tooltip.add(Component.translatable("tooltip.madoka_magic.curse.omen_chain")
                    .withStyle(rank >= 3 ? ChatFormatting.AQUA : ChatFormatting.GRAY));
            tooltip.add(Component.translatable("tooltip.madoka_magic.curse.upgrade").withStyle(ChatFormatting.BLUE));
        } else if (definition != null) {
            Component effect = switch (definition.kind()) {
                case "butterfly" -> Component.translatable("tooltip.madoka_magic.curse.effect.butterfly",
                        number(definition.value("mark_ticks",rank)/20),number(definition.value("echo_ratio",rank)*100));
                case "honey" -> Component.translatable("tooltip.madoka_magic.curse.effect.honey",
                        number(definition.value("heal_fraction",rank)*100));
                case "debt" -> Component.translatable("tooltip.madoka_magic.curse.effect.debt",
                        number(definition.deferredFraction(rank)*100),number(definition.value("delay_ticks",rank)/20));
                default -> null;
            };
            if (effect != null) tooltip.add(effect.copy().withStyle(ChatFormatting.AQUA));
            else appendMidgame(tooltip, definition, rank);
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

    private static void appendMidgame(List<Component> tooltip, OriginalCurseDefinitions.Definition def, int rank) {
        java.util.function.ToDoubleFunction<String> value = key -> def.value(key, rank);
        switch (def.kind()) {
            case "tea_party" -> {
                line(tooltip, "effect.tea_party", number(value.applyAsDouble("still_ticks") / 20),
                        number(value.applyAsDouble("health_per_second") * 100), number(value.applyAsDouble("mana_per_second") * 100));
                if (value.applyAsDouble("hit_interrupts") > 0) line(tooltip, "tea_interrupt");
                else line(tooltip, "tea_guard", number(value.applyAsDouble("damage_reduction") * 100));
            }
            case "tidal_conch" -> {
                line(tooltip, "effect.tidal_conch", number(value.applyAsDouble("speed_bonus") * 100),
                        number(value.applyAsDouble("splash_bonus") * 100), number(value.applyAsDouble("slow_ticks") / 20));
                if (value.applyAsDouble("land_multiplier") < 1) {
                    line(tooltip, "tide_land", number(value.applyAsDouble("land_multiplier") * 100));
                }
                if (value.applyAsDouble("drown_immunity") > 0) line(tooltip, "tide_breath");
                if (value.applyAsDouble("water_damage_bonus") > 0) {
                    line(tooltip, "tide_water", number(value.applyAsDouble("water_damage_bonus") * 100),
                            number(value.applyAsDouble("water_slow_ticks") / 20));
                }
            }
            case "dueling_ribbon" -> {
                line(tooltip, "effect.dueling_ribbon", number(value.applyAsDouble("window_ticks") / 20),
                        number(value.applyAsDouble("damage_bonus") * 100));
                if (value.applyAsDouble("cooldown_ratio") > 0) {
                    line(tooltip, "ribbon_cooldown", number(value.applyAsDouble("cooldown_ratio") * 100),
                            number(value.applyAsDouble("cooldown_cap_ticks") / 20));
                }
            }
            case "parade_soldier" -> {
                line(tooltip, "effect.parade_soldier", number(value.applyAsDouble("lifetime_ticks") / 20),
                        number(value.applyAsDouble("max_soldiers")));
                if (value.applyAsDouble("damage_reduction") > 0) {
                    line(tooltip, "parade_guard", number(value.applyAsDouble("damage_reduction") * 100));
                }
                if (value.applyAsDouble("blast_radius") > 0) {
                    line(tooltip, "parade_blast", number(value.applyAsDouble("blast_radius")));
                }
            }
            case "salvation_ring" -> {
                line(tooltip, "effect.salvation_ring", number(value.applyAsDouble("missing_health_step") * 100),
                        number(value.applyAsDouble("power_per_step") * 100));
                line(tooltip, "salvation_shield", number(value.applyAsDouble("ward_threshold") * 100),
                        number(value.applyAsDouble("ward_duration_ticks") / 20), number(value.applyAsDouble("ward_cooldown_ticks") / 20));
                if (value.applyAsDouble("ward_damage_bonus") > 0) {
                    line(tooltip, "salvation_damage", number(value.applyAsDouble("ward_damage_bonus") * 100));
                }
            }
        }
    }

    private static void line(List<Component> tooltip, String key, Object... values) {
        tooltip.add(Component.translatable("tooltip.madoka_magic.curse." + key, values).withStyle(ChatFormatting.AQUA));
    }

    private static String number(double value) {
        return java.math.BigDecimal.valueOf(value).setScale(4, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }
}
