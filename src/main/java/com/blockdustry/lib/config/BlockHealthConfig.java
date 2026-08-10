package com.blockdustry.lib.config;

import net.neoforged.neoforge.common.ModConfigSpec;

// 方块血量库配置（COMMON）喵
public final class BlockHealthConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    // 血量公式：maxHp = base + perHardness × hardness（setDefaultMaxHp 仍可逐方块覆盖）喵
    public static final ModConfigSpec.DoubleValue MAX_HP_BASE =
            BUILDER.comment("默认血量基底").defineInRange("maxHpBase", 10.0, 0.0, 1.0e6);
    public static final ModConfigSpec.DoubleValue MAX_HP_PER_HARDNESS =
            BUILDER.comment("每点硬度对应的血量").defineInRange("maxHpPerHardness", 10.0, 0.0, 1.0e6);

    // 掉落
    public static final ModConfigSpec.BooleanValue DROP_ENABLED =
            BUILDER.comment("血量归零破坏时是否掉落（玩家用正确工具挖掘不受此限制）").define("drop.enabled", false);
    public static final ModConfigSpec.BooleanValue EXPLOSION_DROP =
            BUILDER.comment("爆炸炸毁方块时是否掉落").define("drop.explosion", false);

    // 挖掘
    public static final ModConfigSpec.DoubleValue MINING_DPS_BASE =
            BUILDER.comment("挖掘每 tick 伤害系数：dmg/tick = 挖掘速度 × dpsBase × (正确工具?1:惩罚)")
                    .defineInRange("mining.dpsBase", 0.6, 0.0, 1000.0);
    public static final ModConfigSpec.DoubleValue MINING_WRONG_TOOL_PENALTY =
            BUILDER.comment("错误工具挖掘减速倍率").defineInRange("mining.wrongToolPenalty", 0.3, 0.0, 1.0);
    public static final ModConfigSpec.DoubleValue ATTACK_MULTIPLIER =
            BUILDER.comment("左键攻击伤害倍率：dmg = 攻击伤害 × attackMultiplier").defineInRange("mining.attackMultiplier", 1.0, 0.0, 100.0);

    // 爆炸
    public static final ModConfigSpec.BooleanValue EXPLOSION_ENABLED =
            BUILDER.comment("是否启用爆炸扣血接管").define("explosion.enabled", true);
    public static final ModConfigSpec.DoubleValue EXPLOSION_BASE_COEFF =
            BUILDER.comment("爆炸伤害系数").defineInRange("explosion.baseCoeff", 20.0, 0.0, 1.0e6);

    // 投射物
    public static final ModConfigSpec.DoubleValue PROJECTILE_DAMAGE_MULTIPLIER =
            BUILDER.comment("远程投射物(箭/三叉戟)对方块的伤害倍率").defineInRange("projectile.damageMultiplier", 1.0, 0.0, 100.0);

    // 裂纹显示
    public static final ModConfigSpec.DoubleValue CRACK_THRESHOLD =
            BUILDER.comment("血量低于该比例开始显示裂纹（0~1，默认 1.0=任何掉血）").defineInRange("crack.threshold", 1.0, 0.0, 1.0);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private BlockHealthConfig() {}
}
