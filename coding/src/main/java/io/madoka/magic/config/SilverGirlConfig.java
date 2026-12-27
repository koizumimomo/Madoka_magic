package io.madoka.magic.config;

import net.minecraftforge.common.ForgeConfigSpec;

/** Server-side NPC tuning. Distances use blocks and durations use game ticks. */
public final class SilverGirlConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.DoubleValue HEALTH, SPEED, SIGHT, KEEP_DISTANCE;
    public static final ForgeConfigSpec.DoubleValue CRY_RADIUS, CRY_DAMAGE, CLOUD_RADIUS, CLOUD_DAMAGE, CLOUD_HEIGHT;
    public static final ForgeConfigSpec.IntValue SYRUP_PRICE;
    public static final ForgeConfigSpec.IntValue CRY_TICKS, CLOUD_WARMUP, CLOUD_DURATION, CAST_INTERVAL, PULSE_INTERVAL;
    public static final ForgeConfigSpec.BooleanValue VILLAGE_SPAWN;
    public static final ForgeConfigSpec.IntValue WILD_SPAWN_INTERVAL, WILD_MIN_DISTANCE, WILD_MAX_DISTANCE;
    public static final ForgeConfigSpec.DoubleValue WILD_SPAWN_CHANCE;
    public static final ForgeConfigSpec.IntValue WILD_NEARBY_RADIUS, WILD_NEARBY_MAX;

    static {
        var b = new ForgeConfigSpec.Builder();
        b.comment("北小艾 NPC，性质为拒否。会在原版村庄与野外生成。").push("silver_girl");
        SYRUP_PRICE=b.comment("购买一瓶枫糖浆所需的绿宝石数量。").defineInRange("maple_syrup_price",1,1,64);
        VILLAGE_SPAWN=b.comment("是否在每个原版村庄生成一只北小艾。").define("village_spawn",true);
        WILD_SPAWN_INTERVAL=b.comment("野外随机刷新的检查间隔（tick）。").defineInRange("wild_spawn_interval",200,20,72000);
        WILD_SPAWN_CHANCE=b.comment("每次检查时每个玩家附近刷出野外北小艾的概率。").defineInRange("wild_spawn_chance",0.01D,0.0D,1.0D);
        WILD_MIN_DISTANCE=b.comment("野外刷新距玩家的最近距离（格）。").defineInRange("wild_min_distance",24,8,128);
        WILD_MAX_DISTANCE=b.comment("野外刷新距玩家的最远距离（格）。").defineInRange("wild_max_distance",48,8,192);
        WILD_NEARBY_RADIUS=b.comment("野外刷新时检查附近已有北小艾的半径（格）。").defineInRange("wild_nearby_radius",96,16,256);
        WILD_NEARBY_MAX=b.comment("半径内允许存在的北小艾数量上限，达到后不再刷新。").defineInRange("wild_nearby_max",1,0,16);
        HEALTH=b.defineInRange("max_health",40.0,1.0,1024.0);
        SPEED=b.defineInRange("movement_speed",0.26,0.01,1.0);
        SIGHT=b.defineInRange("sight_radius",24.0,4.0,64.0);
        KEEP_DISTANCE=b.comment("面对魔女玩家时尝试保持的距离。").defineInRange("keep_distance",12.0,2.0,32.0);
        CRY_TICKS=b.comment("成功受伤后坐下哭泣的时间；再次受伤重新计时。").defineInRange("cry_ticks",400,20,12000);
        CRY_RADIUS=b.defineInRange("cry_radius",12.0,1.0,32.0);
        CRY_DAMAGE=b.comment("每次雨幕脉冲的魔法伤害。").defineInRange("cry_damage",2.0,0.0,100.0);
        CLOUD_RADIUS=b.comment("战斗雨云半径：默认直径四格。").defineInRange("cloud_radius",2.0,0.5,8.0);
        CLOUD_HEIGHT=b.defineInRange("cloud_height",4.0,2.0,12.0);
        CLOUD_DAMAGE=b.defineInRange("cloud_damage",4.0,0.0,100.0);
        CLOUD_WARMUP=b.comment("固定落点后的预警时间。").defineInRange("cloud_warmup_ticks",20,0,200);
        CLOUD_DURATION=b.defineInRange("cloud_duration_ticks",100,20,600);
        CAST_INTERVAL=b.defineInRange("cast_interval_ticks",80,20,600);
        PULSE_INTERVAL=b.defineInRange("damage_interval_ticks",20,1,100);
        b.pop();SPEC=b.build();
    }

    private SilverGirlConfig() {}
}
