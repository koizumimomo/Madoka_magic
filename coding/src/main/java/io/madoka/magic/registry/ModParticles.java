package io.madoka.magic.registry;

import io.madoka.magic.MadokaMagic;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModParticles {
    private static final DeferredRegister<ParticleType<?>> TYPES =
            DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, MadokaMagic.MODID);
    public static final RegistryObject<SimpleParticleType> MOURNING_FOOTPRINT = TYPES.register(
            "mourning_footprint", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> MOURNING_ROSE = TYPES.register(
            "mourning_rose", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> DENIAL_SIGIL = TYPES.register(
            "denial_sigil", () -> new SimpleParticleType(false));

    private ModParticles() {
    }

    public static void register(IEventBus bus) {
        // Initialize the enums before attaching their deferred registrations.
        Devotion.values();
        Take.values();
        Atonement.values();
        Witch.values();
        CircleStreak.values();
        Idol.values();
        TYPES.register(bus);
    }

    /** 变身法阵的上升光点：对应颜色的单像素短线条，每系一枚。 */
    public enum CircleStreak {
        DEVOTION("circle_streak_devotion"), ATONEMENT("circle_streak_atonement"), TAKE("circle_streak_take");

        private final RegistryObject<SimpleParticleType> particle;

        CircleStreak(String id) {
            particle = TYPES.register(id, () -> new SimpleParticleType(false));
        }

        public SimpleParticleType get() {
            return particle.get();
        }
    }

    public enum Devotion {
        SLASH("butterfly_slash"),
        BUTTERFLY("butterfly_mote"),
        MARK("butterfly_mark"),
        TULIP("tulip_burst"),
        POLLEN("pollen_pulse"),
        BLOOM("blossom_open"),
        CLOSE("blossom_close"),
        FALL("blossom_fall"),
        PETAL("tulip_petal"),
        WITHER_LIFE("wither_life"),
        WITHER_TAINT("wither_taint");

        private final RegistryObject<SimpleParticleType> particle;
        private final RegistryObject<SimpleParticleType> darkParticle;

        Devotion(String id) {
            particle = TYPES.register(id, () -> new SimpleParticleType(false));
            darkParticle = TYPES.register(id + "_dark", () -> new SimpleParticleType(false));
        }

        public SimpleParticleType get() {
            return particle.get();
        }

        public SimpleParticleType get(boolean dark) {
            return (dark ? darkParticle : particle).get();
        }
    }

    public enum Take {
        HONEY("honey_mote"), SEED("dandelion_seed"), ILLUSION("honey_illusion");

        private final RegistryObject<SimpleParticleType> particle;
        private final RegistryObject<SimpleParticleType> darkParticle;

        Take(String id) {
            particle = TYPES.register(id, () -> new SimpleParticleType(false));
            darkParticle = TYPES.register(id + "_dark", () -> new SimpleParticleType(false));
        }

        public SimpleParticleType get() {
            return particle.get();
        }

        public SimpleParticleType get(boolean dark) {
            return (dark ? darkParticle : particle).get();
        }
    }

    /** 赎罪系技能粒子：原色调与紫黑色两套贴图。 */
    public enum Atonement {
        THORN("atonement_thorn"), BLADE("atonement_blade");

        private final RegistryObject<SimpleParticleType> particle;
        private final RegistryObject<SimpleParticleType> darkParticle;

        Atonement(String id) {
            particle = TYPES.register(id, () -> new SimpleParticleType(false));
            darkParticle = TYPES.register(id + "_dark", () -> new SimpleParticleType(false));
        }

        public SimpleParticleType get() {
            return particle.get();
        }

        public SimpleParticleType get(boolean dark) {
            return (dark ? darkParticle : particle).get();
        }
    }

    /** 魔女途径技能的紫黑色粒子。 */
    public enum Witch {
        SLASH("witch_slash"), MOTE("witch_mote"), MARK("witch_mark"),
        VENOM("witch_venom"), PULSE("witch_pulse"), TEAR("witch_tear");

        private final RegistryObject<SimpleParticleType> particle;

        Witch(String id) {
            particle = TYPES.register(id, () -> new SimpleParticleType(false));
        }

        public SimpleParticleType get() {
            return particle.get();
        }
    }

    /** 偶像主题：聚光、目光标记、喝彩、玫瑰花瓣、谢幕、星辉，以及魔女形态的黑紫系列。 */
    public enum Idol {
        SPOTLIGHT("idol_spotlight"), SPOTLIGHT_LOOP("idol_spotlight_loop"), SPOTLIGHT_RING("idol_spotlight_ring"),
        MARK("idol_mark"), MARK_FADE("idol_mark_fade"), APPLAUSE("idol_applause"), PETAL("idol_petal"),
        FINALE("idol_finale"), MOTE("idol_mote"), MOTE_LOOP("idol_mote_loop"),
        WITCH_SPOTLIGHT("idol_witch_spotlight"), WITCH_SPOTLIGHT_LOOP("idol_witch_spotlight_loop"),
        WITCH_SPOTLIGHT_RING("idol_witch_spotlight_ring"), WITCH_MARK("idol_witch_mark"),
        WITCH_MARK_FADE("idol_witch_mark_fade"), WITCH_APPLAUSE("idol_witch_applause"),
        WITCH_PETAL("idol_witch_petal"), WITCH_FINALE("idol_witch_finale"), WITCH_MOTE("idol_witch_mote"),
        WITCH_MOTE_LOOP("idol_witch_mote_loop"),
        HALF_FINALE("idol_half_finale"), HALF_PETAL("idol_half_petal"), HALF_APPLAUSE("idol_half_applause");

        private final RegistryObject<SimpleParticleType> particle;

        Idol(String id) {
            particle = TYPES.register(id, () -> new SimpleParticleType(false));
        }

        public SimpleParticleType get() {
            return particle.get();
        }
    }
}
