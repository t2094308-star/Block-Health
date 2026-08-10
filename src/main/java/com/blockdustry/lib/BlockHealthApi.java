package com.blockdustry.lib;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.Nullable;

import com.blockdustry.lib.config.BlockHealthConfig;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;

// 方块血量系统的对外 API，供其他模组调用喵
public final class BlockHealthApi {
    // 显式覆盖默认血量的内存注册表，每次启动由各 mod 重新注册，不落盘喵
    private static final Map<Block, Float> DEFAULT_MAX_HP = new HashMap<>();

    /** 破坏时的掉落模式喵 */
    public enum BreakMode {
        DROPS,
        NO_DROPS
    }

    private BlockHealthApi() {}

    /** 该方块是否免疫血量：空气 / 无碰撞盒 / 默认血量≤0（如基岩）喵 */
    public static boolean isImmune(BlockGetter level, BlockPos pos) {
        return getMaxHpForState(level.getBlockState(pos), level, pos) <= 0f;
    }

    /** 方块理论最大血量：显式覆盖值，否则按 config 公式 base + perHardness×hardness；免疫方块为 0 喵 */
    public static float getMaxHp(Level level, BlockPos pos) {
        return getMaxHpForState(level.getBlockState(pos), level, pos);
    }

    // 默认血量按需固化缓存：每个方块首次访问时按公式算一次 hardness 并缓存，之后运行时不再读 hardness 喵
    private static final Map<Block, Float> DEFAULT_MAX_HP_BY_BLOCK = new ConcurrentHashMap<>();

    /** 基于指定方块状态计算最大血量；物品 tooltip 等无位置场景可传默认状态 + 名义坐标喵 */
    public static float getMaxHpForState(BlockState state, BlockGetter level, BlockPos pos) {
        if (state.isAir()) return 0f; // 只判空气免疫；碰撞盒空的方块（红石粉/火把等）仍有血量喵
        Block block = state.getBlock();
        Float override = DEFAULT_MAX_HP.get(block);
        if (override != null) return Math.max(0f, override);
        return DEFAULT_MAX_HP_BY_BLOCK.computeIfAbsent(block, b -> {
            float hardness = b.defaultBlockState().getDestroySpeed(level, pos); // 首次固化，之后命中缓存喵
            if (hardness == 0f) return 1f; // 零硬度方块最小血量，确保脆弱（红石粉/拉杆等）喵
            return hardness < 0f ? 0f
                    : (float) (BlockHealthConfig.MAX_HP_BASE.get() + BlockHealthConfig.MAX_HP_PER_HARDNESS.get() * hardness);
        });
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

    /** 玩家挖掘每 tick 伤害：挖掘速度 × dpsBase × (正确工具?1:惩罚) 喵 */
    public static float getMiningDamagePerTick(Player player, BlockState state, BlockGetter level, BlockPos pos) {
        float digSpeed = player.getDestroySpeed(state);
        float penalty = player.hasCorrectToolForDrops(state)
                ? 1.0f
                : BlockHealthConfig.MINING_WRONG_TOOL_PENALTY.get().floatValue();
        return digSpeed * BlockHealthConfig.MINING_DPS_BASE.get().floatValue() * penalty;
    }

    /**
     * 单一伤害入口喵。扣到 ≤0 时抛出可取消的 {@link BlockHealthBreakEvent}，
     * 未取消则破坏方块。掉落模式由 config 决定喵。返回是否被击破喵。
     */
    public static boolean damage(ServerLevel level, BlockPos pos, float amount, @Nullable Entity source) {
        return damage(level, pos, amount, source,
                BlockHealthConfig.DROP_ENABLED.get() ? BreakMode.DROPS : BreakMode.NO_DROPS);
    }

    /** 指定掉落模式的伤害入口喵 */
    public static boolean damage(ServerLevel level, BlockPos pos, float amount, @Nullable Entity source, BreakMode mode) {
        if (level.isClientSide || isImmune(level, pos) || amount <= 0f) return false;
        if (!tryDamage(level, pos, amount, source)) return false;
        return breakBlock(level, pos, source, mode);
    }

    /** 只扣血并触发事件，不负责破坏；返回是否应破坏喵 */
    private static boolean tryDamage(ServerLevel level, BlockPos pos, float amount, @Nullable Entity source) {
        BlockState state = level.getBlockState(pos);
        Map<BlockPos, Float> map = level.getData(BlockHealthAttachments.BLOCK_HP.get());
        float max = getMaxHp(level, pos);
        float next = Math.max(0f, map.getOrDefault(pos, max) - amount);

        if (next <= 0f) {
            BlockHealthBreakEvent event = new BlockHealthBreakEvent(level, pos, state, amount, source);
            if (NeoForge.EVENT_BUS.post(event).isCanceled()) {
                map.put(pos, 1f); // 拦截则留 1 点血，防止立即再次触发喵
                return false;
            }
            map.put(pos, 0f); // 标记耗尽，交 breakBlock 清理喵
            return true;
        }
        map.put(pos, next);
        return false;
    }

    /** 清理记录并按掉落模式破坏方块（用战利品表掉落）喵 */
    public static boolean breakBlock(ServerLevel level, BlockPos pos, @Nullable Entity source, BreakMode mode) {
        remove(level, pos);
        return level.destroyBlock(pos, mode == BreakMode.DROPS, source, 0);
    }

    /** 爆炸伤害：按距离/威力扣血，扣到 0 破坏；掉落由 drop 参数控制喵 */
    public static boolean damageByExplosion(ServerLevel level, BlockPos pos, float amount, Explosion explosion, boolean drop) {
        if (level.isClientSide || isImmune(level, pos) || amount <= 0f) return false;
        Entity source = explosion.getDirectSourceEntity();
        if (!tryDamage(level, pos, amount, source)) return false;

        BlockState state = level.getBlockState(pos);
        remove(level, pos);
        List<ItemStack> drops = new ArrayList<>();
        if (drop) {
            state.onExplosionHit(level, pos, explosion, (s, p) -> drops.add(s)); // 原版爆炸战利品喵
        }
        state.onBlockExploded(level, pos, explosion); // 置为空气 + wasExploded 喵
        drops.forEach(s -> Block.popResource(level, pos, s));
        return true;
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
