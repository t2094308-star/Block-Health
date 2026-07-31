package com.blockdustry.lib;

import java.util.HashMap;
import java.util.Map;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;

// 方块血量系统的对外 API，供其他模组调用喵
public final class BlockHealthApi {
    // 显式覆盖默认血量的内存注册表，每次启动由各 mod 重新注册，不落盘喵
    private static final Map<Block, Float> DEFAULT_MAX_HP = new HashMap<>();

    private BlockHealthApi() {}

    /** 该方块是否免疫血量（空气 / 硬度为负的不可破坏方块 / 无碰撞盒的非实心方块）喵 */
    public static boolean isImmune(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.isAir()
                || state.getDestroySpeed(level, pos) < 0.0f
                || state.getCollisionShape(level, pos).isEmpty();
    }

    /** 方块理论最大血量：显式覆盖值，否则按硬度推导 10 + 10×hardness；免疫方块为 0 喵 */
    public static float getMaxHp(Level level, BlockPos pos) {
        return getMaxHpForState(level.getBlockState(pos), level, pos);
    }

    /** 基于指定方块状态计算最大血量；物品 tooltip 等无位置场景可传默认状态 + 名义坐标喵 */
    public static float getMaxHpForState(BlockState state, Level level, BlockPos pos) {
        if (state.isAir() || state.getDestroySpeed(level, pos) < 0.0f || state.getCollisionShape(level, pos).isEmpty()) return 0f;
        Float override = DEFAULT_MAX_HP.get(state.getBlock());
        if (override != null) return override;
        return 10.0f + 10.0f * state.getDestroySpeed(level, pos);
    }

    /** 方块当前血量；满血未被登记过时返回最大血量喵 */
    public static float getHp(Level level, BlockPos pos) {
        Map<BlockPos, Float> map = level.getExistingDataOrNull(BlockHealthAttachments.BLOCK_HP.get());
        return map != null ? map.getOrDefault(pos, getMaxHp(level, pos)) : getMaxHp(level, pos);
    }

    /** 当前血量比例 0~1；免疫方块视为 1 喵 */
    public static float getHpFraction(Level level, BlockPos pos) {
        float max = getMaxHp(level, pos);
        return max <= 0f ? 1.0f : Math.max(0f, getHp(level, pos) / max);
    }

    /**
     * 单一伤害入口喵。扣到 ≤0 时抛出可取消的 {@link BlockHealthBreakEvent}，
     * 未取消则破坏方块并清理记录喵。返回该方块是否被击破喵。
     */
    public static boolean damage(ServerLevel level, BlockPos pos, float amount, @Nullable Entity source) {
        if (level.isClientSide) return false;
        BlockState state = level.getBlockState(pos);
        if (isImmune(level, pos) || amount <= 0f) return false;

        Map<BlockPos, Float> map = level.getData(BlockHealthAttachments.BLOCK_HP.get());
        float max = getMaxHp(level, pos);
        float next = Math.max(0f, map.getOrDefault(pos, max) - amount);

        if (next <= 0f) {
            BlockHealthBreakEvent event = new BlockHealthBreakEvent(level, pos, state, amount, source);
            if (NeoForge.EVENT_BUS.post(event).isCanceled()) return false; // 其他模组拦截则不破坏喵
            map.remove(pos);
            level.destroyBlock(pos, true, source, 0);
            return true;
        }
        map.put(pos, next);
        return false;
    }

    /** 治疗方块，不超过最大血量喵 */
    public static void heal(ServerLevel level, BlockPos pos, float amount) {
        if (level.isClientSide || isImmune(level, pos) || amount <= 0f) return;
        Map<BlockPos, Float> map = level.getData(BlockHealthAttachments.BLOCK_HP.get());
        float max = getMaxHp(level, pos);
        map.put(pos, Math.min(max, map.getOrDefault(pos, max) + amount));
    }

    /** 直接设置当前血量，钳制在 0~最大血量之间喵 */
    public static void setHp(ServerLevel level, BlockPos pos, float hp) {
        if (level.isClientSide || isImmune(level, pos)) return;
        float max = getMaxHp(level, pos);
        level.getData(BlockHealthAttachments.BLOCK_HP.get()).put(pos, Math.max(0f, Math.min(max, hp)));
    }

    /** 移除该方块的记录（回满血时调用，防止表无限膨胀）喵 */
    public static void remove(ServerLevel level, BlockPos pos) {
        Map<BlockPos, Float> map = level.getExistingDataOrNull(BlockHealthAttachments.BLOCK_HP.get());
        if (map != null) map.remove(pos);
    }

    /** 为某个方块注册默认最大血量（覆盖硬度公式），每次启动由 mod 调用喵 */
    public static void setDefaultMaxHp(Block block, float maxHp) {
        DEFAULT_MAX_HP.put(block, maxHp);
    }
}
